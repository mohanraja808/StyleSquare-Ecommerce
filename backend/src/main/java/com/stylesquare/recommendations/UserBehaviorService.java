package com.stylesquare.recommendations;

import com.stylesquare.common.Rows;
import org.springframework.stereotype.Service;

@Service
public class UserBehaviorService {
    private final Rows rows;

    public UserBehaviorService(Rows rows) {
        this.rows = rows;
    }

    public void recordView(long user, long product) {
        rows.update("""
            INSERT INTO product_views(user_id,product_id) VALUES(?,?)
            ON DUPLICATE KEY UPDATE hits=hits+1,viewed_at=CURRENT_TIMESTAMP
            """, user, product);
    }

    public void interact(long user, long product, String kind) {
        rows.update("INSERT INTO user_interactions(user_id,product_id,kind) VALUES(?,?,?)", user, product, kind);
    }
}

