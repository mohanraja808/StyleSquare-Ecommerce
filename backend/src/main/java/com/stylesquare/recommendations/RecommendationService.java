package com.stylesquare.recommendations;

import com.stylesquare.catalog.Catalog;
import com.stylesquare.common.Rows;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class RecommendationService {
    private final Rows rows;
    private final ProductSimilarityService similarity;
    private final TrendingProductService trending;

    public RecommendationService(Rows rows, ProductSimilarityService similarity, TrendingProductService trending) {
        this.rows = rows;
        this.similarity = similarity;
        this.trending = trending;
    }

    public List<Map<String, Object>> personalized(long user) {
        var recommendations = rows.list("""
            WITH signals AS (
                SELECT product_id, LEAST(hits,10) weight FROM product_views WHERE user_id=? AND viewed_at>DATE_SUB(NOW(),INTERVAL 90 DAY)
                UNION ALL SELECT product_id,5 FROM wishlist_items WHERE user_id=?
                UNION ALL SELECT v.product_id,8 FROM cart_items i JOIN product_variants v ON v.id=i.variant_id WHERE i.user_id=?
                UNION ALL SELECT v.product_id,12 FROM orders o JOIN order_items i ON i.order_id=o.id
                    JOIN product_variants v ON v.id=i.variant_id WHERE o.user_id=? AND o.status NOT IN ('CANCELLED','AWAITING_PAYMENT')
                UNION ALL SELECT product_id,LEAST(COUNT(*),5) FROM user_interactions WHERE user_id=?
                    AND created_at>DATE_SUB(NOW(),INTERVAL 30 DAY) GROUP BY product_id
            )
            """ + Catalog.CARDS + """
            JOIN (SELECT candidate.id,SUM(s.weight*((candidate.category_id=source.category_id)*2+
                (candidate.brand_id=source.brand_id)*3+(candidate.product_type=source.product_type))) score
                FROM products candidate JOIN products source ON source.id<>candidate.id
                    AND (candidate.category_id=source.category_id OR candidate.brand_id=source.brand_id OR candidate.product_type=source.product_type)
                JOIN signals s ON s.product_id=source.id WHERE candidate.active=TRUE GROUP BY candidate.id
            ) affinity ON affinity.id=p.id ORDER BY affinity.score DESC,p.id DESC LIMIT 8
            """, user, user, user, user, user);
        return recommendations.isEmpty() ? trending.trending() : recommendations;
    }

    public List<Map<String, Object>> cart(long user) {
        var products = rows.jdbc().queryForList("""
            SELECT DISTINCT v.product_id FROM cart_items i JOIN product_variants v ON i.variant_id=v.id WHERE i.user_id=?
            """, Long.class, user);
        var recommendations = new LinkedHashMap<Long, Map<String, Object>>();
        for (long id : products) {
            for (var item : similarity.together(id)) recommendations.putIfAbsent(Rows.id(item,"id"),item);
            for (var item : similarity.similar(id)) recommendations.putIfAbsent(Rows.id(item,"id"),item);
        }
        for (var item : personalized(user)) recommendations.putIfAbsent(Rows.id(item,"id"),item);
        products.forEach(recommendations::remove);
        return recommendations.values().stream().limit(8).toList();
    }

    public List<Map<String, Object>> recentlyViewed(long user) {
        return rows.list(Catalog.CARDS + """
            JOIN product_views views ON views.product_id=p.id WHERE views.user_id=? AND p.active=TRUE
            ORDER BY views.viewed_at DESC,p.id DESC LIMIT 8
            """, user);
    }
}


