package com.stylesquare.commerce;

import com.fasterxml.jackson.databind.*;
import com.stylesquare.common.Rows;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.stylesquare.common.ApiErrors.*;
import static com.stylesquare.security.Accounts.userId;

@RestController
@RequestMapping("/api/payments")
public class Payments {
    private final Rows rows;
    private final OrderService orders;
    private final PaymentGateway gateway;
    private final ObjectMapper json;
    private final boolean sandbox;

    public Payments(Rows rows, OrderService orders, PaymentGateway gateway, ObjectMapper json,
                    @Value("${SHOP_SANDBOX_PAYMENTS:false}") boolean sandbox) {
        this.rows = rows;
        this.orders = orders;
        this.gateway = gateway;
        this.json = json;
        this.sandbox = sandbox;
    }

    record Verification(@NotBlank @Pattern(regexp="pay_[A-Za-z0-9]{1,70}") String paymentId,
                        @NotBlank @Pattern(regexp="[a-fA-F0-9]{64}") String signature) {}

    @PostMapping("/{id}/start")
    @Transactional
    Map<String,Object> start(@PathVariable long id, @AuthenticationPrincipal Jwt principal) {
        var order = orders.lock(id, userId(principal));
        if (!gateway.configured() || !"RAZORPAY".equals(order.get("method")) || !"AWAITING_PAYMENT".equals(order.get("status")))
            throw conflict("Online checkout is unavailable for this order.");
        String gatewayOrder = (String) order.get("gateway_order");
        var amount = (BigDecimal) order.get("total");
        if (gatewayOrder == null) {
            gatewayOrder = gateway.create(amount, (String) order.get("number"));
            rows.update("UPDATE payments SET gateway_order=? WHERE order_id=?", gatewayOrder, id);
        }
        return Map.of("key",gateway.key(),"order_id",gatewayOrder,"amount",PaymentGateway.paise(amount),"currency","INR");
    }

    @PostMapping("/{id}/verify")
    @Transactional
    Map<String,Object> verify(@PathVariable long id, @AuthenticationPrincipal Jwt principal,
                              @Valid @RequestBody Verification body) {
        long user = userId(principal);
        var order = orders.lock(id,user);
        String gatewayOrder = (String) order.get("gateway_order");
        if (!gateway.configured() || gatewayOrder == null ||
                !gateway.checkoutSignature(gatewayOrder,body.paymentId(),body.signature()))
            throw invalid("Payment signature could not be verified.");
        capture(id, order, gateway.fetch(body.paymentId()));
        return orders.detail(id,user);
    }

    @PostMapping("/{id}/sandbox")
    @Transactional
    Map<String,Object> sandbox(@PathVariable long id, @AuthenticationPrincipal Jwt principal) {
        long user = userId(principal);
        if (!sandbox) throw missing("Sandbox checkout is disabled.");
        var order = orders.lock(id,user);
        if (!"SANDBOX".equals(order.get("method"))) throw conflict("This is not a sandbox order.");
        if ("PAID".equals(order.get("payment_status"))) return orders.detail(id,user);
        if (!"AWAITING_PAYMENT".equals(order.get("status"))) throw conflict("This order cannot accept a payment.");
        markPaid(id,"demo_" + UUID.randomUUID());
        return orders.detail(id,user);
    }

    @PostMapping("/webhook")
    @Transactional
    void webhook(@RequestBody byte[] body, @RequestHeader("X-Razorpay-Signature") String signature) throws IOException {
        if (!gateway.configured() || !gateway.webhookSignature(body,signature)) throw invalid("Invalid webhook signature.");
        var event = json.readTree(body);
        String kind = event.path("event").asText();
        if (kind.equals("payment.captured")) {
            var payment = event.path("payload").path("payment").path("entity");
            var matches = rows.list("SELECT order_id FROM payments WHERE gateway_order=?", payment.path("order_id").asText());
            if (!matches.isEmpty()) {
                long id = Rows.id(matches.getFirst(),"order_id");
                capture(id,orders.lock(id,null),payment);
            }
        }
        if (kind.equals("refund.processed") || kind.equals("refund.failed")) {
            var refund = event.path("payload").path("refund").path("entity");
            rows.update("UPDATE payments SET status=? WHERE refund_id=? AND transaction_id=? AND status='REFUND_PENDING'",
                kind.equals("refund.processed") ? "REFUNDED" : "REFUND_FAILED",
                refund.path("id").asText(), refund.path("payment_id").asText());
        }
    }

    private void capture(long id, Map<String,Object> order, JsonNode payment) {
        String transaction = payment.path("id").asText();
        if (!transaction.matches("pay_[A-Za-z0-9]{1,70}") ||
            !Objects.equals(order.get("gateway_order"), payment.path("order_id").asText()) ||
            !payment.path("currency").asText().equals("INR") || !payment.path("status").asText().equals("captured") ||
            payment.path("amount").asLong(-1) != PaymentGateway.paise((BigDecimal) order.get("total")))
            throw conflict("The gateway has not captured the expected amount for this order.");
        String prior = (String) order.get("transaction_id");
        if (transaction.equals(prior)) return;
        if (prior != null) throw conflict("An earlier payment is already recorded.");
        if ("CANCELLED".equals(order.get("status"))) {
            String refund = gateway.refund(transaction, (BigDecimal) order.get("total"), id);
            rows.update("UPDATE payments SET transaction_id=?,refund_id=?,status='REFUND_PENDING' WHERE order_id=?",transaction,refund,id);
            return;
        }
        if (!"AWAITING_PAYMENT".equals(order.get("status"))) throw conflict("Order is not awaiting payment.");
        markPaid(id, transaction);
    }

    private void markPaid(long id, String transaction) {
        rows.update("UPDATE payments SET status='PAID',transaction_id=? WHERE order_id=?", transaction,id);
        orders.event(id,"PLACED");
    }
}

