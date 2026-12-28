plugins {
    java
    id("org.springframework.boot") version "4.2.1"
}

group = "mergeguard"
// 판 번호는 저장소 맨 위 VERSION 파일의 값이다. 아래 의존성의 0.1.0-SNAPSHOT은 저장소 안 라이브러리 모듈의 좌표이고
// 실행 기록의 ruleVersion에도 적히는 값이라 그대로 둔다.
version = file("../VERSION").readText().trim()

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("mergeguard:mergeguard-backend:0.1.0-SNAPSHOT")
    implementation("mergeguard:mergeguard-inputgen:0.1.0-SNAPSHOT")
    // examples/input.schema.json(draft 2020-12) 검사. Jackson 3 계열 버전.
    implementation("com.networknt:json-schema-validator:3.0.9")

    testImplementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.bootJar {
    archiveFileName = "mergeguard-server.jar"
    // 켜져 있는 서버의 jar를 덮어쓰지 않고 새 판을 따로 만들 때: ./gradlew bootJar -PlibsDir=libs-next
    (findProperty("libsDir") as String?)?.let { destinationDirectory = layout.buildDirectory.dir(it) }
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    workingDir = projectDir
}

tasks.test {
    useJUnitPlatform()
    workingDir = projectDir
    systemProperty("mergeguard.examples", rootDir.resolve("../examples").canonicalPath)
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
