plugins {
	java
	id("org.springframework.boot") version "4.1.3"
	id("io.spring.dependency-management") version "1.1.7"
	id("com.diffplug.spotless") version "8.12.0"
}

group = "io.github.maximeclaisse"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

dependencyManagement {
	imports {
		// Spring AI 2.0.x is aligned with Spring Boot 4.1 (see ROADMAP.md).
		mavenBom("org.springframework.ai:spring-ai-bom:2.0.3")
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.0")
	implementation("org.springframework.ai:spring-ai-starter-model-openai")
	implementation("org.springframework.ai:spring-ai-starter-vector-store-pgvector")
	implementation("org.springframework.ai:spring-ai-pdf-document-reader")

	runtimeOnly("org.postgresql:postgresql")
	// Spring Boot 4 modularizes auto-configurations: Flyway only activates with its own starter.
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")

	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-data-jdbc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
}

// Only the executable Spring Boot jar is produced (no "-plain" jar next to it).
tasks.jar {
	enabled = false
}

tasks.named<Test>("test") {
	// The OpenAPI export is a build step, not a regression test.
	useJUnitPlatform {
		excludeTags("openapi-export")
	}
}

// Writes build/openapi/openapi.yaml: the contract consumed by frontend/.
// Started from the repository root with `make openapi`.
tasks.register<Test>("openApiExport") {
	group = "documentation"
	description = "Exports the OpenAPI contract to build/openapi/openapi.yaml."
	useJUnitPlatform {
		includeTags("openapi-export")
	}
	testClassesDirs = sourceSets["test"].output.classesDirs
	classpath = sourceSets["test"].runtimeClasspath
	val outputFile = layout.buildDirectory.file("openapi/openapi.yaml")
	systemProperty("openapi.export.path", outputFile.get().asFile.absolutePath)
	outputs.file(outputFile)
}

spotless {
	java {
		palantirJavaFormat()
		removeUnusedImports()
	}
}
