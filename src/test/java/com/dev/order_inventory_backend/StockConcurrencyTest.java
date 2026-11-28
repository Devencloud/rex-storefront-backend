package com.dev.order_inventory_backend;

import com.dev.order_inventory_backend.entity.CartItem;
import com.dev.order_inventory_backend.entity.Product;
import com.dev.order_inventory_backend.entity.User;
import com.dev.order_inventory_backend.exception.OutOfStockException;
import com.dev.order_inventory_backend.repository.CartItemRepository;
import com.dev.order_inventory_backend.repository.OrderRepository;
import com.dev.order_inventory_backend.repository.ProductRepository;
import com.dev.order_inventory_backend.repository.UserRepository;
import com.dev.order_inventory_backend.service.OrderService;
import com.dev.order_inventory_backend.service.RazorpayClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Dummy Razorpay keys: this test never talks to Razorpay, but the app needs the properties to start
@SpringBootTest(properties = {
        "razorpay.key-id=test-key-id",
        "razorpay.key-secret=test-key-secret"
})
@Testcontainers
class StockConcurrencyTest {

    // A real, throwaway MySQL started in Docker; the app connects to it instead of your local orderdb
    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.0.42");

    // Fake Razorpay: this test is about stock only, so no real API call is ever made
    @MockitoBean RazorpayClient razorpayClient;

    @Autowired OrderService orderService;
    @Autowired ProductRepository productRepository;
    @Autowired UserRepository userRepository;
    @Autowired CartItemRepository cartItemRepository;
    @Autowired OrderRepository orderRepository;

    @Test
    void onlyOneBuyerGetsTheLastUnit() throws Exception {
        int buyers = 10;

        // The fake returns a unique Razorpay order id per receipt
        when(razorpayClient.createOrder(anyLong(), anyString()))
                .thenAnswer(inv -> "order_fake_" + inv.getArgument(1));

        // One product with exactly 1 unit
        Product product = new Product();
        product.setName("Last Unit Test Product");
        product.setDescription("test");
        product.setPricePaise(100000L);
        product.setStock(1);
        product.setImageUrl("/images/test.png");
        product = productRepository.save(product);
        Long productId = product.getId();

        // 10 customers, each with that product (qty 1) in their cart
        List<Long> userIds = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            User user = new User();
            user.setEmail("buyer" + i + "@test.com");
            user.setPassword("not-used");
            user = userRepository.save(user);

            CartItem item = new CartItem();
            item.setUser(user);
            item.setProduct(product);
            item.setQuantity(1);
            cartItemRepository.save(item);

            userIds.add(user.getId());
        }

        ExecutorService pool = Executors.newFixedThreadPool(buyers);
        CountDownLatch ready = new CountDownLatch(buyers);   // every thread signals "I'm at the gate"
        CountDownLatch start = new CountDownLatch(1);        // opened once, releases everyone together
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger outOfStock = new AtomicInteger();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();
        List<Future<?>> futures = new ArrayList<>();

        for (Long userId : userIds) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    orderService.placeOrder(userId, List.of(productId), UUID.randomUUID().toString());
                    succeeded.incrementAndGet();
                } catch (OutOfStockException e) {
                    outOfStock.incrementAndGet();
                } catch (Throwable t) {
                    unexpected.add(t);
                }
            }));
        }

        ready.await();       // wait until all 10 threads are at the gate
        start.countDown();   // open the gate: all 10 call placeOrder at the same moment
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        long ordersCreated = userIds.stream()
                .mapToLong(id -> orderRepository.findByUserIdOrderByCreatedAtDesc(id).size())
                .sum();

        assertThat(unexpected).isEmpty();
        assertThat(succeeded.get()).isEqualTo(1);
        assertThat(outOfStock.get()).isEqualTo(buyers - 1);
        assertThat(ordersCreated).isEqualTo(1);
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(0);

        // Only the winner ever reaches Razorpay; the 9 losers failed before that
        verify(razorpayClient, times(1)).createOrder(anyLong(), anyString());
    }
}