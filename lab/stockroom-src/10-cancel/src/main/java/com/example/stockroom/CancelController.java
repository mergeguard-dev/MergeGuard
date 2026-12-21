package com.example.stockroom;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CancelController {
    private final CancelService cancels;

    public CancelController(CancelService cancels) {
        this.cancels = cancels;
    }

    @PostMapping("/api/orders/{id}/cancel")
    public Order cancel(@PathVariable String id) {
        return cancels.cancel(id);
    }
}
