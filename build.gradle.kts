import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.2.0"
    id("com.vanniktech.maven.publish") version "0.37.0"
}

group = "io.github.artohoikkala"
version = "0.1.0"

repositories {
    mavenCentral()
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjdk-release=17")
    }
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("-XX:+EnableDynamicAgentLoading")
}

mavenPublishing {
    publishToMavenCentral()
    signAllPublications()

    coordinates(group.toString(), "ahparser", version.toString())

    pom {
        name.set("AHParser")
        description.set("Lightweight, zero-dependency Kotlin JVM parser combinator library with backtracking, diagnostics, and EBNF/Markdown self-documentation.")
        inceptionYear.set("2026")
        url.set("https://github.com/artohoikkala/ahparser")

        licenses {
            license {
                name.set("MIT License")
                url.set("https://opensource.org/licenses/MIT")
                distribution.set("repo")
            }
        }

        developers {
            developer {
                id.set("artohoikkala")
                name.set("Arto Hoikkala")
                url.set("https://github.com/artohoikkala")
            }
        }

        scm {
            url.set("https://github.com/artohoikkala/ahparser")
            connection.set("scm:git:git://github.com/artohoikkala/ahparser.git")
            developerConnection.set("scm:git:ssh://git@github.com/artohoikkala/ahparser.git")
        }
    }
}
