package com.stylesquare.commerce;

import com.stylesquare.common.Rows;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommerceTest {
    @Test
    void percentageDiscountRoundsToPaiseAndHonorsCap() {
        assertEquals(new BigDecimal("10.01"), Coupons.calculate("PERCENT", new BigDecimal("10"), null, new BigDecimal("100.05")));
        assertEquals(new BigDecimal("80.00"), Coupons.calculate("PERCENT", new BigDecimal("50"), new BigDecimal("80"), new BigDecimal("1000")));
        assertEquals(new BigDecimal("50.00"), Coupons.calculate("FIXED", new BigDecimal("70"), null, new BigDecimal("50")));
    }

    @Test
    void refusesQuantitiesBeyondStock() {
        var rows = mock(Rows.class);
        var bag = new BagService(rows, mock(Coupons.class), mock(com.stylesquare.recommendations.UserBehaviorService.class));
        when(rows.one(anyString(), eq(5L))).thenReturn(Map.of("product_id", 7L, "stock", 2));
        var error = assertThrows(ResponseStatusException.class, () -> bag.quantity(10,5,3,false));
        assertEquals(409,error.getStatusCode().value());
        verify(rows).lockUser(10);
        verify(rows,never()).update(anyString(),any(),any(),any(),any());
    }

    @Test
    void verifiesKnownHmacAndRejectsModifiedBody() {
        var message = "The quick brown fox jumps over the lazy dog".getBytes(StandardCharsets.UTF_8);
        String known = "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8";
        assertTrue(PaymentGateway.matches("key",message,known));
        message[0] = 'X';
        assertFalse(PaymentGateway.matches("key",message,known));
        assertFalse(PaymentGateway.matches("key",message,"invalid"));
        assertEquals(123456, PaymentGateway.paise(new BigDecimal("1234.56")));
    }
}

