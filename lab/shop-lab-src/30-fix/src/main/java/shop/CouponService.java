package shop;

import org.springframework.stereotype.Service;

/** 쿠폰 할인. 주문 금액보다 큰 쿠폰은 거절한다. */
@Service
public class CouponService implements Discount {
    private final OrderStore orders;

    public CouponService(OrderStore orders) {
        this.orders = orders;
    }

    @Override
    public String feature() {
        return "COUPON";
    }

    /** @return 적용했으면 true, 금액이 커서 거절했으면 false */
    public boolean apply(String orderId, int amount) {
        Order order = orders.find(orderId).orElseThrow();
        if (amount > order.payable()) {
            return false;
        }
        orders.save(order.minus(amount));
        return true;
    }
}
