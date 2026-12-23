plugins {
    java
    application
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
    implementation("mergeguard:mergeguard-backend:0.1.0-SNAPSHOT")
    implementation("tools.jackson.core:jackson-databind:3.1.9")
    // 연결 파일의 inputSchema 검사. server와 같은 검사기, 같은 버전을 쓴다.
    implementation("com.networknt:json-schema-validator:3.0.9")

    testImplementation(platform("org.junit:junit-bom:5.14.5"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "mergeguard.inputgen.Main"
    applicationName = "mergeguard-inputs"
}

tasks.test {
    useJUnitPlatform()
    // 공개 예시(examples/) 위치. 보류 평가 자료는 읽지 않는다.
    systemProperty("mergeguard.examples", file("../examples").absolutePath)
    // 공개 실험 저장소 원본(lab/). 연결 파일로 등록한 프로젝트의 입력 검사에 쓴다.
    systemProperty("mergeguard.lab", file("../lab").absolutePath)
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
