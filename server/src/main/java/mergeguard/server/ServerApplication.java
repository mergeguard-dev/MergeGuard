package mergeguard.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ServerApplication {
    public static void main(String[] args) {
        if (args.length > 0 && Cli.COMMANDS.contains(args[0])) {
            System.exit(Cli.main(args));
        }
        try {
            SpringApplication.run(ServerApplication.class, args);
        } catch (RuntimeException e) {
            // 포트를 누가 쓰고 있으면 Spring의 영어 보고서만 남는다. 무엇을 하면 되는지 덧붙인다
            if (portInUse(e)) {
                System.err.println();
                Guides.lines("START_PORT_IN_USE", Guides.os(), requestedPort(args, System.getenv("SERVER_PORT"))).forEach(System.err::println);
                System.exit(1);
            }
            throw e;
        }
    }

    /** 켜려던 포트. Spring과 같은 순서로 본다: 명령줄 --server.port, 시스템 속성 server.port, 환경 변수 SERVER_PORT, 기본 8080 */
    static String requestedPort(String[] args, String env) {
        String found = null;
        for (String a : args) {
            if (a.startsWith("--server.port=")) {
                found = a.substring("--server.port=".length()).strip();
            }
        }
        if (found == null || found.isEmpty()) {
            found = System.getProperty("server.port");
        }
        if (found == null || found.isBlank()) {
            found = env;
        }
        return found == null || !found.strip().matches("\\d+") ? Guides.DEFAULT_PORT : found.strip();
    }

    /** 원인을 따라 내려가며 포트 충돌인지 본다. 클래스 이름으로 보는 것은 Spring 판마다 꾸러미가 달라서다 */
    static boolean portInUse(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof java.net.BindException || t.getClass().getSimpleName().equals("PortInUseException")) {
                return true;
            }
        }
        return false;
    }
}
