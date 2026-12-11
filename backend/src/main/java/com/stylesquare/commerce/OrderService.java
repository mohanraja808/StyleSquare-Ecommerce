package com.stylesquare.commerce;

import com.stylesquare.common.Rows;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.stylesquare.common.ApiErrors.*;

@Service
public class OrderService {
    private static final List<String> PROGRESS = List.of("PLACED","CONFIRMED","PACKED","SHIPPED","OUT_FOR_DELIVERY","DELIVERED");
    private static final String SUMMARY = """
        SELECT o.id,o.number,o.total,o.status,o.address_snapshot,o.created_at,o.updated_at,
            DATE_ADD(o.created_at,INTERVAL 5 DAY) estimated_delivery,p.method,p.status payment_status,p.transaction_id,p.refund_id
        FROM orders o JOIN payments p ON p.order_id=o.id
        """;
    private final Rows rows;
    private final BagService bag;
    private final PaymentGateway gateway;
    private final boolean sandbox;

    public OrderService(Rows rows, BagService bag, PaymentGateway gateway,
                        @Value("${SHOP_SANDBOX_PAYMENTS:false}") boolean sandbox) {
        this.rows = rows;
        this.bag = bag;
        this.gateway = gateway;
        this.sandbox = sandbox;
    }

    public List<String> methods() {
        var methods = new ArrayList<>(List.of("COD"));
        if (gateway.configured()) methods.add("RAZORPAY");
        if (sandbox) methods.add("SANDBOX");
        return methods;
    }

    @Transactional
    public Map<String,Object> checkout(long user, long addressId, String method, String requestKey) {
        rows.lockUser(user);
        var existing = rows.list("SELECT id FROM orders WHERE user_id=? AND request_key=? FOR UPDATE", user, requestKey);
        if (!existing.isEmpty()) return detail(Rows.id(existing.getFirst(),"id"),user);
        if (!methods().contains(method)) throw invalid("Payment method is unavailable.");
        var address = rows.one("SELECT recipient,line,city,state,postal,phone FROM addresses WHERE id=? AND user_id=?", addressId, user);
        var quote = bag.quote(user,true,true);
        if (quote.items().isEmpty()) throw invalid("The shopping bag is empty.");
        for (var item : quote.items()) {
            if (!Rows.flag(item,"available") || Rows.id(item,"quantity") > Rows.id(item,"stock"))
                throw conflict("Availability changed for " + item.get("name") + ". Update your bag and try again.");
        }
        if (!method.equals("COD") && quote.total().signum() == 0) throw invalid("Select Cash on Delivery for a zero-total order.");
        String status = method.equals("COD") ? "PLACED" : "AWAITING_PAYMENT";
        String delivery = String.join(", ", List.of("recipient","line","city","state","postal","phone").stream()
            .map(key -> (String) address.get(key)).toList());
        long id = rows.insert("""
            INSERT INTO orders(number,user_id,request_key,coupon_code,total,address_snapshot,status) VALUES(?,?,?,?,?,?,?)
            """, "SQ-" + UUID.randomUUID(), user, requestKey, quote.coupon(), quote.total(), delivery, status);
        for (var item : quote.items()) {
            long variant = Rows.id(item,"variant_id");
            long units = Rows.id(item,"quantity");
            rows.update("UPDATE product_variants SET stock=stock-? WHERE id=?", units, variant);
            rows.update("INSERT INTO order_items VALUES(?,?,?,?,?,?,?,?)", id, variant, item.get("name"),
                item.get("sku"), item.get("size"), item.get("color"), item.get("price"), units);
        }
        if (quote.coupon() != null) rows.update("UPDATE coupons SET used=used+1 WHERE code=?", quote.coupon());
        rows.update("INSERT INTO payments(order_id,method,status) VALUES(?,?,'PENDING')", id, method);
        event(id,status);
        rows.update("DELETE FROM cart_items WHERE user_id=?", user);
        rows.update("UPDATE carts SET coupon_code=NULL WHERE user_id=?", user);
        return detail(id,user);
    }

    public List<Map<String,Object>> list(long user) {
        return rows.list(SUMMARY + " WHERE o.user_id=? ORDER BY o.id DESC LIMIT 100", user);
    }

    public Map<String,Object> detail(long id, Long user) {
        var result = new LinkedHashMap<>(user == null ? rows.one(SUMMARY + " WHERE o.id=?", id) :
            rows.one(SUMMARY + " WHERE o.id=? AND o.user_id=?", id, user));
        result.put("items", rows.list("""
            SELECT i.name,i.sku,i.size,i.color,i.price,i.quantity,v.product_id FROM order_items i
            JOIN product_variants v ON v.id=i.variant_id WHERE i.order_id=? ORDER BY i.variant_id
            """, id));
        result.put("timeline", rows.list("SELECT status,created_at FROM order_events WHERE order_id=? ORDER BY id", id));
        return result;
    }

    Map<String,Object> lock(long id, Long user) {
        String sql = """
            SELECT o.id,o.number,o.total,o.status,o.coupon_code,p.method,p.status AS payment_status,
                p.gateway_order,p.transaction_id,p.refund_id
            FROM orders o JOIN payments p ON p.order_id=o.id WHERE o.id=?
            """;
        return user == null ? rows.one(sql + " FOR UPDATE", id) : rows.one(sql + " AND o.user_id=? FOR UPDATE", id, user);
    }

    @Transactional
    public Map<String,Object> cancel(long id, Long user) {
        var order = lock(id,user);
        String status = (String) order.get("status");
        if (status.equals("CANCELLED")) return detail(id,user);
        if (!List.of("AWAITING_PAYMENT","PLACED","CONFIRMED","PACKED").contains(status))
            throw conflict("This order has already left the warehouse.");
        String payment = (String) order.get("payment_status");
        String method = (String) order.get("method");
        if (payment.equals("PAID") && method.equals("RAZORPAY")) {
            String refund = gateway.refund((String) order.get("transaction_id"), (BigDecimal) order.get("total"), id);
            rows.update("UPDATE payments SET status='REFUND_PENDING',refund_id=? WHERE order_id=?", refund, id);
        } else {
            rows.update("UPDATE payments SET status=? WHERE order_id=?", payment.equals("PAID") ? "REFUNDED" : "VOID", id);
        }
        var items = rows.list("SELECT variant_id,quantity FROM order_items WHERE order_id=? ORDER BY variant_id", id);
        for (var item : items) rows.update("UPDATE product_variants SET stock=stock+? WHERE id=?", item.get("quantity"), item.get("variant_id"));
        if (order.get("coupon_code") != null) rows.update("UPDATE coupons SET used=used-1 WHERE code=?", order.get("coupon_code"));
        event(id,"CANCELLED");
        return detail(id,user);
    }

    @Transactional
    public void expirePayment(long id) {
        var order = lock(id, null);
        if ("AWAITING_PAYMENT".equals(order.get("status"))) cancel(id, null);
    }

    @Transactional
    public Map<String,Object> advance(long id, String next) {
        var order = lock(id,null);
        String current = (String) order.get("status");
        int stage = PROGRESS.indexOf(current);
        if (stage < 0 || stage + 1 >= PROGRESS.size() || !PROGRESS.get(stage + 1).equals(next))
            throw conflict("Invalid fulfillment transition.");
        if (next.equals("DELIVERED") && order.get("method").equals("COD"))
            rows.update("UPDATE payments SET status='PAID' WHERE order_id=?", id);
        event(id,next);
        return detail(id,null);
    }

    void event(long id, String status) {
        rows.update("UPDATE orders SET status=? WHERE id=?", status,id);
        rows.update("INSERT INTO order_events(order_id,status) VALUES(?,?)", id,status);
    }
}


