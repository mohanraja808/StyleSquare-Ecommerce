package com.stylesquare.commerce;

import com.stylesquare.common.Rows;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentExpiry {
    private final Rows rows;
    private final OrderService orders;

    public PaymentExpiry(Rows rows, OrderService orders) {
        this.rows = rows;
        this.orders = orders;
    }

    @Scheduled(fixedDelay=60_000, initialDelay=60_000)
    void releaseReservations() {
        var stale = rows.jdbc().queryForList("""
            SELECT id FROM orders WHERE status='AWAITING_PAYMENT'
            AND created_at < DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 30 MINUTE)
            ORDER BY created_at LIMIT 50
            """, Long.class);
        for (long id : stale) {
            try {
                orders.expirePayment(id);
            } catch (RuntimeException failure) {
                LoggerFactory.getLogger(PaymentExpiry.class).warn("Could not release expired order {}", id, failure);
            }
        }
    }
}

