import java.security.MessageDigest

plugins {
    java
}

group = "id.liarsbar"
version = "2.1.0"
description = "Liar's Bar: Grand Table v2.1.0 - Production Minigame Plugin for Purpur 1.21.11"

repositories {
    mavenCentral()
    maven("https://repo.purpurmc.org/snapshots")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    val purpurApi = "org.purpurmc.purpur:purpur-api:1.21.11-R0.1-SNAPSHOT"
    compileOnly(purpurApi)
    testImplementation(purpurApi)

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.register<Exec>("generateResourcePack") {
    group = "distribution"
    description = "Menghasilkan tekstur prosedural 128px bar noir, model 3D, dan overlay 1.20.1-26.3 via Python Pillow."
    workingDir = projectDir
    commandLine("python3", "tools/pack-gen/generate_pack.py")
}

tasks.register<Exec>("validateResourcePack") {
    group = "verification"
    description = "Memvalidasi JSON, referensi model/tekstur, overlay, dan integritas PNG pada LiarsBarPack."
    workingDir = projectDir
    commandLine("python3", "tools/pack-gen/validate_pack.py")
}

tasks.register<Zip>("packResourcePack") {
    group = "distribution"
    description = "Memaketkan folder LiarsBarPack menjadi ZIP Resource Pack (1.20.1-26.3) beserta file SHA-1."
    from(layout.projectDirectory.dir("LiarsBarPack")) {
        exclude("ASSET_GUIDE.md")
    }
    archiveFileName.set("LiarsBarPack-${project.version}.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))

    doLast {
        val zipFile = archiveFile.get().asFile
        val digest = MessageDigest.getInstance("SHA-1")
        val hash = digest.digest(zipFile.readBytes()).joinToString("") { "%02x".format(it) }
        File(zipFile.parentFile, "${zipFile.name}.sha1").writeText("$hash  ${zipFile.name}\n")
        logger.lifecycle("Resource Pack siap: ${zipFile.name} | SHA-1: $hash")
    }
}

tasks.register("releaseAll") {
    group = "distribution"
    description = "Menjalankan unit test, compile JAR LiarsBarMC-2.1.0, dan paket ZIP Resource Pack + SHA-1."
    dependsOn(tasks.test, tasks.jar, tasks.named("packResourcePack"))
}
