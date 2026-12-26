package mergeguard.runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 도메인별로 다른 부분(입력 검증, 관측 프로그램, 관측값 변환, 판정 모듈 호출)을 모은다.
 * 실행 한 번에 하나를 만들어 쓴다. 판정 규칙은 backend 모듈에 있고 여기서는 부르기만 한다.
 */
abstract class Domain {
    /** 관측 한 건을 받아들인 결과. summary는 run.json의 버전별 실행 기록에 붙는다. */
    record Observed(String sha256, Map<String, Object> summary) {
    }

    /** checks: 버전 이름 → 화면·보고서에 쓸 검사 요약. */
    record Judged(Verdict verdict, Map<String, Object> checks) {
    }

    protected final String inputJson;

    protected Domain(String inputJson) {
        this.inputJson = inputJson;
    }

    /** 입력의 "domain" 값으로 고른다. booking이 아니면 공지로 보고 공지 검증기가 입력을 검사한다. */
    static Domain forInput(String json) {
        return forInput(json, null, null);
    }

    static Domain forInput(byte[] bytes, String adapterJson, String rulesJson) {
        return forInput(new String(bytes, StandardCharsets.UTF_8), adapterJson, rulesJson);
    }

    private static Domain forInput(String json, String adapterJson, String rulesJson) {
        String domain = null;
        try {
            JsonNode root = JsonMapper.builder().build().readTree(json);
            if (root != null && root.path("domain").isString()) {
                domain = root.path("domain").asString();
            }
        } catch (JacksonException ignored) {
            // 문법 오류는 공지 검증기가 INVALID_INPUT으로 보고한다.
        }
        if ("custom".equals(domain)) {
            return new CustomDomain(json, adapterJson, rulesJson);
        }
        return "booking".equals(domain) ? new BookingDomain(json) : new NoticeDomain(json);
    }

    static Domain forInput(byte[] bytes) {
        return forInput(new String(bytes, StandardCharsets.UTF_8));
    }

    abstract String name();

    abstract String ruleVersion();

    /** @return 입력이 유효하면 true. 무효면 judge()가 INVALID_INPUT을 돌려준다. */
    abstract boolean parse();

    abstract String caseId();

    /** 실행 규격: 이 버전에서 켜져 있어야 하는 기능 (정렬된 이름). */
    abstract List<String> expectedFeatures(Version v);

    /** @return 켜진 기능이 실행 규격과 맞으면 null, 아니면 이유 */
    String featureProblem(Version v, List<String> actual) {
        List<String> expected = expectedFeatures(v);
        return actual != null && expected.equals(actual.stream().sorted().toList()) ? null
                : "이 버전에서 켜진 기능 " + actual + ", 실행 규격의 기대 " + expected;
    }

    /** @return 빌드 산출물. 없거나 하나로 정할 수 없으면 null */
    Path artifact(Path src) throws IOException {
        Path jar = src.resolve(FourVersionRunner.BUILD_ARTIFACT);
        return Files.isRegularFile(jar) ? jar : null;
    }

    abstract ProbeCall probeCall(int readySeconds);

    /** 버전마다 관측 입력이 달라지는 도메인(소스 파일로 기능을 정하는 연결)만 바꾼다. */
    ProbeCall probeCall(int readySeconds, Version v) {
        return probeCall(readySeconds);
    }

    /** 빌드 전에 이 버전의 소스 폴더를 알려 준다. 읽기만 한다. */
    void source(Version v, Path src) {
    }

    /** @return 이 소스를 빌드할 명령. 빌드 도구를 찾지 못하면 null */
    /** 복제한 저장소 안에서 빌드할 프로젝트 폴더. 기본은 저장소 맨 위다(직접 등록한 프로젝트는 연결 파일의 projectDir). */
    Path projectRoot(Path src) {
        return src;
    }

    List<String> buildCommand(Path src) {
        return FourVersionRunner.BUILD_COMMAND;
    }

    /** 한 번에 함께 빌드할 버전 수. 공지·예약은 고정 실행 규격대로 1(순서대로)이다. */
    int buildParallelism() {
        return 1;
    }

    java.time.Duration buildLimit() {
        return FourVersionRunner.BUILD_LIMIT;
    }

    /** 관측 프로그램이 OK를 돌려주고 기능 목록이 규격과 맞을 때 부른다. 같은 버전을 다시 넣으면 덮어쓴다. */
    abstract Observed accept(Version v, ProbeResult result);

    /** 관측 프로그램이 돌기는 했지만 끝까지 가지 못했을 때, fail 앞에 부른다. @return 끝까지 가지 못한 까닭 */
    ObservationStatus incomplete(Version v, ProbeResult result) {
        return ObservationStatus.ENVIRONMENT_ERROR;
    }

    abstract void fail(Version v, ObservationStatus status);

    /**
     * 모든 버전을 실행한 뒤 한 번 부른다. 버전끼리 견줘 봐야 알 수 있는 관측 실패를 돌려준다(버전 → 이유).
     * 실행기가 그 버전을 환경 오류로 기록하고 fail을 부른다.
     */
    Map<Version, String> settle() {
        return Map.of();
    }

    /**
     * 점검하는 두 브랜치의 이름과 커밋. 관측하기 전에 부른다.
     *
     * @param sameCode 두 커밋의 코드가 같은지(GitWorkspace.sameCode)
     */
    void branches(String a, String commitA, String b, String commitB, BiPredicate<String, String> sameCode) {
    }

    /** 판정을 바꾸지 않고 run.json에 더 적을 것. 없으면 비어 있다. */
    Map<String, Object> notes() {
        return Map.of();
    }

    abstract Judged judge();

    static String sha256Lines(List<String> lines) {
        List<String> sorted = new ArrayList<>(lines);
        sorted.sort(null);
        StringBuilder sb = new StringBuilder();
        sorted.forEach(l -> sb.append(l).append('\n'));
        return FourVersionRunner.sha256(sb.toString().getBytes(StandardCharsets.UTF_8));
    }
}
