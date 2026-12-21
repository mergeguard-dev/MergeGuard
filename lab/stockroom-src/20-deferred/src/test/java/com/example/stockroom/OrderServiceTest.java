package com.example.stockroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class OrderServiceTest {
    private final MemoryStore store = new MemoryStore();
    private final OrderService orders = new OrderService(store);

    @Test
    void placing_an_order_holds_stock_until_confirmed() {
        store.saveProduct(new Product("P1", 10));
        orders.place("O1", "P1", 4);
        assertEquals(10, store.product("P1").orElseThrow().stock());
        orders.confirm("O1");
        assertEquals(6, store.product("P1").orElseThrow().stock());
    }

    @Test
    void held_orders_count_against_what_can_be_sold() {
        store.saveProduct(new Product("P1", 5));
        orders.place("O1", "P1", 4);
        assertThrows(IllegalStateException.class, () -> orders.place("O2", "P1", 2));
    }

    @Test
    void cannot_order_more_than_stock() {
        store.saveProduct(new Product("P1", 3));
        assertThrows(IllegalStateException.class, () -> orders.place("O1", "P1", 4));
        assertEquals(3, store.product("P1").orElseThrow().stock());
    }
}
