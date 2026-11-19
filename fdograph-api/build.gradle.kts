plugins {
    id("org.springframework.boot")
}

dependencies {
    implementation(project(":fdograph-core"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation(testFixtures(project(":fdograph-ingest")))
}