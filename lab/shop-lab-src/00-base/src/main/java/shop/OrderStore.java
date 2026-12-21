package shop;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.stereotype.Repository;

@Repository
public class OrderStore {
    private final Map<String, Order> orders = new TreeMap<>();

    public synchronized void save(Order o) {
        orders.put(o.id(), o);
    }

    public synchronized Optional<Order> find(String id) {
        return Optional.ofNullable(orders.get(id));
    }

    public synchronized List<Order> findAll() {
        return List.copyOf(orders.values());
    }

    public synchronized void clear() {
        orders.clear();
    }
}
