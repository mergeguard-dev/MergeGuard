package com.example.stockroom;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    public record PlaceRequest(String id, String productId, int qty) {
    }

    private final OrderService orders;
    private final Store store;

    public OrderController(OrderService orders, Store store) {
        this.orders = orders;
        this.store = store;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Order place(@RequestBody PlaceRequest request) {
        return orders.place(request.id(), request.productId(), request.qty());
    }

    @GetMapping
    public List<Order> list() {
        return store.orders();
    }
}
