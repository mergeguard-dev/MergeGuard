package lab.notice;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** MergeGuard가 네 버전에서 똑같이 부르는 관측 인터페이스. 기능 브랜치는 바꾸지 않는다. */
@RestController
@RequestMapping("/api/lab")
public class LabController {
    public record Features(List<String> features) {
    }

    private final NoticeService notices;
    private final SubscriptionStore subscriptions;
    private final MockSender sender;

    public LabController(NoticeService notices, SubscriptionStore subscriptions, MockSender sender) {
        this.notices = notices;
        this.subscriptions = subscriptions;
        this.sender = sender;
    }

    @GetMapping("/features")
    public Features features() {
        return new Features(notices.channelNames());
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset() {
        subscriptions.clear();
        sender.clear();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/deliveries")
    public List<Delivery> deliveries() {
        return sender.deliveries();
    }
}
