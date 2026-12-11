package com.stylesquare.catalog;

import com.stylesquare.common.Rows;
import com.stylesquare.recommendations.UserBehaviorService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static com.stylesquare.security.Accounts.userId;
import static com.stylesquare.common.ApiErrors.*;

@RestController
@RequestMapping("/api")
public class Catalog {
    public static final String FROM = """
        FROM products p JOIN brands b ON b.id=p.brand_id JOIN categories c ON c.id=p.category_id
        LEFT JOIN (SELECT product_id,AVG(rating) rating,COUNT(*) review_count FROM reviews WHERE visible=TRUE GROUP BY product_id) r ON r.product_id=p.id
        """;
    public static final String CARDS = """
        SELECT p.id,p.name,p.price,p.original_price,p.product_type,b.name brand,c.name category,p.created_at,
        ROUND(100*(p.original_price-p.price)/p.original_price) discount,
        COALESCE(r.rating,0) rating,COALESCE(r.review_count,0) review_count,
        (SELECT url FROM product_images i WHERE i.product_id=p.id ORDER BY position LIMIT 1) image
        """ + FROM;
    private final Rows rows;
    private final ProductRepository products;
    private final UserBehaviorService behavior;

    public Catalog(Rows rows, ProductRepository products, UserBehaviorService behavior) {
        this.rows = rows;
        this.products = products;
        this.behavior = behavior;
    }

    @GetMapping("/catalog/options")
    Map<String, Object> options() {
        return Map.of("brands", rows.list("SELECT * FROM brands ORDER BY name"),
            "categories", rows.list("SELECT * FROM categories ORDER BY id"),
            "sizes", rows.jdbc().queryForList("SELECT DISTINCT size FROM product_variants WHERE active=TRUE ORDER BY size", String.class),
            "colors", rows.jdbc().queryForList("SELECT DISTINCT color FROM product_variants WHERE active=TRUE ORDER BY color", String.class));
    }

    @GetMapping("/catalog/offers")
    List<Map<String, Object>> offers() {
        return rows.list("""
            SELECT code,kind,amount,minimum,maximum FROM coupons
            WHERE active=TRUE AND advertised=TRUE AND expires_at>CURRENT_TIMESTAMP AND used<usage_limit
            ORDER BY expires_at,code LIMIT 3
            """);
    }

    @GetMapping("/products")
    Map<String, Object> list(@RequestParam(defaultValue="") String q, @RequestParam(defaultValue="") String category,
        @RequestParam(defaultValue="") String brand, @RequestParam(defaultValue="") String size,
        @RequestParam(defaultValue="") String color, @RequestParam(required=false) BigDecimal min,
        @RequestParam(required=false) BigDecimal max, @RequestParam(required=false) Integer rating,
        @RequestParam(defaultValue="newest") String sort, @RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="12") int limit) {
        if (page < 0 || page > 10000 || limit < 1 || limit > 60 || q.length() > 160 ||
            (min != null && min.signum() < 0) || (max != null && max.signum() < 0) ||
            (min != null && max != null && min.compareTo(max) > 0) || (rating != null && (rating < 1 || rating > 5)))
            throw invalid("Invalid catalog filter.");
        var where = new StringBuilder(" WHERE p.active=TRUE");
        var values = new ArrayList<Object>();
        if (!q.isBlank()) {
            String term = "%" + q.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            where.append(" AND (p.name LIKE ? ESCAPE '!' OR b.name LIKE ? ESCAPE '!' OR c.name LIKE ? ESCAPE '!')");
            values.addAll(List.of(term, term, term));
        }
        filter(where, values, " AND c.name=?", category.isBlank() ? null : category);
        filter(where, values, " AND b.name=?", brand.isBlank() ? null : brand);
        filter(where, values, " AND p.price>=?", min);
        filter(where, values, " AND p.price<=?", max);
        filter(where, values, " AND r.rating>=?", rating);
        if (!size.isBlank() || !color.isBlank()) {
            where.append(" AND EXISTS (SELECT 1 FROM product_variants v WHERE v.product_id=p.id AND v.active=TRUE AND v.stock>0");
            filter(where, values, " AND v.size=?", size.isBlank() ? null : size);
            filter(where, values, " AND v.color=?", color.isBlank() ? null : color);
            where.append(")");
        }
        String order = switch (sort) {
            case "price-asc" -> "p.price ASC";
            case "price-desc" -> "p.price DESC";
            case "popularity" -> """
                COALESCE((SELECT SUM(hits) FROM product_views WHERE product_id=p.id),0) +
                COALESCE((SELECT SUM(oi.quantity)*5 FROM order_items oi JOIN orders o ON o.id=oi.order_id
                    JOIN product_variants v ON v.id=oi.variant_id WHERE v.product_id=p.id
                    AND o.status NOT IN ('CANCELLED','AWAITING_PAYMENT')),0) DESC
                """;
            case "newest" -> "p.created_at DESC";
            default -> throw invalid("Unknown sort order.");
        };
        Long total = rows.jdbc().queryForObject("SELECT COUNT(*) " + FROM + where, Long.class, values.toArray());
        values.add(limit);
        values.add(page * limit);
        return Map.of("items", rows.list(CARDS + where + " ORDER BY " + order + ", p.id DESC LIMIT ? OFFSET ?", values.toArray()),
            "page", page, "limit", limit, "total", Objects.requireNonNull(total));
    }

    private static void filter(StringBuilder where, List<Object> parameters, String clause, Object value) {
        if (value != null) {
            where.append(clause);
            parameters.add(value);
        }
    }

    @GetMapping("/products/{id}")
    Map<String, Object> detail(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
        Product.Detail detail = products.findByIdAndActiveTrue(id)
            .orElseThrow(() -> missing("Product not found.")).detail();
        var response = new LinkedHashMap<>(rows.one(CARDS + " WHERE p.id=? AND p.active=TRUE", id));
        response.put("description", detail.description());
        response.put("specifications", detail.specifications());
        response.put("images", rows.jdbc().queryForList("SELECT url FROM product_images WHERE product_id=? ORDER BY position", String.class, id));
        response.put("variants", rows.list("SELECT id,sku,size,color,stock FROM product_variants WHERE product_id=? AND active=TRUE ORDER BY id", id));
        response.put("reviews", rows.list("SELECT u.name,r.rating,r.body,r.created_at FROM reviews r JOIN users u ON u.id=r.user_id WHERE r.product_id=? AND r.visible=TRUE ORDER BY r.created_at DESC LIMIT 30", id));
        return response;
    }

    @PostMapping("/products/{id}/view")
    void view(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
        products.findByIdAndActiveTrue(id).orElseThrow(() -> missing("Product not found."));
        behavior.recordView(userId(user), id);
    }

    record Review(@Min(1) @Max(5) int rating, @NotBlank @Size(max=1200) String body) {}

    @PutMapping("/products/{id}/review")
    void review(@PathVariable long id, @AuthenticationPrincipal Jwt user, @Valid @RequestBody Review input) {
        if (rows.list("""
            SELECT o.id FROM orders o JOIN order_items i ON i.order_id=o.id JOIN product_variants v ON v.id=i.variant_id
            WHERE o.user_id=? AND o.status='DELIVERED' AND v.product_id=? LIMIT 1
            """, userId(user), id).isEmpty()) throw invalid("Only verified buyers can review delivered items.");
        rows.update("""
            INSERT INTO reviews(product_id,user_id,rating,body) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE rating=?,body=?,visible=TRUE
            """, id, userId(user), input.rating(), input.body(), input.rating(), input.body());
    }
}



