val jenaVersion = project.property("jenaVersion") as String

dependencies {
    api("org.springframework.boot:spring-boot-starter-neo4j")
    api("org.apache.jena:jena-arq:$jenaVersion")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
