// Minecraft 26.x ships unobfuscated with Mojang names. The `net.fabricmc.fabric-loom` plugin
// (not `fabric-loom` / `fabric-loom-remap`) does no remapping: there is no `mappings` line,
// dependencies are plain `implementation`, and the shipped artifact is `jar`, not `remapJar`.
//
// The project is Java except the customer-list HUD (src/main/kotlin/.../hud/CustomerListHud.kt):
// OneConfig v1 HUDs are Compose (`@Composable Content()`), which needs the Kotlin + Compose
// compiler plugins. Their version is kotlin_version (gradle.properties), set in
// settings.gradle.kts.
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("net.fabricmc.fabric-loom") version "1.17.21"
    kotlin("jvm")
    kotlin("plugin.compose")
    id("com.diffplug.spotless") version "8.12.0"
}

val modId: String = providers.gradleProperty("mod_id").get()
val modName: String = providers.gradleProperty("mod_name").get()
// The root Java package: maven_group + mod_id (io.github.gotmemes.restaurantrusher).
val modPackage: String = providers.gradleProperty("maven_group").get() + "." + modId
// The jar's file name: the display name without spaces.
val archiveName: String = modName.replace(" ", "")
val minecraftVersion: String = providers.gradleProperty("minecraft_version").get()
val loaderVersion: String = providers.gradleProperty("fabric_loader_version").get()
val fabricApiVersion: String = providers.gradleProperty("fabric_api_version").get()
val oneConfigVersion: String = providers.gradleProperty("oneconfig_version").get()
val javaVersion: Int = providers.gradleProperty("java_version").get().toInt()
// Optional recordings for ReplayTest (not part of this repository): -Prr_data_dir=..., else the
// RR_DATA_DIR environment variable, else ../rr-data. A zip of the folder unpacked as-is nests it
// one level deeper (rr-data/rr-data); accept both.
val rrDataDir: File = file(
    providers.gradleProperty("rr_data_dir")
        .orElse(providers.environmentVariable("RR_DATA_DIR"))
        .getOrElse("../rr-data")
).let { dir ->
    val nested = dir.resolve("rr-data")
    val useNested = !dir.resolve("recordings").isDirectory && nested.resolve("recordings").isDirectory
    if (useNested) nested else dir
}

version = providers.gradleProperty("mod_version").get()
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = archiveName
}

// MOD_ID and MOD_NAME in RestaurantRusherClient come from gradle.properties through this generated
// class, so the ids in Java and fabric.mod.json can't drift apart.
val generateModInfo = tasks.register("generateModInfo") {
    val outDir = layout.buildDirectory.dir("generated/sources/modInfo/java/main")
    val values = mapOf("ID" to modId, "NAME" to modName)
    inputs.properties(values)
    outputs.dir(outDir)
    doLast {
        val path = modPackage.replace('.', '/') + "/ModInfo.java"
        val file = outDir.get().file(path).asFile
        file.parentFile.mkdirs()
        val fields = values.entries.joinToString("\n") { (key, value) ->
            val literal = value.replace("\\", "\\\\").replace("\"", "\\\"")
            "  public static final String $key = \"$literal\";"
        }
        file.writeText(
            """
            |package $modPackage;
            |
            |/** Generated from gradle.properties by the generateModInfo task. Do not edit. */
            |final class ModInfo {
            |$fields
            |
            |  private ModInfo() {}
            |}
            |""".trimMargin()
        )
    }
}
sourceSets.main { java.srcDir(generateModInfo) }
repositories {
    mavenCentral()
    google() // androidx artifacts pulled in by OneConfig's Compose UI
    maven("https://repo.polyfrost.org/releases") { name = "Polyfrost" }
    // OneConfig's transitive runtime deps:
    maven("https://maven.terraformersmc.com/releases/") { name = "TerraformersMC" } // modmenu
    // net.hypixel:mod-api
    maven("https://repo.hypixel.net/repository/Hypixel/") { name = "Hypixel" }
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
    maven("https://maven.bawnorton.com/releases") { name = "Bawnorton" } // mixinsquared
    maven("https://jitpack.io") { name = "JitPack" }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:$loaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")

    // OneConfig is a standalone mod that players install themselves; never `include` it.
    // Its Gradle module metadata brings Fabric Language Kotlin, Compose and its API modules.
    implementation("org.polyfrost.oneconfig:$minecraftVersion-fabric:$oneConfigVersion")

    testImplementation(platform("org.junit:junit-bom:5.14.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
    withSourcesJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
}

// Same bytecode level as the Java side (Gradle rejects mismatched JVM targets).
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(javaVersion.toString())
    }
}

// fabric.mod.json (main and game test) and mixins.json are templates filled from gradle.properties;
// mixins.json ships as <mod_id>.mixins.json. Assets live in src/main/assets and ship under
// assets/<mod_id>/, so no file or folder name repeats the mod id.
val resourceProps = mapOf(
    "version" to version.toString(),
    "mod_id" to modId,
    "mod_name" to modName,
    "mod_package" to modPackage,
    "minecraft_version" to minecraftVersion,
    "loader_version" to loaderVersion,
    "oneconfig_version" to oneConfigVersion,
    "fabric_kotlin_version" to providers.gradleProperty("fabric_kotlin_version").get(),
    "java_version" to javaVersion,
)
fun CopySpec.fillModTemplates() {
    filesMatching("fabric.mod.json") { expand(resourceProps) }
    filesMatching("mixins.json") {
        expand(resourceProps)
        name = "$modId.mixins.json"
    }
}
tasks.withType<ProcessResources>().configureEach {
    inputs.properties(resourceProps)
    fillModTemplates()
}
tasks.processResources {
    from("src/main/assets") { into("assets/$modId") }
}
// The sources jar gets the same filled-in files and assets as the mod jar.
tasks.named<Jar>("sourcesJar") {
    inputs.properties(resourceProps)
    fillModTemplates()
    from("src/main/assets") { into("assets/$modId") }
}

// Java sources follow the Google Java Style Guide. `./gradlew format` (Spotless's spotlessApply)
// formats them, and `check` (so `build`) fails on unformatted Java. The Kotlin HUD follows Google's
// Android Kotlin style guide by hand; Spotless leaves it alone.
spotless {
    java {
        target("src/**/*.java")
        googleJavaFormat("2.0.0")
    }
}
tasks.register("format") {
    group = "formatting"
    description = "Formats the Java sources (Google Java Style). Same as spotlessApply."
    dependsOn("spotlessApply")
}

// Ship the license texts in both jars: the LGPL and the GPL it builds on.
for (taskName in listOf("jar", "sourcesJar")) {
    tasks.named<Jar>(taskName) {
        from(files("COPYING", "COPYING.LESSER")) { rename { "${it}_$archiveName" } }
    }
}

// Unit tests: the pure-Java tracker (core/) and layout math, plus replays of real recordings from
// rrDataDir above (ReplayTest skips itself when that folder is missing).
tasks.test {
    useJUnitPlatform()
    systemProperty("rr.data", rrDataDir.absolutePath)
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
        exceptionFormat = TestExceptionFormat.FULL
    }
}

// Client game test: a singleplayer scene with Restaurant Rush-style display entities and boss bar.
//   ./gradlew runClientGameTest                    (OpenGL)
//   ./gradlew runClientGameTest -Pbackend=vulkan   (Vulkan)
// Screenshots land in build/run/clientGameTest/screenshots/.
fabricApi {
    configureTests {
        createSourceSet = true
        modId = "$modId-gametest"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
        clearRunDirectory = false
    }
}

val gameTestBackend: String = providers.gradleProperty("backend").getOrElse("opengl")
tasks.named("runClientGameTest") {
    doFirst {
        layout.buildDirectory.dir("run/clientGameTest/screenshots").get().asFile.deleteRecursively()
    }
}

loom {
    runs {
        // `--graphicsBackend` forces the backend; Minecraft resets an options.txt preference of
        // "vulkan" back to default at startup, so the options file is not enough.
        matching { it.name == "clientGameTest" }.configureEach {
            programArguments.addAll("--graphicsBackend", gameTestBackend)
        }
    }
}
