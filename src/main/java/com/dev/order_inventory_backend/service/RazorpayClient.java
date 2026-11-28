package com.dev.order_inventory_backend.service;

import com.dev.order_inventory_backend.exception.RazorpayRejectedException;
import com.dev.order_inventory_backend.exception.RazorpayUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

@Service
public class RazorpayClient {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public RazorpayClient(@Value("${razorpay.key-id}") String keyId,
                          @Value("${razorpay.key-secret}") String keySecret,
                          @Value("${razorpay.base-url}") String baseUrl,
                          @Value("${razorpay.connect-timeout-ms}") long connectTimeoutMs,
                          @Value("${razorpay.read-timeout-ms}") long readTimeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeaders(h -> h.setBasicAuth(keyId, keySecret))
                .build();
    }

    // Creates a Razorpay order and returns its id (order_xxx). Amount is in paise.
    public String createOrder(long amountPaise, String receipt) {
        Map<String, Object> body = Map.of(
                "amount", amountPaise,
                "currency", "INR",
                "receipt", receipt);

        Map<String, Object> response = call(() -> restClient.post()
                .uri("/v1/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(MAP_TYPE));

        Object id = response == null ? null : response.get("id");
        if (id == null) {
            throw new RazorpayUnavailableException("Razorpay create-order response had no order id");
        }
        return id.toString();
    }

    // NEW: refunds a captured payment in full and returns the refund id (rfnd_xxx).
    // Rejected (4xx) = Razorpay clearly refused. Unavailable = outcome unknown, the refund MAY have happened.
    public String refundPayment(String razorpayPaymentId, long amountPaise) {
        Map<String, Object> body = Map.of("amount", amountPaise);

        Map<String, Object> response = call(() -> restClient.post()
                .uri("/v1/payments/{paymentId}/refund", razorpayPaymentId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(MAP_TYPE));

        Object id = response == null ? null : response.get("id");
        if (id == null) {
            throw new RazorpayUnavailableException("Razorpay refund response had no refund id");
        }
        return id.toString();
    }

    // Looks up an existing Razorpay order by the receipt we sent when creating it
    public Optional<String> findOrderIdByReceipt(String receipt) {
        Map<String, Object> response = call(() -> restClient.get()
                .uri("/v1/orders?receipt={receipt}", receipt)
                .retrieve()
                .body(MAP_TYPE));

        if (response == null) {
            throw new RazorpayUnavailableException("Razorpay order lookup returned no body");
        }
        Object items = response.get("items");
        if (items instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first) {
            Object id = first.get("id");
            return id == null ? Optional.empty() : Optional.of(id.toString());
        }
        return Optional.empty();
    }

    // Sorts every failure into "clearly rejected" or "outcome unknown"
    private <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 429) {
                throw new RazorpayUnavailableException("Razorpay rate limit (429)", e);
            }
            throw new RazorpayRejectedException("Razorpay rejected the request: "
                    + e.getStatusCode().value() + " " + e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            // timeouts, connection errors, 5xx, unreadable responses
            throw new RazorpayUnavailableException("Razorpay call failed, outcome unknown: " + e.getMessage(), e);
        }
    }
}