package shop;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PointController {
    public record Use(int amount) {
    }

    private final PointService service;

    public PointController(PointService service) {
        this.service = service;
    }

    @PostMapping("/api/orders/{id}/points")
    public ResponseEntity<Void> use(@PathVariable String id, @RequestBody Use req) {
        return service.apply(id, req.amount()) ? ResponseEntity.ok().build() : ResponseEntity.status(409).build();
    }
}
