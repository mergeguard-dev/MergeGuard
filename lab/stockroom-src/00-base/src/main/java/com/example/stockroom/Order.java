package com.example.stockroom;

public record Order(String id, String productId, int qty, String status) {
    public static final String PLACED = "PLACED";

    public Order withStatus(String next) {
        return new Order(id, productId, qty, next);
    }
}
