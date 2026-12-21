package com.example.stockroom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

class MemoryStore implements Store {
    private final Map<String, Product> products = new TreeMap<>();
    private final Map<String, Order> orders = new TreeMap<>();

    @Override
    public void saveProduct(Product product) {
        products.put(product.id(), product);
    }

    @Override
    public Optional<Product> product(String id) {
        return Optional.ofNullable(products.get(id));
    }

    @Override
    public List<Product> products() {
        return new ArrayList<>(products.values());
    }

    @Override
    public void saveOrder(Order order) {
        orders.put(order.id(), order);
    }

    @Override
    public Optional<Order> order(String id) {
        return Optional.ofNullable(orders.get(id));
    }

    @Override
    public List<Order> orders() {
        return new ArrayList<>(orders.values());
    }
}
