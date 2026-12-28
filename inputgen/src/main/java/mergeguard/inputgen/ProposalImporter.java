package mergeguard.inputgen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * Claude Code가 낸 입력 제안(JSON 배열 하나)을 가져온다.
 * 원소마다 따로 검사하고, 형식 오류·중복·예산 초과를 세기만 한다. 고치거나 다시 만들지 않는다.
 */
public final class ProposalImporter {
    private ProposalImporter() {
    }

    public static ImportReport read(byte[] raw, InputKind domain, int k) {
        if (k < 1) {
            throw new IllegalArgumentException("K는 1 이상");
        }
        JsonNode root;
        try {
            root = Json.MAPPER.readTree(raw);
        } catch (JacksonException e) {
            return broken(domain, k, "JSON 문법 오류: " + e.getOriginalMessage());
        }
        if (root == null || !root.isArray()) {
            return broken(domain, k, "최상위 값은 JSON 배열 하나여야 한다");
        }
        List<AcceptedInput> valid = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        Map<String, Integer> firstByKey = new HashMap<>();
        int attempted = 0;
        int over = 0;
        int index = 0;
        for (JsonNode el : root) {
            index++;
            if (index > k) {
                over++;
                continue;
            }
            attempted++;
            if (!el.isObject()) {
                rejected.add(new Rejected(index, RejectReason.INVALID, List.of("원소가 객체가 아님: " + el), null));
                continue;
            }
            String json = Json.MAPPER.writeValueAsString(el);
            Domain.Check c = domain.check(el, json);
            if (!c.ok()) {
                rejected.add(new Rejected(index, RejectReason.INVALID, c.errors(), null));
                continue;
            }
            Integer first = firstByKey.putIfAbsent(c.key(), index);
            if (first != null) {
                rejected.add(new Rejected(index, RejectReason.DUPLICATE,
                        List.of("caseId를 뺀 내용이 " + first + "번째 원소와 같음"), first));
                continue;
            }
            valid.add(new AcceptedInput(index, c.caseId(), json, c.key()));
        }
        return new ImportReport(domain, k, attempted, over, Math.max(0, k - index), null, List.copyOf(valid),
                List.copyOf(rejected));
    }

    private static ImportReport broken(InputKind domain, int k, String why) {
        return new ImportReport(domain, k, k, 0, 0, why, List.of(), List.of());
    }

    /**
     * dir에 proposal.original.json(받은 바이트 그대로), inputs/NN-caseId.json(유효 입력 하나씩), import.json(집계)을 쓴다.
     *
     * @return 실행할 입력 파일, 제안 순서대로
     */
    public static List<Path> write(Path dir, byte[] raw, ImportReport r) throws IOException {
        Files.createDirectories(dir.resolve("inputs"));
        Files.write(dir.resolve("proposal.original.json"), raw);
        List<Path> files = new ArrayList<>();
        for (AcceptedInput in : r.valid()) {
            Path f = dir.resolve("inputs").resolve(String.format(java.util.Locale.ROOT, "%02d-%s.json", in.index(), in.caseId()));
            Files.writeString(f, Json.PRETTY.writeValueAsString(Json.MAPPER.readTree(in.json())) + "\n",
                    StandardCharsets.UTF_8);
            files.add(f);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("domain", r.domain().id());
        m.put("budget", r.budget());
        m.put("originalSha256", Json.sha256(raw));
        m.put("attempted", r.attempted());
        m.put("valid", r.valid().size());
        m.put("invalid", r.invalidCount());
        m.put("duplicate", r.duplicateCount());
        m.put("overBudget", r.overBudget());
        m.put("shortfall", r.shortfall());
        m.put("topLevelError", r.topLevelError());
        List<Map<String, Object>> items = new ArrayList<>();
        for (AcceptedInput in : r.valid()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("index", in.index());
            e.put("status", "VALID");
            e.put("caseId", in.caseId());
            e.put("file", dir.relativize(files.get(r.valid().indexOf(in))).toString());
            e.put("sha256", Json.sha256(in.json()));
            items.add(e);
        }
        for (Rejected x : r.rejected()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("index", x.index());
            e.put("status", x.reason().name());
            e.put("errors", x.errors());
            if (x.duplicateOf() != null) {
                e.put("duplicateOf", x.duplicateOf());
            }
            items.add(e);
        }
        items.sort((a, b) -> Integer.compare((Integer) a.get("index"), (Integer) b.get("index")));
        m.put("elements", items);
        Files.writeString(dir.resolve("import.json"), Json.PRETTY.writeValueAsString(m) + "\n", StandardCharsets.UTF_8);
        return files;
    }
}
