package com.example.stockroom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final Store store;

    public OrderService(Store store) {
        this.store = store;
    }

    /** 주문을 받으면 그 자리에서 재고를 뺀다. */
    @Transactional
    public Order place(String id, String productId, int qty) {
        if (qty <= 0) {
            throw new IllegalArgumentException("qty must be positive");
        }
        Product product = store.product(productId)
                .orElseThrow(() -> new IllegalArgumentException("unknown product " + productId));
        if (product.stock() < qty) {
            throw new IllegalStateException("insufficient stock for " + productId);
        }
        store.saveProduct(new Product(product.id(), product.stock() - qty));
        Order order = new Order(id, productId, qty, Order.PLACED);
        store.saveOrder(order);
        return order;
    }
}
