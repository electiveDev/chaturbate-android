package io.github.electivedev.chaturbateandroid

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseAssetsTest {

    @Test
    fun packagedMitLicenseMatchesRepositoryLicense() {
        assertEquals(
            normalize(repoFile("LICENSE").readText()),
            normalize(assetFile("LICENSE.txt").readText()),
        )
    }

    @Test
    fun packagedThirdPartyNoticesMatchRepositoryNotices() {
        assertEquals(
            normalize(repoFile("THIRD-PARTY-NOTICES.md").readText()),
            normalize(assetFile("THIRD-PARTY-NOTICES.md").readText()),
        )
    }

    @Test
    fun mitLicenseContainsCopyrightAndPermissionNotice() {
        val text = assetFile("LICENSE.txt").readText()
        assertTrue(text.contains("MIT License"))
        assertTrue(text.contains("Copyright (c) 2026 electiveDev and contributors"))
        assertTrue(text.contains("Permission is hereby granted"))
    }

    @Test
    fun thirdPartyNoticesContainApacheTextAndShippedComponents() {
        val text = assetFile("THIRD-PARTY-NOTICES.md").readText()
        assertTrue(text.contains("Apache License"))
        assertTrue(text.contains("Version 2.0"))
        assertTrue(text.contains("androidx.webkit"))
        assertTrue(text.contains("org.jetbrains.kotlin"))
        assertTrue(text.contains("kotlin-stdlib"))
        assertTrue(text.contains("Upstream NOTICE files"))
    }

    private fun assetFile(name: String): File = existingFile(
        "src/main/assets/licenses/$name",
        "app/src/main/assets/licenses/$name",
    )

    private fun repoFile(name: String): File = existingFile(
        name,
        "../$name",
    )

    private fun existingFile(vararg candidates: String): File {
        val workingDirectory = File(System.getProperty("user.dir") ?: ".")
        return candidates
            .map { File(workingDirectory, it) }
            .firstOrNull { it.isFile }
            ?: error("None of $candidates exists below $workingDirectory")
    }

    private fun normalize(text: String): String = text.replace("\r\n", "\n").trimEnd()
}
