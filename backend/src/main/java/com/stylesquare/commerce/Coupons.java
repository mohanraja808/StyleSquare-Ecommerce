package com.stylesquare.commerce;

import com.stylesquare.common.Rows;
import java.math.*;
import java.util.*;
import org.springframework.stereotype.Service;
import static com.stylesquare.common.ApiErrors.invalid;

@Service
public class Coupons {
    private final Rows rows;
    public Coupons(Rows rows) { this.rows = rows; }

    public BigDecimal discount(String code, BigDecimal subtotal, boolean lock, boolean strict) {
        if (code == null || code.isBlank()) return BigDecimal.ZERO;
        var matches = rows.list("""
            SELECT code,kind,amount,minimum,maximum FROM coupons
            WHERE code=? AND active=TRUE AND expires_at>CURRENT_TIMESTAMP AND used<usage_limit
            """ + (lock ? " FOR UPDATE" : ""), code);
        if (matches.isEmpty() || subtotal.compareTo((BigDecimal) matches.getFirst().get("minimum")) < 0) {
            if (strict) throw invalid("Coupon is unavailable or the bag does not meet its minimum.");
            return BigDecimal.ZERO;
        }
        var coupon = matches.getFirst();
        return calculate((String) coupon.get("kind"), (BigDecimal) coupon.get("amount"),
            (BigDecimal) coupon.get("maximum"), subtotal);
    }

    static BigDecimal calculate(String kind, BigDecimal amount, BigDecimal maximum, BigDecimal subtotal) {
        var discount = kind.equals("PERCENT") ? subtotal.multiply(amount).movePointLeft(2) : amount;
        if (maximum != null) discount = discount.min(maximum);
        return discount.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }
}

