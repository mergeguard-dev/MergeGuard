package com.example.stockroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class OrderServiceTest {
    private final MemoryStore store = new MemoryStore();
    private final OrderService orders = new OrderService(store);

    @Test
    void placing_an_order_takes_stock() {
        store.saveProduct(new Product("P1", 10));
        orders.place("O1", "P1", 4);
        assertEquals(6, store.product("P1").orElseThrow().stock());
    }

    @Test
    void cannot_order_more_than_stock() {
        store.saveProduct(new Product("P1", 3));
        assertThrows(IllegalStateException.class, () -> orders.place("O1", "P1", 4));
        assertEquals(3, store.product("P1").orElseThrow().stock());
    }
}
