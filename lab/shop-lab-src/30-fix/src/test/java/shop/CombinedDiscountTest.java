package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CombinedDiscountTest {
    @Test
    void 쿠폰을_쓴_뒤에는_남은_금액까지만_포인트를_쓴다() {
        OrderStore orders = new OrderStore();
        orders.save(new Order("O1", 100, 100));
        assertTrue(new CouponService(orders).apply("O1", 70));
        assertFalse(new PointService(orders).apply("O1", 40));
        assertEquals(30, orders.find("O1").orElseThrow().payable());
    }
}
