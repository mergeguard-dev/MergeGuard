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
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
