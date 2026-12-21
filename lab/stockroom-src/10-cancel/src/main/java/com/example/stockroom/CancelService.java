package com.example.stockroom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CancelService {
    public static final String CANCELLED = "CANCELLED";

    private final Store store;

    public CancelService(Store store) {
        this.store = store;
    }

    /** 주문을 취소하고, 주문할 때 뺀 재고를 돌려놓는다. */
    @Transactional
    public Order cancel(String orderId) {
        Order order = store.order(orderId)
                .orElseThrow(() -> new IllegalArgumentException("unknown order " + orderId));
        if (CANCELLED.equals(order.status())) {
            throw new IllegalStateException("already cancelled " + orderId);
        }
        Product product = store.product(order.productId()).orElseThrow();
        store.saveProduct(new Product(product.id(), product.stock() + order.qty()));
        Order cancelled = order.withStatus(CANCELLED);
        store.saveOrder(cancelled);
        return cancelled;
    }
}
