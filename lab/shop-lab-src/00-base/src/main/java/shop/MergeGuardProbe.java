package shop;

import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** MergeGuard 관측 인터페이스. mergeguard 프로필에서만 켜지고 기능 코드를 거치지 않고 저장된 상태를 읽는다. */
@RestController
@Profile("mergeguard")
@RequestMapping("/mergeguard")
public class MergeGuardProbe {
    private final List<Discount> discounts;
    private final OrderStore orders;

    public MergeGuardProbe(List<Discount> discounts, OrderStore orders) {
        this.discounts = discounts;
        this.orders = orders;
    }

    @GetMapping("/features")
    public Map<String, List<String>> features() {
        return Map.of("features", discounts.stream().map(Discount::feature).sorted().toList());
    }

    @PostMapping("/reset")
    public void reset() {
        orders.clear();
    }

    @GetMapping("/orders")
    public List<Order> orders() {
        return orders.findAll();
    }
}
