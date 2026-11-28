package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.entity.Order;
import com.dev.order_inventory_backend.entity.Refund;
import com.dev.order_inventory_backend.exception.RazorpayRejectedException;
import com.dev.order_inventory_backend.exception.RazorpayUnavailableException;
import com.dev.order_inventory_backend.repository.OrderRepository;
import com.dev.order_inventory_backend.repository.RefundRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class RefundService {

    private final RefundRepository refundRepository;
    private final OrderRepository orderRepository;
    private final RazorpayClient razorpayClient;

    public RefundService(RefundRepository refundRepository,
            OrderRepository orderRepository,
            RazorpayClient razorpayClient) {
        this.refundRepository = refundRepository;
        this.orderRepository = orderRepository;
        this.razorpayClient = razorpayClient;
    }

    // Called when a late payment is detected. Only SAVES a PENDING row: no Razorpay call here,
    // so it is safe inside the webhook's database transaction. The job does the actual refund.
    public void recordLatePayment(Long orderId, String razorpayPaymentId) {
        // Already recorded (duplicate detection): nothing to do. The UNIQUE column is the backstop.
        if (refundRepository.findByRazorpayPaymentId(razorpayPaymentId).isPresent()) {
            return;
        }
        Order order = orderRepository.findById(orderId).orElseThrow();

        Refund refund = new Refund();
        refund.setOrder(order);
        refund.setRazorpayPaymentId(razorpayPaymentId);
        refund.setAmountPaise(order.getTotalPaise());
        refund.setStatus(Refund.PENDING);
        refundRepository.save(refund);
        log.info("Refund recorded as PENDING for order {} payment {}", orderId, razorpayPaymentId);
    }

    // Called by RefundJob. Deliberately NOT @Transactional: each Razorpay call happens with
    // no database transaction open, and each status update is saved on its own.
    public int processPendingRefunds() {
        List<Refund> pending = refundRepository.findByStatus(Refund.PENDING);
        int processed = 0;

        for (Refund refund : pending) {
            try {
                String razorpayRefundId = razorpayClient.refundPayment(
                        refund.getRazorpayPaymentId(), refund.getAmountPaise());
                refund.setRazorpayRefundId(razorpayRefundId);
                refund.setStatus(Refund.PROCESSED);
                refundRepository.save(refund);
                processed++;
                log.info("Refund {} PROCESSED for payment {}", razorpayRefundId, refund.getRazorpayPaymentId());

            } catch (RazorpayRejectedException e) {
                // Razorpay clearly said no: retrying won't help, a human has to look
                refund.setStatus(Refund.FAILED);
                refundRepository.save(refund);
                log.error("Refund FAILED for payment {}: {}", refund.getRazorpayPaymentId(), e.getMessage());

            } catch (RazorpayUnavailableException e) {
                // Outcome unknown (timeout etc.): leave it PENDING, the next run tries again
                log.warn("Refund for payment {} left PENDING, will retry: {}",
                        refund.getRazorpayPaymentId(), e.getMessage());
            }
        }
        return processed;
    }
}