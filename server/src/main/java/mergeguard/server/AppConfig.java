package mergeguard.server;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
        return new ProcessRunnerLauncher(Path.of(props.runnerCommand() == null
                ? "../runner/build/install/mergeguard-run/bin/mergeguard-run" : props.runnerCommand())
                .toAbsolutePath().normalize());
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
