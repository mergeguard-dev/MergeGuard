package lab.booking;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReservationController {
    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping("/api/bookings")
    public ResponseEntity<Booking> book(@RequestBody Booking request) {
        if (request.start() >= request.end()) {
            return ResponseEntity.badRequest().build();
        }
        return service.book(request) ? ResponseEntity.status(201).body(request) : ResponseEntity.status(409).build();
    }
}
