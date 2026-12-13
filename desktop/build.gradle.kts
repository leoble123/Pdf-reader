import java.util.zip.ZipFile
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(21)
}

// Lumen for PC shares the platform-free parts of the Android app (PDF engine, ink model, pen
// geometry, notebook paper, document parsers, syntax highlighter) straight from its sources.
sourceSets.main {
    kotlin.srcDir("../app/src/main/java")
    kotlin.include(
        "app/lumen/desktop/**",
        "app/lumen/reader/pdf/engine/**",
        "app/lumen/reader/pdf/Mark.kt",
        "app/lumen/reader/core/PenGeometry.kt",
        "app/lumen/reader/core/FileKind.kt",
        "app/lumen/reader/notebook/PaperPdf.kt",
        "app/lumen/reader/text/Highlighter.kt",
        "app/lumen/reader/rich/Markdown.kt",
        "app/lumen/reader/rich/Inline.kt",
        "app/lumen/reader/rich/HtmlBlocks.kt",
        "app/lumen/reader/rich/OfficeParsers.kt",
        "app/lumen/reader/table/TableData.kt",
        "app/lumen/reader/table/TableWriter.kt",
        // Desktop replacements for Android-only files live under src/main/kotlin with the same names.
        "app/lumen/reader/rich/RichDoc.kt",
        "app/lumen/reader/rich/Archive.kt"
    )
    kotlin.exclude { it.file.path.contains("/app/src/main/java/app/lumen/reader/rich/RichDoc.kt") || it.file.path.contains("/app/src/main/java/app/lumen/reader/rich/Archive.kt") }
}

// Which native Skia builds to bundle: all of them for the portable release, or just this machine's.
val targets = (findProperty("lumenTargets") as String?)?.split(',') ?: listOf("current")

dependencies {
    for (t in targets) when (t) {
        "windows" -> implementation(compose.desktop.windows_x64)
        "linux" -> implementation(compose.desktop.linux_x64)
        "mac" -> { implementation(compose.desktop.macos_arm64); implementation(compose.desktop.macos_x64) }
        else -> implementation(compose.desktop.currentOs)
    }
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.pdfbox)
    implementation(libs.org.json)
    implementation(libs.kxml2)
    implementation(libs.kotlinx.coroutines.swing)

    testImplementation(compose.desktop.uiTestJUnit4)
    testImplementation(compose.desktop.currentOs)
    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "app.lumen.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Dmg)
            packageName = "Lumen"
            packageVersion = "1.0.0"
            description = "Offline reader and editor for PDFs, notes and documents"
            vendor = "Lumen"
        }
    }
}

// One runnable jar for the portable build: ./gradlew :desktop:lumenJar -PlumenTargets=windows
val lumenJar by tasks.registering(Jar::class) {
    notCompatibleWithConfigurationCache("scans the runtime jars to prune unused icons")
    archiveFileName.set("lumen.jar")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    manifest { attributes("Main-Class" to "app.lumen.desktop.MainKt") }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/*.EC", "META-INF/versions/*/module-info.class", "module-info.class")

    // The extended icon set is ~90 MB of classes; keep only icons some class actually uses
    // (found by scanning every other class, Material's own components included).
    val iconClass = Regex("^(androidx/compose/material/icons/(?:automirrored/)?(?:filled|rounded|outlined|sharp|twotone)/[A-Za-z0-9_]+Kt)(\\$.*)?\\.class$")
    val iconRef = Regex("androidx/compose/material/icons/(?:automirrored/)?(?:filled|rounded|outlined|sharp|twotone)/[A-Za-z0-9_]+Kt")
    val used = HashSet<String>()
    doFirst {
        fun scan(bytes: ByteArray) = iconRef.findAll(String(bytes, Charsets.ISO_8859_1)).forEach { used += it.value }
        sourceSets.main.get().output.classesDirs.forEach { dir -> dir.walk().filter { it.extension == "class" }.forEach { scan(it.readBytes()) } }
        configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") && !it.name.startsWith("material-icons-extended") }.forEach { jar ->
            ZipFile(jar).use { z ->
                z.entries().asSequence().filter { it.name.endsWith(".class") && iconClass.find(it.name) == null }.forEach { e -> scan(z.getInputStream(e).readBytes()) }
            }
        }
    }
    eachFile {
        val m = iconClass.find(path)
        if (m != null && m.groupValues[1] !in used) exclude()
    }
}
