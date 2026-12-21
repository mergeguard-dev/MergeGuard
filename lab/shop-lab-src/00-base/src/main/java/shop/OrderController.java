package shop;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {
    public record NewOrder(String id, int price) {
    }

    private final OrderStore orders;

    public OrderController(OrderStore orders) {
        this.orders = orders;
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public Order create(@RequestBody NewOrder req) {
        Order o = new Order(req.id(), req.price(), req.price());
        orders.save(o);
        return o;
    }
}
