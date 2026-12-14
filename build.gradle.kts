import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    java
    id("com.gradleup.shadow") version "8.3.10"
}

group = "com.playcity"
version = "0.4.1"
val minecraftRange = "1.13-26.4"

val apiGroup: String by project
val apiArtifact: String by project
val apiVersion: String by project
val javaToolchainVersion: String by project
val javaRelease: String by project

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaToolchainVersion.toInt()))
    }
    withSourcesJar()
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

configurations.configureEach {
    if (isCanBeResolved) {
        attributes.attribute(
            TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE,
            javaToolchainVersion.toInt()
        )
    }
}

dependencies {
    implementation("org.bstats:bstats-bukkit:3.2.1")
    compileOnly("$apiGroup:$apiArtifact:$apiVersion")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("$apiGroup:$apiArtifact:$apiVersion")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaRelease.toInt())
    // Cross-compiling a modern Paper API to Java 8 otherwise emits hundreds of
    // annotation/classfile warnings that do not describe plugin defects.
    options.compilerArgs.add("-Xlint:all,-options,-classfile")
}

tasks.processResources {
    filteringCharset = "UTF-8"
    inputs.property("pluginVersion", project.version)
    inputs.property("minecraftRange", minecraftRange)
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
    filesMatching("languages/*.yml") {
        filter { line -> line.replace("{minecraftRange}", minecraftRange) }
    }
}

tasks.jar {
    dependsOn(tasks.shadowJar)
    enabled = false
}

tasks.shadowJar {
    archiveClassifier.set("")
    relocate("org.bstats", "com.playcity.simplelift.lib.bstats")
    archiveBaseName.set("SimpleLift")
    from("LICENSE", "THIRD_PARTY_NOTICES.md")
    manifest {
        attributes(
            "Implementation-Title" to project.name,
            "Implementation-Version" to project.version,
            "Built-Jdk-Spec" to javaRelease
        )
    }
}

tasks.named<Jar>("sourcesJar") {
    from("LICENSE", "THIRD_PARTY_NOTICES.md")
}

tasks.test {
    inputs.file(tasks.shadowJar.flatMap { it.archiveFile })
    systemProperty("simplelift.test.jar", tasks.shadowJar.get().archiveFile.get().asFile.absolutePath)
    useJUnitPlatform()
}
