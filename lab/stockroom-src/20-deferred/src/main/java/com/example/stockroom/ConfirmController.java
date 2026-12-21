package com.example.stockroom;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConfirmController {
    private final OrderService orders;

    public ConfirmController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/api/orders/{id}/confirm")
    public Order confirm(@PathVariable String id) {
        return orders.confirm(id);
    }
}
