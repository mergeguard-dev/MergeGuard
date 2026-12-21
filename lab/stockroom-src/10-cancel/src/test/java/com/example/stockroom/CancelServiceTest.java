package com.example.stockroom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CancelServiceTest {
    private final MemoryStore store = new MemoryStore();
    private final OrderService orders = new OrderService(store);
    private final CancelService cancels = new CancelService(store);

    @Test
    void cancelling_returns_stock() {
        store.saveProduct(new Product("P1", 10));
        orders.place("O1", "P1", 4);
        cancels.cancel("O1");
        assertEquals(10, store.product("P1").orElseThrow().stock());
        assertEquals("CANCELLED", store.order("O1").orElseThrow().status());
    }

    @Test
    void cannot_cancel_twice() {
        store.saveProduct(new Product("P1", 10));
        orders.place("O1", "P1", 4);
        cancels.cancel("O1");
        assertThrows(IllegalStateException.class, () -> cancels.cancel("O1"));
        assertEquals(10, store.product("P1").orElseThrow().stock());
    }
}
