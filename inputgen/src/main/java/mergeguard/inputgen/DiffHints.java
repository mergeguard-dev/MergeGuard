package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/**
 * 두 브랜치의 변경(통합 diff 글)에서 겨냥 입력의 단서를 뽑는다. 코드의 뜻은 읽지 않고 글자만 본다:
 * 입력 항목의 이름(또는 이름을 이루는 낱말)이 바뀐 줄에 나오면 그 항목이 그쪽 변경과 닿는다고 보고,
 * 바뀐 줄에 적힌 숫자를 모은다. 틀릴 수 있는 단서이며 후보의 순서를 정하는 데만 쓴다.
 */
public final class DiffHints {
    private static final Pattern NUMBER = Pattern.compile("(?<![A-Za-z0-9_.])\\d{1,6}(?![A-Za-z0-9_.])");
    private static final Pattern WORD = Pattern.compile("[A-Z]?[a-z]+|[A-Z]+(?![a-z])");
    private static final int MAX_CONSTANTS = 6;

    private DiffHints() {
    }

    public static TargetedInputGenerator.Hints from(String diffA, String diffB, JsonNode input) {
        Set<String> names = new LinkedHashSet<>();
        names(input, names);
        String a = changed(diffA);
        String b = changed(diffB);
        Set<String> sideA = new LinkedHashSet<>();
        Set<String> sideB = new LinkedHashSet<>();
        for (String n : names) {
            for (String w : words(n)) {
                if (a.contains(w)) {
                    sideA.add(n);
                }
                if (b.contains(w)) {
                    sideB.add(n);
                }
            }
        }
        Set<Long> constants = new LinkedHashSet<>();
        Matcher m = NUMBER.matcher(a + "\n" + b);
        while (m.find() && constants.size() < MAX_CONSTANTS) {
            long v = Long.parseLong(m.group());
            if (v > 1) {
                constants.add(v);
            }
        }
        return new TargetedInputGenerator.Hints(sideA, sideB, List.copyOf(constants));
    }

    /** 더하거나 뺀 줄만 소문자로. 파일 머리(+++, ---)와 위치 줄(@@)은 뺀다. */
    static String changed(String diff) {
        StringBuilder sb = new StringBuilder();
        for (String line : (diff == null ? "" : diff).split("\n")) {
            if ((line.startsWith("+") || line.startsWith("-")) && !line.startsWith("+++") && !line.startsWith("---")) {
                sb.append(line.substring(1).toLowerCase(Locale.ROOT)).append('\n');
            }
        }
        return sb.toString();
    }

    /** 이름 전체와, 이름을 이루는 네 글자 이상의 낱말(끝의 복수형 s는 뗀다). newBooking이면 newbooking, booking. */
    static List<String> words(String name) {
        List<String> out = new ArrayList<>();
        out.add(name.toLowerCase(Locale.ROOT));
        Matcher m = WORD.matcher(name);
        while (m.find()) {
            String w = m.group().toLowerCase(Locale.ROOT);
            if (w.length() > 4 && w.endsWith("s")) {
                w = w.substring(0, w.length() - 1);
            }
            if (w.length() >= 4 && !out.contains(w)) {
                out.add(w);
            }
        }
        return out;
    }

    private static void names(JsonNode n, Set<String> out) {
        if (n.isObject()) {
            n.properties().forEach(e -> {
                out.add(e.getKey());
                names(e.getValue(), out);
            });
        } else if (n.isArray()) {
            n.forEach(c -> names(c, out));
        }
    }
}
