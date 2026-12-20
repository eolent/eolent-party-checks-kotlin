plugins { id("eolent.kotlin-library") }

description = "Eolent Party checks module, HTTP API: the operations, the jobs, the event handlers, the module manifest and messages."

dependencies {
    api(project(":party-checks:eolent-party-checks-infrastructure"))
    api(libs.eolent.kernel.web)
    api(libs.eolent.kernel.jobs)
    compileOnly("jakarta.servlet:jakarta.servlet-api")
}

dependencies {
    testImplementation(libs.eolent.parties)
    testImplementation(libs.eolent.kernel.data.postgresql)
    testImplementation(libs.eolent.kernel.data.mysql)
    testImplementation(libs.eolent.tenants)
    testImplementation(libs.eolent.identity)
    testImplementation(libs.eolent.audit)
    testImplementation(libs.eolent.localization)
    testImplementation(libs.eolent.jobs)
    testImplementation(libs.eolent.settings)
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-resttestclient")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-mysql")
    // GPLv2 with the Universal FOSS Exception: test scope only (hub ADR 0014, decision 5).
    testRuntimeOnly("com.mysql:mysql-connector-j")
}

tasks.test {
    // The check against the real registers, for a maintainer only: -Peolent.live=true. CI never sets it.
    systemProperty("eolent.live", providers.gradleProperty("eolent.live").getOrElse("false"))
}
