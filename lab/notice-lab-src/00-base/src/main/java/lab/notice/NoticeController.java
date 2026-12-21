package lab.notice;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class NoticeController {
    public record SubscriptionRequest(String studentId, String type, String value) {
    }

    private final NoticeService notices;
    private final SubscriptionStore subscriptions;

    public NoticeController(NoticeService notices, SubscriptionStore subscriptions) {
        this.notices = notices;
        this.subscriptions = subscriptions;
    }

    @PostMapping("/subscriptions")
    public ResponseEntity<Void> subscribe(@RequestBody SubscriptionRequest req) {
        switch (req.type()) {
            case "DEPARTMENT" -> subscriptions.subscribeDepartment(req.studentId(), req.value());
            case "KEYWORD" -> subscriptions.subscribeKeyword(req.studentId(), req.value());
            default -> {
                return ResponseEntity.badRequest().build();
            }
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/notices")
    public ResponseEntity<Void> publish(@RequestBody Notice notice) {
        notices.publish(notice);
        return ResponseEntity.accepted().build();
    }
}
