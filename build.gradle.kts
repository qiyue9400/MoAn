plugins {
    id("com.android.application") version "8.10.1" apply false
    id("org.jetbrains.kotlin.android") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.21" apply false
}

// Keep Gradle intermediate build outputs in a local ASCII directory when the project sits in a
// non-ASCII or cloud-synced path (avoids Windows JVM test ClassNotFoundException and cloud-sync locks).
val projectPathIsAscii = rootProject.projectDir.absolutePath.all { it.code < 128 }
if (!projectPathIsAscii && !project.hasProperty("useInTreeBuildDir")) {
    val externalBuildRoot = File(System.getProperty("java.io.tmpdir"), "moan_kaogong_gradle_build")
    rootProject.layout.buildDirectory.set(File(externalBuildRoot, "root"))
    subprojects {
        layout.buildDirectory.set(File(externalBuildRoot, name))
    }
}
