plugins {
    java
}

group = "mergeguard"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // 입력 JSON 파싱. Spring Boot 4.x가 쓰는 Jackson 3 계열과 맞춘다.
    implementation("tools.jackson.core:jackson-databind:3.1.9")

    testImplementation(platform("org.junit:junit-bom:5.14.5"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // 공개 연습 입력 위치. 테스트에서만 읽는다. 제품 코드는 파일 경로를 모른다.
    systemProperty("mergeguard.examples", rootDir.resolve("../examples").canonicalPath)
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
