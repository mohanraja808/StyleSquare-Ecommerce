package com.stylesquare.commerce;

import com.stylesquare.common.Rows;
import com.stylesquare.recommendations.UserBehaviorService;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.stylesquare.common.ApiErrors.*;

@Service
public class BagService {
    private static final BigDecimal FREE_DELIVERY = new BigDecimal("1499.00");
    private static final BigDecimal DELIVERY = new BigDecimal("79.00");
    private final Rows rows;
    private final Coupons coupons;
    private final UserBehaviorService behavior;

    public BagService(Rows rows, Coupons coupons, UserBehaviorService behavior) {
        this.rows = rows;
        this.coupons = coupons;
        this.behavior = behavior;
    }

    public record Quote(List<Map<String,Object>> items, int count, String coupon, BigDecimal original,
        BigDecimal subtotal, BigDecimal merchandiseDiscount, BigDecimal couponDiscount, BigDecimal delivery, BigDecimal total) {}

    @Transactional(readOnly=true)
    public Quote view(long user) {
        return quote(user, false, false);
    }

    Quote quote(long user, boolean lock, boolean strict) {
        String code = (String) rows.one("SELECT coupon_code FROM carts WHERE user_id=?", user).get("coupon_code");
        var items = rows.list("""
            SELECT v.id variant_id,p.id product_id,p.name,b.name brand,v.sku,v.size,v.color,v.stock,
                (v.active AND p.active) available,i.quantity,p.price,p.original_price,
                (SELECT url FROM product_images WHERE product_id=p.id ORDER BY position LIMIT 1) image
            FROM cart_items i JOIN product_variants v ON v.id=i.variant_id JOIN products p ON p.id=v.product_id
            JOIN brands b ON b.id=p.brand_id WHERE i.user_id=? ORDER BY v.id
            """ + (lock ? " FOR UPDATE" : ""), user);
        BigDecimal original = BigDecimal.ZERO, subtotal = BigDecimal.ZERO;
        int count = 0;
        for (var item : items) {
            int quantity = (int) Rows.id(item, "quantity");
            count += quantity;
            original = original.add(((BigDecimal) item.get("original_price")).multiply(BigDecimal.valueOf(quantity)));
            subtotal = subtotal.add(((BigDecimal) item.get("price")).multiply(BigDecimal.valueOf(quantity)));
        }
        var discount = coupons.discount(code, subtotal, lock, strict);
        var delivery = items.isEmpty() || subtotal.compareTo(FREE_DELIVERY) >= 0 ? BigDecimal.ZERO : DELIVERY;
        return new Quote(items,count,code,original,subtotal,original.subtract(subtotal),discount,delivery,subtotal.subtract(discount).add(delivery));
    }

    @Transactional
    public Quote quantity(long user, long variant, int quantity, boolean add) {
        rows.lockUser(user);
        if (quantity == 0) {
            rows.update("DELETE FROM cart_items WHERE user_id=? AND variant_id=?", user, variant);
            return view(user);
        }
        var available = rows.one("""
            SELECT p.id product_id,v.stock FROM product_variants v JOIN products p ON p.id=v.product_id
            WHERE v.id=? AND v.active=TRUE AND p.active=TRUE
            """, variant);
        var existing = rows.list("SELECT quantity FROM cart_items WHERE user_id=? AND variant_id=?", user, variant);
        int next = add && !existing.isEmpty() ? quantity + (int) Rows.id(existing.getFirst(),"quantity") : quantity;
        if (next > 99 || next > Rows.id(available,"stock")) throw conflict("Not enough stock for this size and color.");
        rows.update("""
            INSERT INTO cart_items(user_id,variant_id,quantity) VALUES(?,?,?)
            ON DUPLICATE KEY UPDATE quantity=?
            """, user, variant, next, next);
        behavior.interact(user, Rows.id(available, "product_id"), "BAG");
        return view(user);
    }

    @Transactional
    public Quote coupon(long user, String code) {
        rows.lockUser(user);
        String normalized = code == null ? null : code.trim().toUpperCase(Locale.ROOT);
        if (normalized != null) {
            var quote = view(user);
            if (quote.items().isEmpty()) throw invalid("Add an item before applying a coupon.");
            coupons.discount(normalized, quote.subtotal(), false, true);
        }
        rows.update("UPDATE carts SET coupon_code=? WHERE user_id=?", normalized, user);
        return view(user);
    }

    @Transactional
    public Quote moveToWishlist(long user, long variant) {
        rows.lockUser(user);
        var item = rows.one("""
            SELECT v.product_id FROM cart_items i JOIN product_variants v ON v.id=i.variant_id
            WHERE i.user_id=? AND i.variant_id=?
            """, user, variant);
        long product = Rows.id(item, "product_id");
        rows.update("INSERT INTO wishlist_items VALUES(?,?) ON DUPLICATE KEY UPDATE product_id=product_id", user, product);
        rows.update("DELETE FROM cart_items WHERE user_id=? AND variant_id=?", user, variant);
        behavior.interact(user, product, "WISHLIST");
        return view(user);
    }
}

