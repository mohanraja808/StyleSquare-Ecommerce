package com.stylesquare.recommendations;

import com.stylesquare.catalog.Catalog;
import com.stylesquare.common.Rows;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class ProductSimilarityService {
    private final Rows rows;

    public ProductSimilarityService(Rows rows) {
        this.rows = rows;
    }

    public List<Map<String, Object>> similar(long id) {
        return rows.list(Catalog.CARDS + """
            JOIN products target ON target.id=? AND target.active=TRUE
            WHERE p.active=TRUE AND p.id<>target.id AND
                (p.category_id=target.category_id OR p.brand_id=target.brand_id OR p.product_type=target.product_type)
            ORDER BY (p.category_id=target.category_id)*4 + (p.brand_id=target.brand_id)*3 +
                (p.product_type=target.product_type)*3 +
                EXISTS(SELECT 1 FROM product_variants a JOIN product_variants b ON a.color=b.color
                    WHERE a.product_id=p.id AND b.product_id=target.id AND a.active AND b.active) DESC,
                ABS(p.price-target.price),p.id DESC LIMIT 8
            """, id);
    }

    public List<Map<String, Object>> together(long id) {
        return rows.list(Catalog.CARDS + """
            JOIN products target ON target.id=? AND target.active=TRUE
            LEFT JOIN product_recommendations rule ON rule.product_id=target.id AND rule.related_id=p.id
            LEFT JOIN (
                SELECT second_variant.product_id related,COUNT(DISTINCT o.id) score
                FROM order_items first_item JOIN product_variants first_variant ON first_variant.id=first_item.variant_id
                JOIN orders o ON o.id=first_item.order_id AND o.status NOT IN ('CANCELLED','AWAITING_PAYMENT')
                JOIN order_items second_item ON second_item.order_id=o.id
                JOIN product_variants second_variant ON second_variant.id=second_item.variant_id
                WHERE first_variant.product_id=? GROUP BY second_variant.product_id
            ) pairings ON pairings.related=p.id
            WHERE p.active=TRUE AND p.id<>target.id AND (rule.weight IS NOT NULL OR pairings.score IS NOT NULL)
            ORDER BY COALESCE(pairings.score,0) DESC,COALESCE(rule.weight,0) DESC,p.id LIMIT 8
            """, id, id);
    }
}

