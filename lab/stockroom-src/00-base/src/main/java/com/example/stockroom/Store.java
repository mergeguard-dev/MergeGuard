package com.example.stockroom;

import java.util.List;
import java.util.Optional;

public interface Store {
    void saveProduct(Product product);

    Optional<Product> product(String id);

    List<Product> products();

    void saveOrder(Order order);

    Optional<Order> order(String id);

    List<Order> orders();
}
