package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * 정규식에 맞는 문자열 하나를 뽑는다. inputSchema의 pattern에 흔히 쓰는 부분만 읽는다:
 * 글자, 이스케이프(\d \w \s와 기호), [ ] 묶음과 범위, ( ) 묶음과 |, 반복(? * + {n} {n,} {n,m}), 앞뒤의 ^ $, 점(.).
 * 앞뒤 보기, 역참조, 부정 묶음([^ ]) 같은 것은 읽지 못하고 IllegalArgumentException을 던진다.
 * 끝이 없는 반복(*, +, {n,})은 최소 횟수에서 {@value #OPEN_EXTRA}번까지만 더 한다.
 */
final class PatternSampler {
    static final int OPEN_EXTRA = 3;
    private static final String DIGITS = "0123456789";
    private static final String WORD = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_";
    private static final String DOT = "abcdefghijklmnopqrstuvwxyz0123456789";

    private final String p;
    private final SplittableRandom rng;
    private int i;

    private PatternSampler(String p, SplittableRandom rng) {
        this.p = p;
        this.rng = rng;
    }

    static String sample(String pattern, SplittableRandom rng) {
        PatternSampler s = new PatternSampler(pattern, rng);
        Node n = s.alternation();
        if (s.i != pattern.length()) {
            throw s.unsupported("닫는 괄호가 남는다");
        }
        StringBuilder sb = new StringBuilder();
        n.emit(rng, sb);
        return sb.toString();
    }

    private interface Node {
        void emit(SplittableRandom rng, StringBuilder out);
    }

    private IllegalArgumentException unsupported(String why) {
        return new IllegalArgumentException("읽을 수 없는 pattern(" + why + ", " + i + "번째 글자): " + p);
    }

    private Node alternation() {
        List<Node> options = new ArrayList<>();
        options.add(sequence());
        while (i < p.length() && p.charAt(i) == '|') {
            i++;
            options.add(sequence());
        }
        return options.size() == 1 ? options.get(0) : (r, out) -> options.get(r.nextInt(options.size())).emit(r, out);
    }

    private Node sequence() {
        List<Node> parts = new ArrayList<>();
        while (i < p.length() && p.charAt(i) != '|' && p.charAt(i) != ')') {
            Node atom = atom();
            if (atom != null) {
                parts.add(repeat(atom));
            }
        }
        return (r, out) -> parts.forEach(x -> x.emit(r, out));
    }

    private Node atom() {
        char c = p.charAt(i++);
        switch (c) {
            case '^', '$' -> {
                return null;
            }
            case '(' -> {
                if (i < p.length() && p.charAt(i) == '?') {
                    if (p.startsWith("?:", i)) {
                        i += 2;
                    } else {
                        throw unsupported("(? 로 시작하는 묶음");
                    }
                }
                Node inner = alternation();
                if (i >= p.length() || p.charAt(i) != ')') {
                    throw unsupported("괄호가 닫히지 않는다");
                }
                i++;
                return inner;
            }
            case '[' -> {
                return chars(charClass());
            }
            case '.' -> {
                return chars(DOT);
            }
            case '\\' -> {
                return chars(escape());
            }
            case '*', '+', '?', '{' -> throw unsupported("반복할 대상이 없다");
            default -> {
                return chars(String.valueOf(c));
            }
        }
    }

    private static Node chars(String set) {
        return (r, out) -> out.append(set.charAt(r.nextInt(set.length())));
    }

    private String escape() {
        if (i >= p.length()) {
            throw unsupported("\\ 로 끝난다");
        }
        char c = p.charAt(i++);
        return switch (c) {
            case 'd' -> DIGITS;
            case 'w' -> WORD;
            case 's' -> " ";
            case 'D', 'W', 'S', 'b', 'B', 'p', 'P', 'k' -> throw unsupported("\\" + c);
            default -> {
                if (Character.isDigit(c)) {
                    throw unsupported("역참조");
                }
                yield String.valueOf(c);
            }
        };
    }

    private String charClass() {
        if (i < p.length() && p.charAt(i) == '^') {
            throw unsupported("부정 묶음 [^");
        }
        StringBuilder set = new StringBuilder();
        boolean first = true;
        while (true) {
            if (i >= p.length()) {
                throw unsupported("[ 가 닫히지 않는다");
            }
            char c = p.charAt(i++);
            if (c == ']' && !first) {
                break;
            }
            first = false;
            String one = c == '\\' ? escape() : String.valueOf(c);
            if (one.length() == 1 && i + 1 < p.length() && p.charAt(i) == '-' && p.charAt(i + 1) != ']') {
                i++;
                char hi = p.charAt(i++);
                if (hi == '\\') {
                    String e = escape();
                    if (e.length() != 1) {
                        throw unsupported("범위의 끝");
                    }
                    hi = e.charAt(0);
                }
                if (hi < one.charAt(0) || hi - one.charAt(0) > 2000) {
                    throw unsupported("범위");
                }
                for (char x = one.charAt(0); x <= hi; x++) {
                    set.append(x);
                }
            } else {
                set.append(one);
            }
        }
        if (set.isEmpty()) {
            throw unsupported("빈 묶음");
        }
        return set.toString();
    }

    private Node repeat(Node atom) {
        if (i >= p.length()) {
            return atom;
        }
        int min;
        int max;
        switch (p.charAt(i)) {
            case '?' -> {
                min = 0;
                max = 1;
                i++;
            }
            case '*' -> {
                min = 0;
                max = OPEN_EXTRA;
                i++;
            }
            case '+' -> {
                min = 1;
                max = 1 + OPEN_EXTRA;
                i++;
            }
            case '{' -> {
                int close = p.indexOf('}', i);
                if (close < 0) {
                    throw unsupported("{ 가 닫히지 않는다");
                }
                String[] parts = p.substring(i + 1, close).split(",", -1);
                try {
                    min = Integer.parseInt(parts[0].trim());
                    max = parts.length == 1 ? min : parts[1].isBlank() ? min + OPEN_EXTRA : Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException e) {
                    throw unsupported("반복 횟수");
                }
                if (parts.length > 2 || min < 0 || max < min || max > 1000) {
                    throw unsupported("반복 횟수");
                }
                i = close + 1;
            }
            default -> {
                return atom;
            }
        }
        if (i < p.length() && (p.charAt(i) == '?' || p.charAt(i) == '+')) {
            i++;   // 게으른·독점 표시는 만들 문자열에 영향이 없다
        }
        int lo = min;
        int hi = max;
        return (r, out) -> {
            int n = lo + r.nextInt(hi - lo + 1);
            for (int k = 0; k < n; k++) {
                atom.emit(r, out);
            }
        };
    }
}
