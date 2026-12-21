package lab.booking;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ExtensionController {
    public record ExtensionRequest(int minutes) {
    }

    private final ExtensionService service;

    public ExtensionController(ExtensionService service) {
        this.service = service;
    }

    @PostMapping("/api/bookings/{id}/extension")
    public ResponseEntity<Void> extend(@PathVariable String id, @RequestBody ExtensionRequest body) {
        return switch (service.extend(id, body.minutes())) {
            case EXTENDED -> ResponseEntity.ok().build();
            case CONFLICT -> ResponseEntity.status(409).build();
            case NOT_FOUND -> ResponseEntity.notFound().build();
        };
    }
}
