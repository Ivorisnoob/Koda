// A plain JVM build, so the benchmark runs anywhere with a JDK: no Android SDK, no device.
// It compiles the app's own matching and parsing code from app/src/main, so what it measures
// is what the share sheet does, not a copy of it.
plugins {
    kotlin("jvm") version "2.2.20"
    application
}

repositories { mavenCentral() }

dependencies {
    // Android ships org.json; on the JVM it comes from Maven, as in the app's unit tests.
    implementation("org.json:json:20250107")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
}

sourceSets {
    main {
        kotlin {
            srcDir("../../app/src/main/java")
            include(
                "bench/**",
                "com/ivor/ivormusic/data/songlink/SongLinkSources.kt",
                "com/ivor/ivormusic/data/songlink/SongMatching.kt",
                "com/ivor/ivormusic/data/songlink/MusicBrainzLookup.kt",
            )
        }
    }
}

application {
    mainClass.set("bench.ShareLinkBenchKt")
}

tasks.named<JavaExec>("run") {
    workingDir = projectDir
    // Titles such as 夜に駆ける print as ???? on a console whose default charset isn't UTF-8.
    jvmArgs("-Dstdout.encoding=UTF-8", "-Dfile.encoding=UTF-8")
}
