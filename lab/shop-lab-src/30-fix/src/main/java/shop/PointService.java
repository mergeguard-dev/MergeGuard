package shop;

import org.springframework.stereotype.Service;

/** 포인트 할인. 주문 금액보다 큰 포인트는 거절한다. */
@Service
public class PointService implements Discount {
    private final OrderStore orders;

    public PointService(OrderStore orders) {
        this.orders = orders;
    }

    @Override
    public String feature() {
        return "POINT";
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
