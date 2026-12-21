package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CouponServiceTest {
    private final OrderStore orders = new OrderStore();
    private final CouponService service = new CouponService(orders);

    @Test
    void 주문_금액까지만_할인한다() {
        orders.save(new Order("O1", 100, 100));
        assertFalse(service.apply("O1", 101));
        assertTrue(service.apply("O1", 100));
        assertEquals(0, orders.find("O1").orElseThrow().payable());
    }
}
