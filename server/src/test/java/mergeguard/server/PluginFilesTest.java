package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Claude Code 플러그인의 파일이 서버와 어긋나지 않게 지킨다.
 * 슬래시 명령(/mergeguard:check, rules, setup)을 실제 Claude Code로 돌려 보는 일은 여기서 하지 않고
 * tools/e2e/plugin-commands/run.sh가 한다(CI의 plugin-commands, 대본대로 답하는 가짜 모델 서버를 쓴다).
 * 대신 명령이 쓰는 도구와 터미널 명령이 서버에 실제로 있는지, 목록과 폴더가 맞는지를 본다.
 */
class PluginFilesTest {
    static final Path PLUGIN = Path.of("../plugin");
    static final Path SKILLS = PLUGIN.resolve("mergeguard/skills");
    static final JsonMapper JSON = JsonMapper.builder().build();
    /** Claude Code가 플러그인 mergeguard의 MCP 서버 mergeguard에 붙이는 도구 이름 머리 */
    static final String TOOL_PREFIX = "mcp__plugin_mergeguard_mergeguard__";
    /** 설치 묶음의 mergeguard 명령이 직접 처리하는 것(packaging/mergeguard). 나머지는 Cli.COMMANDS */
    static final Set<String> LAUNCHER_COMMANDS = Set.of("start", "stop", "status", "version", "help");

    @Test
    void 목록의_플러그인_폴더와_이름이_맞는다() throws IOException {
        JsonNode market = JSON.readTree(PLUGIN.resolve(".claude-plugin/marketplace.json").toFile());
        assertEquals("mergeguard-local", market.path("name").asString(), "화면과 문서의 설치 명령이 이 이름을 쓴다");
        assertEquals(1, market.path("plugins").size());
        JsonNode entry = market.path("plugins").get(0);
        Path dir = PLUGIN.resolve(entry.path("source").asString()).normalize();
        JsonNode plugin = JSON.readTree(dir.resolve(".claude-plugin/plugin.json").toFile());
        assertEquals(entry.path("name").asString(), plugin.path("name").asString());
        assertEquals("mergeguard", plugin.path("name").asString(), "슬래시 명령이 /mergeguard:… 로 불린다");
        assertTrue(Files.isRegularFile(dir.resolve(plugin.path("icon").asString())), "아이콘 파일이 없음");
        JsonNode mcp = JSON.readTree(dir.resolve(".mcp.json").toFile()).path("mcpServers").path("mergeguard");
        assertEquals("http", mcp.path("type").asString());
        assertTrue(mcp.path("url").asString().endsWith("/mcp"), "서버의 MCP 주소는 /mcp");
    }

    @Test
    void 슬래시_명령은_셋이고_이름이_폴더와_같다() throws IOException {
        assertEquals(List.of("check", "rules", "setup"), skillNames());
        for (String name : skillNames()) {
            String text = skill(name);
            assertTrue(text.startsWith("---\n"), name + ": 머리말이 없음");
            String head = text.substring(4, text.indexOf("\n---", 4));
            assertTrue(head.contains("name: " + name + "\n"), name + ": 머리말의 name이 폴더 이름과 다름");
            Matcher d = Pattern.compile("(?m)^description: (.+)$").matcher(head);
            assertTrue(d.find() && d.group(1).length() >= 20, name + ": 언제 쓰는지 설명이 없음");
            assertTrue(text.contains("$ARGUMENTS"), name + ": 받은 값을 쓰지 않음");
        }
    }

    @Test
    void 명령이_허용한_도구와_본문에_적은_도구는_서버에_있다() throws IOException {
        Set<String> tools = new TreeSet<>();
        for (JsonNode t : JSON.readTree(Path.of("src/main/resources/mcp-tools.json").toFile())) {
            tools.add(t.path("name").asString());
        }
        assertFalse(tools.isEmpty());
        Set<String> mentioned = new TreeSet<>();
        for (String name : skillNames()) {
            String text = skill(name);
            Matcher allowed = Pattern.compile(Pattern.quote(TOOL_PREFIX) + "([a-z_]+|\\*)").matcher(text);
            while (allowed.find()) {
                if (!allowed.group(1).equals("*")) {
                    assertTrue(tools.contains(allowed.group(1)), name + ": 서버에 없는 도구를 허용함: " + allowed.group(1));
                }
            }
            // 본문에서 도구처럼 쓴 이름(밑줄이 든 소문자 낱말 뒤에 조사나 괄호가 온다)
            Matcher word = Pattern.compile("(?<![\\w.$/-])([a-z]+(?:_[a-z]+)+)(?![\\w-])").matcher(text.replace(TOOL_PREFIX, ""));
            while (word.find()) {
                mentioned.add(word.group(1));
            }
        }
        Set<String> used = new TreeSet<>(mentioned);
        used.retainAll(tools);
        // check는 분석부터 수정안까지, rules는 규칙 초안, setup은 연결 파일 초안을 쓴다
        assertTrue(used.containsAll(Set.of("list_projects", "start_analysis", "submit_analysis", "propose_inputs", "start_run",
                "get_run", "explain_result", "propose_fix", "draft_rules", "propose_adapter")), "명령이 쓰는 도구: " + used);
        // 도구 이름처럼 생겼는데(get_, start_, propose_ 등으로 시작) 서버에 없는 이름이 본문에 있으면 안 된다
        List<String> unknown = new ArrayList<>();
        for (String m : mentioned) {
            if (m.matches("(get|list|start|submit|fail|propose|draft|explain|read)_.+") && !tools.contains(m)) {
                unknown.add(m);
            }
        }
        assertEquals(List.of(), unknown, "서버에 없는 도구 이름");
    }

    @Test
    void 명령이_안내하는_터미널_명령은_실제로_있다() throws IOException {
        String launcher = Files.readString(Path.of("../packaging/mergeguard"), StandardCharsets.UTF_8);
        for (String name : skillNames()) {
            Matcher m = Pattern.compile("(?m)(?:`|^|/)mergeguard ([a-z][a-z-]*)").matcher(skill(name));
            while (m.find()) {
                String cmd = m.group(1);
                boolean known = Cli.COMMANDS.contains(cmd) || (LAUNCHER_COMMANDS.contains(cmd) && launcher.contains(cmd + ")"));
                assertTrue(known, name + ": 없는 명령 mergeguard " + cmd);
            }
        }
    }

    private static List<String> skillNames() throws IOException {
        try (Stream<Path> dirs = Files.list(SKILLS)) {
            return dirs.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private static String skill(String name) throws IOException {
        return Files.readString(SKILLS.resolve(name).resolve("SKILL.md"), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }
}
