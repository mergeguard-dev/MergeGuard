package lab.notice;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.springframework.stereotype.Component;

/** 학생별 구독 정보(메모리). 학과 구독과 키워드 구독을 따로 보관한다. */
@Component
public class SubscriptionStore {
    private final Map<String, Set<String>> byDepartment = new TreeMap<>();
    private final Map<String, Set<String>> byKeyword = new TreeMap<>();

    public synchronized void subscribeDepartment(String studentId, String department) {
        byDepartment.computeIfAbsent(department, k -> new TreeSet<>()).add(studentId);
    }

    public synchronized void subscribeKeyword(String studentId, String keyword) {
        byKeyword.computeIfAbsent(keyword, k -> new TreeSet<>()).add(studentId);
    }

    /** 학과를 구독한 학생들(ID 순). */
    public synchronized Set<String> departmentSubscribers(String department) {
        return new TreeSet<>(byDepartment.getOrDefault(department, Set.of()));
    }

    /** 제목에 키워드가 들어 있는 구독의 학생들. */
    public synchronized Set<String> keywordSubscribers(String title) {
        Set<String> out = new TreeSet<>();
        byKeyword.forEach((keyword, students) -> {
            if (title.contains(keyword)) {
                out.addAll(students);
            }
        });
        return out;
    }

    public synchronized void clear() {
        byDepartment.clear();
        byKeyword.clear();
    }
}
