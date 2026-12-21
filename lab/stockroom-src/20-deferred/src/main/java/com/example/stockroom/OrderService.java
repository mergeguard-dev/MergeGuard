package com.example.stockroom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    public static final String CONFIRMED = "CONFIRMED";

    private final Store store;

    public OrderService(Store store) {
        this.store = store;
    }

    /**
     * 주문을 받아 둔다. 재고는 결제가 확정될 때 뺀다.
     * 아직 확정되지 않은 주문 수량은 팔 수 있는 수량에서 제외한다.
     */
    @Transactional
    public Order place(String id, String productId, int qty) {
        if (qty <= 0) {
            throw new IllegalArgumentException("qty must be positive");
        }
        Product product = store.product(productId)
                .orElseThrow(() -> new IllegalArgumentException("unknown product " + productId));
        int held = store.orders().stream()
                .filter(o -> o.productId().equals(productId) && Order.PLACED.equals(o.status()))
                .mapToInt(Order::qty).sum();
        if (product.stock() - held < qty) {
            throw new IllegalStateException("insufficient stock for " + productId);
        }
        Order order = new Order(id, productId, qty, Order.PLACED);
        store.saveOrder(order);
        return order;
    }

    /** 결제 확정. 이때 재고를 뺀다. */
    @Transactional
    public Order confirm(String orderId) {
        Order order = store.order(orderId)
                .orElseThrow(() -> new IllegalArgumentException("unknown order " + orderId));
        if (!Order.PLACED.equals(order.status())) {
            throw new IllegalStateException("cannot confirm " + orderId + " in status " + order.status());
        }
        Product product = store.product(order.productId()).orElseThrow();
        store.saveProduct(new Product(product.id(), product.stock() - order.qty()));
        Order confirmed = order.withStatus(CONFIRMED);
        store.saveOrder(confirmed);
        return confirmed;
    }
}
