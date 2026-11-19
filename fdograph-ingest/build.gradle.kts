plugins {
    id("org.springframework.boot")
    `java-test-fixtures`
}

val sqliteVersion = project.property("sqliteVersion") as String

dependencies {
    api(project(":fdograph-core"))
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.yaml:snakeyaml")
    implementation("org.xerial:sqlite-jdbc:$sqliteVersion")

    testFixturesApi(project(":fdograph-core"))
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.springframework.boot:spring-boot-starter-jackson")
    testFixturesApi("org.springframework.boot:spring-boot-testcontainers")
    testFixturesApi("org.testcontainers:testcontainers-neo4j")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    // relative paths such as the default data directory are resolved from the repository root
    workingDir = rootProject.projectDir
}