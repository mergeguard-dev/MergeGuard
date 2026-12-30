package mergeguard.server;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class AppConfig implements WebMvcConfigurer {
    private final MergeGuardProperties props;

    AppConfig(MergeGuardProperties props) {
        this.props = props;
    }

    @Bean
    RunnerLauncher processRunnerLauncher() {
        return new ProcessRunnerLauncher(runnerScript());
    }

    @Bean
    InputValidator inputValidator() {
        return new InputValidator(Path.of(props.schema() == null ? "../examples/input.schema.json" : props.schema()));
    }

    @Bean
    ProjectRegistry projectRegistry() {
        return new ProjectRegistry(props.projects(),
                Path.of(props.projectsDir() == null ? "projects" : props.projectsDir()).toAbsolutePath().normalize());
    }

    @Bean
    RepoImporter repoImporter(ProjectRegistry registry) {
        return new RepoImporter(Path.of(props.dataDir() == null ? "data" : props.dataDir()).resolve("repos"),
                Path.of(props.projectsDir() == null ? "projects" : props.projectsDir()), registry);
    }

    private Path dataDir() {
        return Path.of(props.dataDir() == null ? "data" : props.dataDir());
    }

    /** AI 응답과 GitHub 허락을 기다리는 일. 실행 줄(runExecutor)을 막지 않게 따로 둔다. */
    private final ExecutorService waiting = Executors.newVirtualThreadPerTaskExecutor();

    @Bean
    AiSettings aiSettings(@Value("${mergeguard.ai-api-key:}") String key, @Value("${mergeguard.ai-provider:}") String provider,
            @Value("${mergeguard.ai-model:}") String model) {
        // 환경 변수 MERGEGUARD_AI_API_KEY 등으로 켜면 화면에서 연결하지 않아도 그 AI를 쓴다(CI, 서버에 띄울 때). 화면에서 연결하면 그쪽이 먼저다
        return new AiSettings(dataDir().resolve("ai.json"), AiSettings.fromEnv(provider, model, key));
    }

    /**
     * 이 PC에서 도는 무료 모델. Ollama가 켜져 있으면 작은 모델 하나를 받아 연결한다.
     *
     * @param model 받을 모델. 기본은 1GB 안팎의 코드용 모델
     */
    @Bean(destroyMethod = "close")
    LocalModel localModel(AiSettings settings,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.ollama-url:http://127.0.0.1:11434}") String ollama,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.local-model:qwen2.5-coder:1.5b}") String model,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.local-runtime:off}") String runtime) {
        // 실행기를 직접 받아 켜는 것은 설치본에서만 켠다(application-dist.yml). 소스 폴더와 테스트에서는 내려받기가 시작되지 않는다.
        OllamaRuntime rt = "auto".equals(runtime)
                ? new OllamaRuntime(dataDir().resolve("ollama"), OllamaRuntime.forThisPc(), OllamaRuntime.VERSION, ollama) : null;
        LocalModel local = new LocalModel(settings, ollama, model, waiting, rt);
        waiting.execute(local::resume);
        return local;
    }

    /** 이 PC에 Claude Code가 있는지 보는 것. 연결 화면의 안내에만 쓴다. */
    @Bean
    ClaudeCode claudeCode() {
        return new ClaudeCode(Install.plugin(Install.app()));
    }

    /**
     * @param anthropicBaseUrl 테스트에서만 채운다
     * @param timeout AI 요청 하나를 기다리는 시간. 그래픽 카드 없이 큰 무료 모델을 돌리는 PC는 5분으로 모자라 늘릴 수 있다(예: --mergeguard.ai-timeout=20m)
     */
    @Bean
    AiClient aiClient(@org.springframework.beans.factory.annotation.Value("${mergeguard.anthropic-base-url:}") String anthropicBaseUrl,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.ai-timeout:5m}") String timeout,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.ai-max-tokens:16000}") int maxTokens) {
        return new AiClient(anthropicBaseUrl.isBlank() ? null : anthropicBaseUrl, AiClient.timeout(timeout)).maxTokens(maxTokens);
    }

    /** 자동 준비와 화면의 연결 시험은 설치된 실행기(터미널의 mergeguard try와 같은 것)로 한다. 윈도우에서는 점검과 같이 .bat을 부른다. */
    @Bean
    AutoSetup.Trial setupTrial(CustomProjects custom, WeakIsolation weak) {
        return new AutoSetup.RunnerTrial(runnerScript(), custom, weak::forRun);
    }

    /** 실행기 스크립트. 윈도우에서는 확장자 없는 셸 스크립트를 CreateProcess가 못 띄우므로(error=193) 옆의 .bat을 쓴다. */
    Path runnerScript() {
        return Install.script(Path.of(props.runnerCommand() == null
                ? "../runner/build/install/mergeguard-run/bin/mergeguard-run" : props.runnerCommand())
                .toAbsolutePath().normalize(), ".bat", Install.WINDOWS);
    }

    @Bean
    AutoSetup autoSetup(AiSettings settings, AiClient client, ProjectRegistry projects, CustomProjects custom, AutoSetup.Trial trial) {
        return new AutoSetup(settings, client, projects, custom, trial, waiting);
    }

    @Bean
    AiAssist aiAssist(AiSettings settings, AiClient client, AnalysisService analyses) {
        return new AiAssist(settings, client, analyses, waiting);
    }

    @Bean
    AiExplain aiExplain(AiSettings settings, AiClient client, AnalysisService analyses, RunService runs) {
        return new AiExplain(settings, client, analyses, runs);
    }

    @Bean
    AiFix aiFix(AiSettings settings, AiClient client, AnalysisService analyses, RunService runs, AiExplain explain) {
        return new AiFix(settings, client, analyses, runs, explain);
    }

    @Bean
    AiRules aiRules(AiSettings settings, AiClient client, ProjectRegistry projects, CustomProjects custom, AutoSetup setup, RunService runs) {
        return new AiRules(settings, client, projects, custom, setup, runs);
    }

    /**
     * @param clientId MergeGuard의 GitHub OAuth 앱 Client ID. 비밀 값이 아니다(기기 인증은 client secret을 쓰지 않는다).
     */
    @Bean
    GitHubLogin gitHubLogin(RepoImporter importer,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.github-client-id:Ov23lij3tNloe2SLhgIM}") String clientId,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.github-web:https://github.com}") String web,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.github-api:https://api.github.com}") String api) {
        GitHubLogin login = new GitHubLogin(dataDir().resolve("github.json"), clientId, web, api, waiting);
        importer.tokenSource(login::token);
        return login;
    }

    @Bean
    RunStore runStore() throws IOException {
        return new RunStore(Path.of(props.dataDir() == null ? "data" : props.dataDir()));
    }

    @Bean
    AnalysisStore analysisStore() throws IOException {
        return new AnalysisStore(Path.of(props.dataDir() == null ? "data" : props.dataDir()));
    }

    /** 실행은 한 번에 하나. Docker·Gradle 빌드가 무거워서 동시 실행 이득보다 간섭 위험이 크다. */
    @Bean(destroyMethod = "shutdownNow")
    ExecutorService runExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "mergeguard-run");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * 빌드해 둔 화면(web/dist)이 있으면 서버가 같은 주소에서 함께 내보낸다. 화면을 보려고 Node 개발 서버를 따로 띄우지 않아도 된다.
     * 화면은 해시 주소(#/...)만 쓰므로 index.html 하나면 된다. /api와 /mcp는 컨트롤러가 먼저 받는다.
     */
    @Override
    public void addResourceHandlers(org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry registry) {
        Path web = webDir();
        if (web != null) {
            // 서버를 새 판으로 바꾼 뒤에도 브라우저가 예전 화면을 붙들고 있지 않게, 쓸 때마다 바뀌었는지 묻게 한다.
            registry.addResourceHandler("/**").addResourceLocations(web.toUri().toString())
                    .setCacheControl(org.springframework.http.CacheControl.noCache());
        }
    }

    @Override
    public void addViewControllers(org.springframework.web.servlet.config.annotation.ViewControllerRegistry registry) {
        if (webDir() != null) {
            registry.addViewController("/").setViewName("forward:/index.html");
        }
    }

    /** @return index.html이 있는 화면 폴더. 없으면 null(API만 켠다) */
    private Path webDir() {
        Path web = Path.of(props.webDir() == null ? "../web/dist" : props.webDir()).toAbsolutePath().normalize();
        return java.nio.file.Files.isRegularFile(web.resolve("index.html")) ? web : null;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (!props.corsOrigins().isEmpty()) {
            registry.addMapping("/api/**").allowedOrigins(props.corsOrigins().toArray(String[]::new))
                    .allowedMethods("GET", "POST");
        }
    }
}
