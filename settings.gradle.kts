pluginManagement {
    // The customer-list HUD is a OneConfig Compose HUD written in Kotlin; both plugins follow
    // OneConfig's Kotlin version (kotlin_version in gradle.properties).
    val kotlinVersion = settings.providers.gradleProperty("kotlin_version").get()
    plugins {
        kotlin("jvm") version kotlinVersion
        kotlin("plugin.compose") version kotlinVersion
    }
    repositories {
        exclusiveContent {
            forRepository { maven("https://maven.fabricmc.net") { name = "Fabric" } }
            filter { includeGroupAndSubgroups("net.fabricmc") }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

// Lets Gradle download a JDK when no installed one matches: the Java 25 the build itself runs on
// (gradle/gradle-daemon-jvm.properties) and the java_version compile toolchain.
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = providers.gradleProperty("mod_id").get()
