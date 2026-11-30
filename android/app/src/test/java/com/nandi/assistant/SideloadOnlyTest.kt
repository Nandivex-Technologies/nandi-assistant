package com.nandi.assistant

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Guards the rule that Nandi is never published on Google Play. It is installed by hand and updated by its own updater,
 * so nothing that only works for Play installs (Play Integrity, Play review or update libraries, store links) may
 * come back, and the release workflow must not build or upload a Play bundle.
 */
class SideloadOnlyTest {

    private fun first(vararg paths: String): File = paths.map(::File).first { it.exists() }

    private val mainSources: List<File> by lazy {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun mentions(file: File, words: List<String>) = words.filter { it in file.readText().lowercase() }

    @Test fun noPlayLibrariesInTheBuild() {
        val banned = listOf("playintegrity", "appcheck", "play:review", "play:app-update", "play:feature-delivery", "play-services-safetynet")
        val files = listOf(first("build.gradle.kts", "app/build.gradle.kts"), first("../gradle/libs.versions.toml", "gradle/libs.versions.toml"))
        for (file in files) assertEquals("${file.name} must not use Play-only libraries", emptyList<String>(), mentions(file, banned))
    }

    @Test fun noStoreLinksOrPlayChecksInTheApp() {
        val banned = listOf("com.android.vending", "market://", "play.google.com", "playintegrity", "installsourceinfo", "getinstallersourcename")
        val hits = mainSources.filter { mentions(it, banned).isNotEmpty() }.map { it.name }
        assertEquals("the app must not look for or link to Google Play", emptyList<String>(), hits)
    }

    @Test fun theReleaseWorkflowDoesNotBuildOrUploadAPlayBundle() {
        val workflow = listOf(File("../../.github/workflows/release.yml"), File(".github/workflows/release.yml"), File("../.github/workflows/release.yml"))
            .firstOrNull { it.exists() } ?: return
        val banned = listOf("bundlerelease", "r0adkll/upload-google-play", "google-play", "play console")
        assertEquals(emptyList<String>(), mentions(workflow, banned))
    }
}
