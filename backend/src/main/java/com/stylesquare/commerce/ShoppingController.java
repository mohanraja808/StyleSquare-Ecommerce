package com.stylesquare.commerce;

import com.stylesquare.catalog.Catalog;
import com.stylesquare.common.Rows;
import com.stylesquare.recommendations.UserBehaviorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.stylesquare.security.Accounts.userId;
import static com.stylesquare.common.ApiErrors.invalid;

@RestController
@RequestMapping("/api")
public class ShoppingController {
    private final BagService bags;
    private final Rows rows;
    private final UserBehaviorService behavior;

    public ShoppingController(BagService bags, Rows rows, UserBehaviorService behavior) {
        this.bags = bags;
        this.rows = rows;
        this.behavior = behavior;
    }

    record Quantity(@Min(1) @Max(99) int quantity) {}
    record Code(@NotBlank @Size(max=40) String code) {}
    record Variant(@Positive long variantId) {}

    @GetMapping("/cart") BagService.Quote bag(@AuthenticationPrincipal Jwt user) { return bags.view(userId(user)); }

    @PostMapping("/cart/items/{variant}")
    BagService.Quote add(@AuthenticationPrincipal Jwt user, @PathVariable long variant, @Valid @RequestBody Quantity body) {
        return bags.quantity(userId(user), variant, body.quantity(), true);
    }

    @PutMapping("/cart/items/{variant}")
    BagService.Quote quantity(@AuthenticationPrincipal Jwt user, @PathVariable long variant, @Valid @RequestBody Quantity body) {
        return bags.quantity(userId(user), variant, body.quantity(), false);
    }

    @DeleteMapping("/cart/items/{variant}")
    BagService.Quote remove(@AuthenticationPrincipal Jwt user, @PathVariable long variant) {
        return bags.quantity(userId(user), variant, 0, false);
    }

    @PostMapping("/cart/items/{variant}/wishlist")
    BagService.Quote save(@AuthenticationPrincipal Jwt user, @PathVariable long variant) {
        return bags.moveToWishlist(userId(user), variant);
    }

    @PutMapping("/cart/coupon")
    BagService.Quote coupon(@AuthenticationPrincipal Jwt user, @Valid @RequestBody Code body) {
        return bags.coupon(userId(user), body.code());
    }

    @DeleteMapping("/cart/coupon")
    BagService.Quote removeCoupon(@AuthenticationPrincipal Jwt user) { return bags.coupon(userId(user), null); }

    @GetMapping("/wishlist")
    List<Map<String,Object>> wishlist(@AuthenticationPrincipal Jwt user) {
        return rows.list(Catalog.CARDS + " JOIN wishlist_items w ON w.product_id=p.id WHERE w.user_id=? AND p.active=TRUE ORDER BY p.id DESC", userId(user));
    }

    @PutMapping("/wishlist/{id}")
    @Transactional
    void saveProduct(@AuthenticationPrincipal Jwt user, @PathVariable long id) {
        long uid = userId(user);
        rows.lockUser(uid);
        rows.one("SELECT id FROM products WHERE id=? AND active=TRUE", id);
        if (rows.update("INSERT INTO wishlist_items VALUES(?,?) ON DUPLICATE KEY UPDATE product_id=product_id", uid, id) == 1)
            behavior.interact(uid, id, "WISHLIST");
    }

    @DeleteMapping("/wishlist/{id}")
    @Transactional
    void removeProduct(@AuthenticationPrincipal Jwt user, @PathVariable long id) {
        long uid = userId(user);
        rows.lockUser(uid);
        rows.update("DELETE FROM wishlist_items WHERE user_id=? AND product_id=?", uid, id);
    }

    @PostMapping("/wishlist/{id}/cart")
    @Transactional
    BagService.Quote move(@AuthenticationPrincipal Jwt user, @PathVariable long id, @Valid @RequestBody Variant body) {
        long uid = userId(user);
        rows.lockUser(uid);
        if (rows.list("""
            SELECT w.product_id FROM wishlist_items w JOIN product_variants v ON v.product_id=w.product_id
            WHERE w.user_id=? AND w.product_id=? AND v.id=?
            """, uid, id, body.variantId()).isEmpty()) throw invalid("Select a variant from the saved product.");
        var quote = bags.quantity(uid, body.variantId(), 1, true);
        rows.update("DELETE FROM wishlist_items WHERE user_id=? AND product_id=?", uid, id);
        return quote;
    }
}

