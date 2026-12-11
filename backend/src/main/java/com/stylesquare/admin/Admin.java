package com.stylesquare.admin;

import com.stylesquare.commerce.OrderService;
import com.stylesquare.common.Rows;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.stylesquare.common.ApiErrors.*;
import static com.stylesquare.security.Accounts.userId;

@RestController
@RequestMapping("/api/admin")
public class Admin {
    private final Rows rows;
    private final OrderService orders;

    public Admin(Rows rows, OrderService orders) {
        this.rows = rows;
        this.orders = orders;
    }

    record Name(@NotBlank @Size(max=80) String name) {}
    record Enabled(@NotNull Boolean enabled) {}
    record Status(@NotBlank @Size(max=24) String status) {}
    record Stock(@Min(0) @Max(1_000_000) int stock) {}
    record Variant(@NotBlank @Size(max=60) String sku, @NotBlank @Size(max=24) String size,
                   @NotBlank @Size(max=40) String color, @Min(0) @Max(1_000_000) int stock) {}
    record Product(@NotBlank @Size(max=160) String name, @Positive long brandId, @Positive long categoryId,
                   @NotBlank @Size(max=15000) String description, @NotBlank @Size(max=1000) String specifications,
                   @NotBlank @Size(max=80) String productType,
                   @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal originalPrice,
                   @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2) BigDecimal price,
                   boolean active, @NotNull @Size(max=8) List<@NotBlank @Size(max=1000) String> images) {}
    record Coupon(@Pattern(regexp="PERCENT|FIXED") @NotBlank String kind,
                  @NotNull @Positive @Digits(integer=8,fraction=2) BigDecimal amount,
                  @NotNull @PositiveOrZero @Digits(integer=8,fraction=2) BigDecimal minimum,
                  @Positive @Digits(integer=8,fraction=2) BigDecimal maximum,
                  @NotNull Instant expiresAt, @Min(1) int usageLimit, boolean active, boolean advertised) {}

    @GetMapping("/dashboard")
    Map<String,Object> dashboard() {
        return Map.of("totals",rows.one("""
                SELECT (SELECT COUNT(*) FROM users u JOIN user_roles ur ON ur.user_id=u.id WHERE ur.role_name='CUSTOMER') customers,
                (SELECT COUNT(*) FROM products WHERE active=TRUE) products,COUNT(*) orders,
                COALESCE(SUM(CASE WHEN p.status='PAID' THEN o.total ELSE 0 END),0) revenue,
                COALESCE(SUM(o.status NOT IN ('DELIVERED','CANCELLED')),0) pending,
                COALESCE(SUM(o.status='DELIVERED'),0) delivered,COALESCE(SUM(o.status='CANCELLED'),0) cancelled
                FROM orders o JOIN payments p ON p.order_id=o.id
                """),
            "lowStock",rows.list("""
                SELECT p.name,v.sku,v.stock FROM product_variants v JOIN products p ON p.id=v.product_id
                WHERE v.stock<6 AND v.active=TRUE AND p.active=TRUE ORDER BY v.stock,v.sku LIMIT 20
                """),
            "recentOrders",rows.list("SELECT id,number,status,total,created_at FROM orders ORDER BY id DESC LIMIT 10"),
            "monthlySales",rows.list("""
                SELECT DATE_FORMAT(o.created_at,'%Y-%m') month,SUM(o.total) revenue
                FROM orders o JOIN payments p ON p.order_id=o.id WHERE p.status='PAID'
                AND o.created_at>=DATE_SUB(CURRENT_TIMESTAMP,INTERVAL 12 MONTH) GROUP BY month ORDER BY month
                """),
            "topProducts",rows.list("""
                SELECT p.name,SUM(i.quantity) units FROM order_items i JOIN product_variants v ON v.id=i.variant_id
                JOIN products p ON p.id=v.product_id JOIN orders o ON o.id=i.order_id
                WHERE o.status NOT IN ('CANCELLED','AWAITING_PAYMENT') GROUP BY p.id,p.name ORDER BY units DESC LIMIT 10
                """));
    }

    @GetMapping("/customers")
    List<Map<String,Object>> customers(@RequestParam(defaultValue="0") int page) {
        return rows.list("""
            SELECT u.id,u.email,u.name,u.enabled,u.created_at FROM users u JOIN user_roles ur ON ur.user_id=u.id
            WHERE ur.role_name='CUSTOMER' ORDER BY u.id DESC LIMIT 50 OFFSET ?
            """, offset(page));
    }

    @PatchMapping("/customers/{id}")
    void customer(@PathVariable long id, @Valid @RequestBody Enabled body, @AuthenticationPrincipal Jwt admin) {
        if (userId(admin) == id) throw invalid("You cannot disable your own account.");
        if (rows.update("""
            UPDATE users u JOIN user_roles ur ON ur.user_id=u.id AND ur.role_name='CUSTOMER'
            SET u.enabled=?,u.token_version=u.token_version+1 WHERE u.id=?
            """, body.enabled(),id) == 0) throw missing("Customer not found.");
    }

    @GetMapping("/products")
    List<Map<String,Object>> products(@RequestParam(defaultValue="0") int page) {
        return rows.list("""
            SELECT p.*,b.name brand,c.name category FROM products p JOIN brands b ON b.id=p.brand_id
            JOIN categories c ON c.id=p.category_id ORDER BY p.id DESC LIMIT 50 OFFSET ?
            """, offset(page));
    }

    @GetMapping("/products/{id}")
    Map<String,Object> product(@PathVariable long id) {
        var item = new LinkedHashMap<>(rows.one("SELECT * FROM products WHERE id=?",id));
        item.put("images",rows.jdbc().queryForList("SELECT url FROM product_images WHERE product_id=? ORDER BY position",String.class,id));
        item.put("variants",rows.list("SELECT * FROM product_variants WHERE product_id=? ORDER BY id",id));
        return item;
    }

    @PostMapping("/products")
    @Transactional
    Map<String,Long> addProduct(@Valid @RequestBody Product body) {
        validate(body);
        long id=rows.insert("""
            INSERT INTO products(name,brand_id,category_id,description,specifications,product_type,original_price,price,active)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,body.name(),body.brandId(),body.categoryId(),body.description(),body.specifications(),body.productType(),
            body.originalPrice(),body.price(),body.active());
        images(id,body.images());
        return Map.of("id",id);
    }

    @PutMapping("/products/{id}")
    @Transactional
    void updateProduct(@PathVariable long id, @Valid @RequestBody Product body) {
        validate(body);
        rows.one("SELECT id FROM products WHERE id=? FOR UPDATE",id);
        rows.update("""
            UPDATE products SET name=?,brand_id=?,category_id=?,description=?,specifications=?,
                product_type=?,original_price=?,price=?,active=? WHERE id=?
            """,body.name(),body.brandId(),body.categoryId(),body.description(),body.specifications(),body.productType(),
            body.originalPrice(),body.price(),body.active(),id);
        images(id,body.images());
    }

    private void validate(Product body) {
        if (body.originalPrice().compareTo(body.price()) < 0) throw invalid("List price must be at least the selling price.");
        rows.one("SELECT id FROM brands WHERE id=?",body.brandId());
        rows.one("SELECT id FROM categories WHERE id=?",body.categoryId());
        for (String url : body.images()) {
            if (url.matches("/editorial/[a-z0-9-]+[.]jpg")) continue;
            if (url.matches("/api/catalog/media/[a-f0-9-]{36}")) {
                rows.one("SELECT id FROM media WHERE id=?", url.substring(url.lastIndexOf('/')+1));
                continue;
            }
            try {
                URI parsed=URI.create(url);
                if (!"https".equals(parsed.getScheme()) || parsed.getHost()==null || parsed.getUserInfo()!=null)
                    throw invalid("Use HTTPS URLs or uploaded product images.");
            } catch (IllegalArgumentException failure) {
                throw invalid("Invalid image URL.");
            }
        }
    }

    private void images(long id,List<String> urls) {
        rows.update("DELETE FROM product_images WHERE product_id=?",id);
        for (int position=0;position<urls.size();position++)
            rows.update("INSERT INTO product_images(product_id,url,position) VALUES(?,?,?)",id,urls.get(position),position);
    }

    @DeleteMapping("/products/{id}")
    void archive(@PathVariable long id) { rows.update("UPDATE products SET active=FALSE WHERE id=?",id); }

    @PostMapping("/products/{id}/variants")
    Map<String,Long> variant(@PathVariable long id,@Valid @RequestBody Variant body) {
        return Map.of("id",rows.insert("INSERT INTO product_variants(product_id,sku,size,color,stock) VALUES(?,?,?,?,?)",
            id,body.sku().trim(),body.size().trim(),body.color().trim(),body.stock()));
    }

    @PutMapping("/variants/{id}/stock")
    void stock(@PathVariable long id,@Valid @RequestBody Stock body) {
        if(rows.update("UPDATE product_variants SET stock=? WHERE id=?",body.stock(),id)==0) throw missing("Variant not found.");
    }

    @PatchMapping("/variants/{id}")
    void variantActive(@PathVariable long id,@Valid @RequestBody Enabled body) {
        if(rows.update("UPDATE product_variants SET active=? WHERE id=?",body.enabled(),id)==0) throw missing("Variant not found.");
    }

    @PostMapping("/{table:brands|categories}")
    Map<String,Long> addTerm(@PathVariable String table,@Valid @RequestBody Name body) {
        return Map.of("id",rows.insert("INSERT INTO " + taxonomy(table) + "(name) VALUES(?)",body.name().trim()));
    }

    @PutMapping("/{table:brands|categories}/{id}")
    void updateTerm(@PathVariable String table,@PathVariable long id,@Valid @RequestBody Name body) {
        if(rows.update("UPDATE " + taxonomy(table) + " SET name=? WHERE id=?",body.name().trim(),id)==0)
            throw missing("Taxonomy record not found.");
    }

    @DeleteMapping("/{table:brands|categories}/{id}")
    void deleteTerm(@PathVariable String table,@PathVariable long id) {
        rows.update("DELETE FROM " + taxonomy(table) + " WHERE id=?",id);
    }

    private static String taxonomy(String table) {
        return switch(table) {
            case "brands" -> "brands";
            case "categories" -> "categories";
            default -> throw invalid("Unknown taxonomy.");
        };
    }

    @GetMapping("/coupons")
    List<Map<String,Object>> coupons(@RequestParam(defaultValue="0") int page) {
        return rows.list("SELECT * FROM coupons ORDER BY code LIMIT 50 OFFSET ?",offset(page));
    }

    @PutMapping("/coupons/{code}")
    void coupon(@PathVariable String code,@Valid @RequestBody Coupon body) {
        code=code.toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9_-]{2,40}") || (body.kind().equals("PERCENT") && body.amount().compareTo(BigDecimal.valueOf(100))>0))
            throw invalid("Invalid coupon code or percentage.");
        var expiry=Timestamp.from(body.expiresAt());
        rows.update("""
            INSERT INTO coupons(code,kind,amount,minimum,maximum,expires_at,usage_limit,active,advertised)
            VALUES(?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE kind=?,amount=?,minimum=?,maximum=?,expires_at=?,usage_limit=?,active=?,advertised=?
            """,code,body.kind(),body.amount(),body.minimum(),body.maximum(),expiry,body.usageLimit(),body.active(),body.advertised(),
            body.kind(),body.amount(),body.minimum(),body.maximum(),expiry,body.usageLimit(),body.active(),body.advertised());
    }

    @DeleteMapping("/coupons/{code}")
    void disableCoupon(@PathVariable String code) { rows.update("UPDATE coupons SET active=FALSE WHERE code=?",code); }

    @GetMapping("/orders")
    List<Map<String,Object>> orderList(@RequestParam(defaultValue="0") int page) {
        return rows.list("""
            SELECT o.id,o.number,o.status,o.total,o.created_at,p.method,p.status payment_status
            FROM orders o JOIN payments p ON p.order_id=o.id ORDER BY o.id DESC LIMIT 50 OFFSET ?
            """,offset(page));
    }

    @GetMapping("/orders/{id}")
    Map<String,Object> order(@PathVariable long id) { return orders.detail(id,null); }

    @PatchMapping("/orders/{id}")
    Map<String,Object> orderStatus(@PathVariable long id,@Valid @RequestBody Status body) {
        return body.status().equals("CANCELLED") ? orders.cancel(id,null) : orders.advance(id,body.status());
    }

    @GetMapping("/reviews")
    List<Map<String,Object>> reviews(@RequestParam(defaultValue="0") int page) {
        return rows.list("""
            SELECT r.*,p.name product,u.name customer FROM reviews r JOIN products p ON p.id=r.product_id
            JOIN users u ON u.id=r.user_id ORDER BY r.created_at DESC,r.product_id,r.user_id LIMIT 50 OFFSET ?
            """,offset(page));
    }

    @PatchMapping("/reviews/{product}/{customer}")
    void review(@PathVariable long product,@PathVariable long customer,@Valid @RequestBody Enabled body) {
        rows.update("UPDATE reviews SET visible=? WHERE product_id=? AND user_id=?",body.enabled(),product,customer);
    }

    private static int offset(int page) {
        if (page<0 || page>10000) throw invalid("Invalid page.");
        return page*50;
    }
}




