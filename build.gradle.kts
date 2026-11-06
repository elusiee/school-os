import org.springframework.boot.gradle.tasks.run.BootRun
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.JavaExec

plugins {
    java
    id("org.springframework.boot") version "4.1.1"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.graalvm.buildtools.native") version "1.1.18"
    id("org.owasp.dependencycheck") version "13.0.0"
    id("org.cyclonedx.bom") version "2.2.0"
}

// Configure the OWASP plugin settings using Kotlin DSL
//dependencyCheck {
//    // Generate both interactive HTML and raw JSON/XML formats
//    formats = listOf("HTML", "JSON")
//
//    // Fail the Gradle build if a CVE score is 7.0 (High) or worse
//    failBuildOnCVSS = 7.0f
//
//    // Strongly recommended to prevent rate-limiting and timeouts
//    nvd {
//        // Checks for a command line property first, then falls back to environment
//        apiKey = (findProperty("nvdApiKey") as? String) ?: ""
//    }
//}

group = "com.empuci"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
    google()
}

extra["tomcat.version"] = "11.0.25"
extra["jackson-2-bom.version"] = "2.22.3"
extra["netty.version"] = "4.2.18.Final"


dependencies {
    implementation("org.webjars.npm:dompurify:3.4.17")
    implementation("tools.jackson.core:jackson-core:3.1.7")
    implementation("tools.jackson.core:jackson-databind:3.1.7")
    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("me.paulschwarz:spring-dotenv:4.0.0")
    implementation("org.springframework.boot:spring-boot-starter-validation")
//	implementation("org.apache.poi:poi:5.3.0")
//	implementation("org.apache.poi:poi-ooxml:5.4.0")
    implementation("org.apache.poi:poi:5.4.0")
    implementation("org.apache.poi:poi-ooxml:5.4.0")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.1.1")
    implementation("org.webjars:swagger-ui:5.34.1")
    implementation("net.logstash.logback:logstash-logback-encoder:7.4")
    implementation("com.twilio.sdk:twilio:13.0.2")
    implementation("org.jsoup:jsoup:1.23.2")
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")

    // --- health check & metrics ---
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")

    runtimeOnly("org.postgresql:postgresql")
    compileOnly("org.projectlombok:lombok:1.18.42")
    annotationProcessor("org.projectlombok:lombok:1.18.42")

    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-json")
    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    runtimeOnly("com.h2database:h2")

    testCompileOnly("org.projectlombok:lombok")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testAnnotationProcessor("org.projectlombok:lombok")
}

dependencyLocking {
    lockAllConfigurations()
}


// Required for SpEL parameter-name resolution (#featureKey, #request, etc.)
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
    options.compilerArgs.add("-proc:full")
//    options.compilerArgs.addAll(
//        listOf("-Xlint:deprecation", "-Xlint:unchecked")
//    )
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// The existing test suite is a regular JVM suite. Native test AOT generates
// repository sources that are not needed for production nativeCompile and
// currently conflicts with Spring Data validation annotations in this project.
listOf("processTestAot", "compileAotTestJava", "processAotTestResources", "aotTestClasses").forEach { taskName ->
    tasks.named(taskName) {
        enabled = false
    }
}

graalvmNative {
    binaries {
        named("main") {
            imageName.set("school-mgt-system")

            // Builder JVM heap. Your reasoning is sound: 12g fits within the
            // 7.7 GB RAM + 10 GB swap budget on the ARM runner.
            jvmArgs.add("-Xmx12g")
            jvmArgs.add("-Xss4m")

            // Deadlock watchdog workaround — keep as-is.
            buildArgs.add("-H:+UnlockExperimentalVMOptions")
            buildArgs.add("-H:DeadlockWatchdogInterval=0")

            // --- GC tuning for build-time thrashing -------------------------
            // Switch from the default "adaptive" policy (very aggressive,
            // keeps footprint low but GCs constantly on memory-constrained
            // runners) to "space/time" (lazier, fewer collections, better
            // throughput during analysis). See GraalVM Serial GC policy docs.
            buildArgs.add(
                "-H:InitialCollectionPolicy=" +
                        "com.oracle.svm.core.genscavenge.CollectionPolicy\$BySpaceAndTime"
            )

            // Tell the builder to use only the 2 cores available on the
            // runner rather than oversubscribing with more threads than
            // physical cores. Prevents context-switch overhead during
            // the points-to analysis.
            buildArgs.add("-H:NumberOfThreads=2")

            // Fail loudly rather than silently produce a JVM-based image.
            buildArgs.add("--no-fallback")
        }
    }
}

//dependencyCheck {
//	failBuildOnCVSS = 7.0f
//	data {
//		directory = file("$rootDir/.gradle/dependency-check-data").path
//	}
//	suppressionFile = file("security/dependency-check-suppressions.xml").takeIf { it.exists() }?.path
//	nvd {
//		apiKey = providers.gradleProperty("nvd.apiKey").orElse("").get()
//		delay = 5000
//		validForHours = 24
//	}
//}

dependencyCheck {
    // Generate both interactive HTML and raw JSON/XML formats
    formats = listOf("HTML", "JSON")
    failBuildOnCVSS = 7.0f

    data {
        directory = file("$rootDir/.gradle/dependency-check-data").path
    }

    autoUpdate = true

    suppressionFile = file("security/dependency-check-suppressions.xml").takeIf { it.exists() }?.path

    nvd {
        // Corrected: Grabs 'nvdApiKey' from gradle.properties OR system environment
        apiKey = providers.gradleProperty("nvdApiKey")
            .orElse(providers.environmentVariable("NVD_API_KEY"))
            .orElse("")
            .get()

        delay = 5000
        validForHours = 24

    }
}


tasks.named<JavaExec>("processAot") {
    systemProperty("spring.profiles.active", "prod,migrate")
}

tasks.named<BootRun>("bootRun") {
    systemProperty(
        "spring.profiles.active",
        System.getProperty("spring.profiles.active")
            ?: System.getenv("SPRING_PROFILES_ACTIVE")
            ?: "dev"
    )
    systemProperties(System.getProperties().mapKeys { it.key.toString() })
}