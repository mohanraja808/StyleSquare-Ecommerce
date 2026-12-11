package com.stylesquare.recommendations;

import com.stylesquare.catalog.Catalog;
import com.stylesquare.common.Rows;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class TrendingProductService {
    private final Rows rows;

    public TrendingProductService(Rows rows) {
        this.rows = rows;
    }

    public List<Map<String, Object>> trending() {
        return rows.list(Catalog.CARDS + """
            WHERE p.active=TRUE ORDER BY
            COALESCE((SELECT SUM(hits) FROM product_views WHERE product_id=p.id AND viewed_at>DATE_SUB(NOW(),INTERVAL 30 DAY)),0)
            + COALESCE((SELECT SUM(i.quantity)*5 FROM order_items i JOIN product_variants v ON v.id=i.variant_id
                JOIN orders o ON o.id=i.order_id WHERE v.product_id=p.id AND o.status NOT IN ('CANCELLED','AWAITING_PAYMENT')
                AND o.created_at>DATE_SUB(NOW(),INTERVAL 30 DAY)),0) DESC,p.created_at DESC,p.id DESC LIMIT 8
            """);
    }
}

