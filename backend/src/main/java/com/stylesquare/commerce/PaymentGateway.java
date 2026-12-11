package com.stylesquare.commerce;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class PaymentGateway {
    private final String key;
    private final String secret;
    private final String webhookSecret;
    private final RestClient client;

    public PaymentGateway(@Value("${shop.razorpay-key}") String key, @Value("${shop.razorpay-secret}") String secret,
                          @Value("${shop.razorpay-webhook-secret}") String webhookSecret) {
        this.key = key;
        this.secret = secret;
        this.webhookSecret = webhookSecret;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().baseUrl("https://api.razorpay.com/v1")
            .requestFactory(factory).defaultHeaders(headers -> headers.setBasicAuth(key, secret)).build();
    }

    boolean configured() { return !key.isBlank() && !secret.isBlank() && !webhookSecret.isBlank(); }
    String key() { return key; }

    String create(BigDecimal amount, String number) {
        return id(post("/orders", Map.of("amount", paise(amount), "currency","INR","receipt", number)));
    }

    JsonNode fetch(String id) {
        try {
            return required(client.get().uri("/payments/{id}", id).retrieve().body(JsonNode.class));
        } catch (RestClientException failure) {
            throw unavailable();
        }
    }

    String refund(String payment, BigDecimal amount, long order) {
        return id(post("/payments/" + payment + "/refund", Map.of("amount",paise(amount),"receipt","SQ-REFUND-" + order)));
    }

    private JsonNode post(String path, Map<String, Object> data) {
        try {
            return required(client.post().uri(path).body(data).retrieve().body(JsonNode.class));
        } catch (RestClientException failure) {
            throw unavailable();
        }
    }

    private static JsonNode required(JsonNode value) {
        if (value == null) throw unavailable();
        return value;
    }

    private static String id(JsonNode value) {
        String id = value.path("id").asText();
        if (id.isBlank()) throw unavailable();
        return id;
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,"Payment provider is temporarily unavailable.");
    }

    static long paise(BigDecimal amount) { return amount.movePointRight(2).longValueExact(); }

    boolean checkoutSignature(String order, String payment, String signature) {
        return matches(secret, (order + "|" + payment).getBytes(StandardCharsets.UTF_8), signature);
    }

    boolean webhookSignature(byte[] body, String signature) {
        return matches(webhookSecret, body, signature);
    }

    static boolean matches(String secret, byte[] payload, String signature) {
        if (secret.isBlank() || signature == null || signature.length() != 64) return false;
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return MessageDigest.isEqual(mac.doFinal(payload), HexFormat.of().parseHex(signature));
        } catch (IllegalArgumentException malformed) {
            return false;
        } catch (java.security.GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }
}

