package com.stylesquare.commerce;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.stylesquare.security.Accounts.userId;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    record Checkout(@Positive long addressId, @NotBlank @Size(max=16) String method) {}

    @GetMapping("/methods") List<String> methods() { return orders.methods(); }

    @PostMapping
    Map<String,Object> checkout(@AuthenticationPrincipal Jwt user,
        @RequestHeader("Idempotency-Key") @Pattern(regexp="[a-zA-Z0-9_-]{8,64}") String key,
        @Valid @RequestBody Checkout body) {
        return orders.checkout(userId(user),body.addressId(),body.method(),key);
    }

    @GetMapping List<Map<String,Object>> list(@AuthenticationPrincipal Jwt user) { return orders.list(userId(user)); }

    @GetMapping("/{id}") Map<String,Object> detail(@AuthenticationPrincipal Jwt user, @PathVariable long id) {
        return orders.detail(id,userId(user));
    }

    @PostMapping("/{id}/cancel") Map<String,Object> cancel(@AuthenticationPrincipal Jwt user, @PathVariable long id) {
        return orders.cancel(id,userId(user));
    }
}

