package lab.booking;

import java.util.Comparator;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MergeGuard가 네 버전에서 똑같이 부르는 관측 인터페이스. 기능 브랜치는 바꾸지 않는다.
 * 최종 상태는 기능 코드를 거치지 않고 DB에서 바로 읽는다(API 응답과 DB 상태를 따로 비교하기 위해).
 */
@RestController
@RequestMapping("/api/lab")
public class LabController {
    public record Features(List<String> features) {
    }

    public record Reset(List<Booking> bookings) {
    }

    private final List<BookingFeature> features;
    private final BookingRepository repository;
    private final ApplicationEventPublisher events;

    public LabController(List<BookingFeature> features, BookingRepository repository, ApplicationEventPublisher events) {
        this.features = features.stream().sorted(Comparator.comparing(BookingFeature::name)).toList();
        this.repository = repository;
        this.events = events;
    }

    @GetMapping("/features")
    public Features features() {
        return new Features(features.stream().map(BookingFeature::name).toList());
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@RequestBody Reset body) {
        repository.deleteAll();
        body.bookings().forEach(repository::insert);
        events.publishEvent(new LabResetEvent());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/bookings")
    public List<Booking> bookings() {
        return repository.findAll();
    }
}
