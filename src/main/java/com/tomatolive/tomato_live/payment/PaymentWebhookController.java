package com.tomatolive.tomato_live.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomatolive.tomato_live.order.OrderService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentWebhookController {

    @Value("${app.webhook.secret:whsec_aiopen_r2_test}")
    private String webhookSecret;

    private final ProcessedWebhookRepository webhookRepo;
    private final OrderService orderService;
    private final ObjectMapper objectMapper;

    public PaymentWebhookController(ProcessedWebhookRepository webhookRepo, OrderService orderService, ObjectMapper objectMapper) {
        this.webhookRepo = webhookRepo;
        this.orderService = orderService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, String>> handleWebhook(
            @RequestHeader(value = "X-Signature", required = false) String signatureHeader,
            @RequestBody String rawBody) throws Exception {

        if (signatureHeader == null || !verifySignature(signatureHeader, rawBody, webhookSecret)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature");
        }

        JsonNode root = objectMapper.readTree(rawBody);
        String eventId = root.path("id").asText();
        String type = root.path("type").asText();
        String orderId = root.path("data").path("order_id").asText();

        if (webhookRepo.existsById(eventId)) {
            return ResponseEntity.ok(Map.of("status", "already_processed"));
        }

        if ("payment.succeeded".equals(type)) {
            orderService.markPaymentSucceeded(orderId);
        }

        webhookRepo.save(new ProcessedWebhook(eventId));
        return ResponseEntity.ok(Map.of("status", "processed"));
    }

    private boolean verifySignature(String header, String rawBody, String secret) throws Exception {
        String timestamp = null;
        String v1Sig = null;
        for (String part : header.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2) {
                if ("t".equals(kv[0])) timestamp = kv[1];
                if ("v1".equals(kv[0])) v1Sig = kv[1];
            }
        }
        if (timestamp == null || v1Sig == null) return false;

        String signedPayload = timestamp + "." + rawBody;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expectedHex = HexFormat.of().formatHex(mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8)));

        return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                v1Sig.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }
}
