package mergeguard.server;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 여기의 비밀 값은 모두 지어낸 것이다. 널리 쓰이는 키 모양은 공개 점검에 걸리지 않게 이어 붙여 만든다. */
class MaskerTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static void hides(String path, String text, String... secrets) {
        String out = new Masker().file(path, text);
        for (String s : secrets) {
            assertFalse(out.contains(s), "가려지지 않음: " + text + "\n→ " + out);
        }
        assertTrue(out.contains("[MASKED-1]"), out);
        assertEquals(text.lines().count(), out.lines().count(), "줄 수는 그대로");
    }

    private static void keeps(String path, String... texts) {
        for (String t : texts) {
            assertEquals(t, new Masker().file(path, t));
        }
    }

    @Test
    void 코드에_적힌_비밀번호와_키를_가린다() {
        hides("A.java", "String password = \"hunter2!\";", "hunter2");
        hides("A.java", "private static final String JWT_SECRET_KEY =\n        \"my long secret phrase\"\n        + \"second part\";", "my long", "second part");
        hides("A.java", "builder.password(\"hunter2!\")", "hunter2");
        hides("A.java", "user.setPassword(passwordEncoder.encode(\"hunter2!\"));", "hunter2");
        hides("A.java", "props.put(\"spring.datasource.password\", \"hunter2!\");", "hunter2");
        hides("A.java", "System.getenv().getOrDefault(\"DB_PASSWORD\", \"hunter2!\")", "hunter2");
        hides("A.java", "@Value(\"${jwt.secret:hunter2!}\") String s;", "hunter2");
        hides("A.java", "DriverManager.getConnection(url, \"sa\", \"hunter2!\")", "hunter2");
        hides("A.java", "new UsernamePasswordAuthenticationToken(\"user\", \"hunter2!\")", "hunter2");
        hides("A.java", "// 관리자 password: hunter2!", "hunter2");
        hides("A.java", "String body = \"{\\\"password\\\":\\\"hunter2!\\\"}\";", "hunter2");
        hides("A.java", "String u = \"jdbc:mysql://db/shop?user=sa&password=hunter2!\";", "hunter2");
        hides("A.java", "String u = \"mongodb://admin:hunter2!@db:27017/x\";", "hunter2");
        hides("A.java", "String dbPw = \"hunter2!\";", "hunter2");
        hides("A.java", "String apiKey = \"\"\"\n  hunter2!\n  \"\"\";", "hunter2");
        hides("A.kt", "val clientSecret: String = \"hunter2!\"", "hunter2");
        hides("build.gradle", "credentials {\n  username 'ci'\n  password 'hunter2!'\n}", "hunter2");
    }

    @Test
    void 설정과_글에_적힌_값을_가린다() {
        hides("application.yml", "spring:\n  datasource:\n    password: hunter2! # 예전 값 hunter1", "hunter2", "hunter1");
        hides("application.yml", "jwt:\n  secret: \"hunter2!\"", "hunter2");
        hides("application.yml", "password: ${DB_PASSWORD:hunter2!}", "hunter2");
        hides("application.properties", "app.api-key=hunter2! and more", "hunter2", "and more");
        hides(".env", "export AWS_SECRET_ACCESS_KEY=hunter2!", "hunter2");
        hides("Dockerfile", "ENV DB_PASSWORD=hunter2!", "hunter2");
        hides("docker-compose.yml", "environment:\n  - POSTGRES_PASSWORD=hunter2!", "hunter2");
        hides("deploy.yaml", "- name: DB_PASSWORD\n  value: hunter2!", "hunter2");
        hides("settings.xml", "<password>hunter2!</password>", "hunter2");
        hides("beans.xml", "<property name=\"password\" value=\"hunter2!\"/>", "hunter2");
        hides("a.json", "{\"user\": \"sa\", \"password\": \"hunter2!\"}", "hunter2");
        hides("schema.sql", "CREATE USER sa IDENTIFIED BY 'hunter2!'", "hunter2");
        hides("app.log", "Using generated security password: 8a7b6c5d-aaaa", "8a7b6c5d");
    }

    @Test
    void 이름이_없어도_모양으로_아는_키를_가린다() {
        String jwt = "eyJ" + "hbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbmF0dXJl";
        for (String key : List.of("gh" + "p_0123456789abcdefghijABCDEFGHIJ012345", "AK" + "IA0123456789ABCDEF", "sk-" + "ant-api03-0123456789abcdef",
                "AI" + "za0123456789abcdefghijklmnopqrstuvwxyz", "xo" + "xb-1234567890-abcdef", "sk_" + "live_0123456789abcdef", jwt)) {
            hides("A.java", "call(\"" + key + "\");", key);
        }
        hides("A.java", "header(\"Authorization\", \"Basic YWRtaW46aHVudGVyMg==\")", "YWRtaW46");
        String pem = "-----BEGIN RSA " + "PRIVATE KEY-----\nMIIEpAIBAAKCAQEA0123\nabcdEFGH4567\n-----END RSA " + "PRIVATE KEY-----\nkeep: me\n";
        hides("key.pem", pem, "MIIEpAIB", "abcdEFGH");
        assertTrue(new Masker().file("key.pem", pem).contains("keep: me"));
        // diff가 키의 끝 줄 앞에서 끊겨도 가린다
        hides("key.pem", "+-----BEGIN " + "PRIVATE KEY-----\n+MIIEpAIBAAKCAQEA0123\n+abcdEFGH4567\n", "MIIEpAIB", "abcdEFGH");
    }

    @Test
    void 비밀이_아닌_것은_그대로_둔다() {
        keeps("A.java", "String token = tokenService.issue(user);", "if (password == null) throw new IllegalArgumentException(\"password가 없습니다\");",
                "@PostMapping(\"/token\")", "request.getHeader(\"X-Auth-Token\")", "String TOKEN_HEADER = \"X-Auth-Token\";", "int maxTokens = 16000;",
                "String tokenPrefix = \"Bearer \";", "@Value(\"${jwt.secret}\") String s;", "record Login(String id, String password) {}",
                "String passwordMessage = \"비밀번호가 틀렸습니다\";", "tokenStore.find(\"orders\")", "stock.decrease(\"ORDER-1\", 42);",
                "import org.springframework.security.crypto.password.PasswordEncoder;");
        keeps("application.yml", "password: ${DB_PASSWORD}", "token-validity: 3600", "url: jdbc:h2:mem:shop", "max-orders: 50", "password:", "password: \"\"");
        // 이름이 든 글의 닫는 따옴표를 여는 따옴표로 읽지 않는다
        keeps("A.java", "json.path(\"max_tokens\").asInt(json.path(\"stop\"))", "addCriterion(\"password =\", value, \"orders\");",
                "post(web + \"/oauth/token\", Map.of(\"client\", id));", "req.header(\"x-api-key\", c.key()).header(\"version\", V);",
                "throw new BadCredentialsException(\"다시 로그인해 주세요\");");
        keeps("a.json", "{\"type\": \"password\",\n \"value\": \"orders\"}", "{\"password\": \"{{PASSWORD}}\"}");
        keeps("mapper.xml", "<result column=\"password\" jdbcType=\"VARCHAR\"/>", "password = #{password,jdbcType=VARCHAR},");
        keeps("application.yml", "password: # 비워 둠");
        assertEquals("spring.datasource.password=${MYSQL_PASS:[MASKED-1]}", new Masker().file("a.properties", "spring.datasource.password=${MYSQL_PASS:petclinic}"));
        String same = "diff --git a/src/Order.java b/src/Order.java\n--- a/src/Order.java\n+++ b/src/Order.java\n@@ -1,2 +1,2 @@ class Order {\n-  int limit = 50;\n+  int limit = 42;\n";
        assertEquals(same, new Masker().diff(same));
    }

    @Test
    void diff는_파일마다_줄_머리표와_덩이_제목까지_본다() {
        String diff = "diff --git a/src/A.java b/src/A.java\n--- a/src/A.java\n+++ b/src/A.java\n@@ -1 +1 @@ String token = \"hunter1!\";\n"
                + "-  String password = \"hunter2!\";\n+  String password =\n+      \"hunter3!\";\n+  token = issue(user);\n"
                + "diff --git a/conf/app.yml b/conf/app.yml\n--- a/conf/app.yml\n+++ b/conf/app.yml\n@@ -1 +1 @@ password: hunter4!\n-  secret: hunter5!\n+  secret: hunter6!\n+  limit: 42\n";
        String out = new Masker().diff(diff);
        assertFalse(out.contains("hunter"), out);
        assertTrue(out.contains("+  token = issue(user);") && out.contains("+  limit: 42") && out.contains("+++ b/conf/app.yml"), out);
        assertEquals(diff.lines().count(), out.lines().count());
    }

    @Test
    void 같은_값은_같은_표시로_가리고_답에_적힌_표시는_되돌린다() {
        Masker m = new Masker();
        String src = "seed(\"admin\", \"Adm1n-pass\");\nString password = \"Adm1n-pass\";";
        String out = m.known(m.file("Seed.java", src));
        assertEquals("seed(\"admin\", \"[MASKED-1]\");\nString password = \"[MASKED-1]\";", out, "이름 없는 자리의 같은 값도 가린다");
        assertEquals(out, m.known(m.file("Seed.java", out)), "두 번 가려도 그대로");
        assertEquals(src, m.restore(out));

        JsonNode answer = JSON.readTree("{\"body\":{\"id\":\"admin\",\"password\":\"[MASKED-1]\"},\"n\":3,\"x\":[\"[MASKED-9]\"]}");
        JsonNode back = m.restore(answer);
        assertEquals("Adm1n-pass", back.path("body").path("password").asString());
        assertEquals(3, back.path("n").asInt());
        assertEquals("[MASKED-9]", back.path("x").get(0).asString(), "모르는 표시는 두다");
        assertEquals("[MASKED-1]", m.json(back).path("body").path("password").asString());
        assertEquals("[MASKED-1]", answer.path("body").path("password").asString(), "받은 것은 바꾸지 않는다");

        String pem = "a\n-----BEGIN " + "PRIVATE KEY-----\nMIIEpAIBAAKCAQEA0123\nabcd\n-----END " + "PRIVATE KEY-----\nb\n";
        assertEquals(pem, m.restore(m.file("k.pem", pem)), "여러 줄 값도 그대로 되돌린다");
    }

    @Test
    void 도구의_답에서는_되돌려_저장한_짧은_값도_다시_가린다() {
        Masker m = new Masker();
        m.file("A.java", "String password = \"changeme\";");
        String out = m.answer(JSON.readTree("{\"pin\":\"changeme\",\"quote\":\"password = \\\"changeme\\\"\",\"diff\":\"+ String secret = \\\"other\\\";\",\"save\":{\"token\":\"data.accessToken\"},\"id\":\"O1\"}")).toString();
        assertFalse(out.contains("changeme") || out.contains("other"), out);
        assertTrue(out.contains("data.accessToken") && out.contains("O1"), out);
    }

    @Test
    void 되돌린_값은_짧거나_따옴표가_있어도_다시_보내는_글에서_가린다() {
        for (String v : java.util.List.of("changeme", "admin", "1234", "100", "Adm1n-pass9", "Ab1\\\"quote99", "p1a\\\\ss-word")) {
            Masker m = new Masker();
            String src = m.known(m.file("Seed.java", "String password = \"" + v + "\";"));
            JsonNode last = m.adapter(JSON.readTree("{\"steps\":[{\"name\":\"login\",\"body\":{\"pin\":\"[MASKED-1]\",\"x\":\"a-[MASKED-1]\"}}]}"));
            String raw = last.path("steps").get(0).path("body").path("pin").asString();
            assertEquals(v.translateEscapes(), raw, "앱에 보낼 값은 코드의 이스케이프를 푼 것이다");
            String quoted = JSON.writeValueAsString(raw);
            var s = new SetupSource.Source(src, 1, 0, java.util.List.of(), java.util.List.of(), null);
            String sent = AutoSetup.prompt(s, null, last, "틀린 값: " + quoted + " 또는 " + raw + "가 아님 [MASKED-100]", m);
            assertFalse(sent.contains(raw) && !raw.equals("100") || sent.contains(quoted), sent);
            assertTrue(sent.contains("또는 [MASKED-1]가 아님 [MASKED-100]"), sent);
            String told = m.answer(JSON.createObjectNode().put("title", "login with " + raw + " here").put("pin", raw).put("x", "a-" + raw)).toString();
            assertEquals("{\"title\":\"login with [MASKED-1] here\",\"pin\":\"[MASKED-1]\",\"x\":\"a-[MASKED-1]\"}", told);
        }
    }

    @Test
    void 연결_파일에는_값_자리에만_소스에_있던_값만_되돌린다() {
        Masker m = new Masker();
        m.file("app.yml", "password: from-config-1");
        m.file("Seed.java", "String password = \"from-code-2\";");
        JsonNode a = m.adapter(JSON.readTree("{\"steps\":[{\"name\":\"use [MASKED-2]\",\"body\":{\"a\":\"[MASKED-1]\",\"b\":\"[MASKED-2]\"}}],\"env\":{\"K\":\"[MASKED-2]\"}}"));
        assertEquals("{\"steps\":[{\"name\":\"use [MASKED-2]\",\"body\":{\"a\":\"[MASKED-1]\",\"b\":\"from-code-2\"}}],\"env\":{\"K\":\"from-code-2\"}}", a.toString());
        assertTrue(m.leftover(a));
        assertFalse(m.leftover(JSON.readTree("{\"steps\":[{\"name\":\"use [MASKED-1]\",\"body\":{\"b\":\"[MASKED-2]\"}}]}")));
        assertEquals("{\"pw\":\"[MASKED-1]\"}", m.input(JSON.readTree("{\"pw\":\"[MASKED-1]\"}")).toString());
        // 같은 값이 소스에도 있으면 쓸 수 있다
        m.file("Other.java", "String token = \"from-config-1\";");
        assertEquals("{\"pw\":\"from-config-1\"}", m.input(JSON.readTree("{\"pw\":\"[MASKED-1]\"}")).toString());
    }

    @Test
    void 연결_파일의_이름과_자리표시는_건드리지_않는다() {
        String adapter = "{\"save\":{\"token\":\"accessToken\"},\"headers\":{\"Authorization\":\"Bearer {saved.token}\"},\"body\":{\"password\":\"$password\"}}";
        assertEquals(adapter, new Masker().known(adapter));
        assertEquals(JSON.readTree("{\"password\":\"$password\"}"), new Masker().json(JSON.readTree("{\"password\":\"$password\"}")));
    }

    @Test
    void 한도까지_큰_변경도_오래_걸리지_않는다() {
        for (String line : List.of("+  String password = \"hunter2!\"; call(a, b);\n", "+aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "+ token token : \n", "\"password\" \"'", "\n+ \n", "-----BEGIN PRIVATE" + " KEY-----\nabc")) {
            String big = "diff --git a/A.java b/A.java\n" + line.repeat(AiAssist.MAX_DIFF_CHARS / line.length());
            assertTimeoutPreemptively(java.time.Duration.ofSeconds(20), () -> {
                new Masker().diff(big);
                new Masker().diff(big.replace("A.java", "a.yml"));
            }, line);
        }
    }
}
