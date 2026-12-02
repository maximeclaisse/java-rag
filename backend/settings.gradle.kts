rootProject.name = "backend"

// Lets Gradle download JDK 21 when the machine only has another JDK
// (see java.toolchain in build.gradle.kts).
plugins {
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
