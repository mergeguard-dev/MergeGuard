package mergeguard.notice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/** 한 버전의 발송 기록이 "대상자 1회, 그 밖 0회"를 지키는지 검사한다. 발송 기록의 공지 ID 검사는 NoticeJudge가 먼저 한다. */
public final class NoticeChecker {
    private NoticeChecker() {
    }

    public static NoticeCheckResult check(NoticeCase input, Version version, List<Delivery> deliveries) {
        Set<String> expected = input.expectedRecipients(version);

        Map<String, Integer> counts = new TreeMap<>();
        for (Delivery d : deliveries) {
            counts.merge(d.studentId(), 1, Integer::sum);
        }

        Map<String, Integer> duplicates = new TreeMap<>();
        Map<String, Integer> nonTarget = new TreeMap<>();
        int excess = 0;
        List<Violation> violations = new ArrayList<>();

        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            String student = e.getKey();
            int n = e.getValue();
            if (!expected.contains(student)) {
                nonTarget.put(student, n);
                violations.add(new Violation(NoticeRules.NON_TARGET, student, "0회", n + "회"));
            } else if (n > 1) {
                duplicates.put(student, n);
                excess += n - 1;
                violations.add(new Violation(NoticeRules.DUPLICATE, student, "1회", n + "회"));
            }
        }

        Set<String> missing = new LinkedHashSet<>();
        for (String student : expected) {
            if (!counts.containsKey(student)) {
                missing.add(student);
                violations.add(new Violation(NoticeRules.MISSING, student, "1회", "0회"));
            }
        }

        return new NoticeCheckResult(
                version,
                deliveries.size(),
                Collections.unmodifiableMap(counts),
                Collections.unmodifiableMap(duplicates),
                excess,
                Collections.unmodifiableSet(missing),
                Collections.unmodifiableMap(nonTarget),
                List.copyOf(violations));
    }
}
