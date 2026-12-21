package com.example.stockroom;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStore implements Store {
    private final JdbcClient jdbc;

    public JdbcStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void saveProduct(Product p) {
        jdbc.sql("MERGE INTO product (id, stock) KEY (id) VALUES (?, ?)").params(p.id(), p.stock()).update();
    }

    @Override
    public Optional<Product> product(String id) {
        return jdbc.sql("SELECT id, stock FROM product WHERE id = ?").param(id)
                .query((rs, n) -> new Product(rs.getString("id"), rs.getInt("stock"))).optional();
    }

    @Override
    public List<Product> products() {
        return jdbc.sql("SELECT id, stock FROM product ORDER BY id")
                .query((rs, n) -> new Product(rs.getString("id"), rs.getInt("stock"))).list();
    }

    @Override
    public void saveOrder(Order o) {
        jdbc.sql("MERGE INTO orders (id, product_id, qty, status) KEY (id) VALUES (?, ?, ?, ?)")
                .params(o.id(), o.productId(), o.qty(), o.status()).update();
    }

    @Override
    public Optional<Order> order(String id) {
        return jdbc.sql("SELECT id, product_id, qty, status FROM orders WHERE id = ?").param(id)
                .query((rs, n) -> new Order(rs.getString("id"), rs.getString("product_id"), rs.getInt("qty"),
                        rs.getString("status"))).optional();
    }

    @Override
    public List<Order> orders() {
        return jdbc.sql("SELECT id, product_id, qty, status FROM orders ORDER BY id")
                .query((rs, n) -> new Order(rs.getString("id"), rs.getString("product_id"), rs.getInt("qty"),
                        rs.getString("status"))).list();
    }
}
