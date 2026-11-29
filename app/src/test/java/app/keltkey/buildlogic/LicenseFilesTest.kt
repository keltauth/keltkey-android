package app.keltkey.buildlogic

import app.keltkey.ui.onboarding.COMPONENT_LICENSES
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import app.keltkey.ui.onboarding.hasOwnCopyrightLine as viewHasOwnCopyrightLine

/**
 * The license-file logic of CollectLicenseTexts (buildSrc, setup-settings-info-tabs M27, T18, T21): license and
 * NOTICE files are found in a `.jar`, an `.aar` and a `.jar` inside an `.aar` and read byte for byte; MIT and BSD
 * texts are recognised; a part naming MIT or a BSD license without its original file fails the build, except
 * exactly libyuv's BSD-3-Clause in camera-core; and the build and the view agree on which licenses count.
 */
class LicenseFilesTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun zipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun archive(name: String, vararg entries: Pair<String, ByteArray>): File =
        tmp.newFile(name).also { file -> FileOutputStream(file).use { it.write(zipBytes(*entries)) } }

    private fun artifact(uniqueId: String, vararg entries: Pair<String, ByteArray>) =
        ArtifactFiles(uniqueId, "1.0", entries.map { ArchiveEntry(it.first, it.second) })

    @Test
    fun `a license file comes back byte for byte`() {
        val bytes = "Product\r\nCopyright © 2004 The Authors\r\n\r\n$MIT_TEXT\n\n\n".toByteArray(Charsets.UTF_8)
        val jar = archive("x.jar", "META-INF/LICENSE.txt" to bytes, "a/B.class" to byteArrayOf(1))
        val entries = readArchiveEntries(jar, ::isLicenseFile)!!
        assertEquals(listOf("META-INF/LICENSE.txt"), entries.map { it.path })
        assertArrayEquals(bytes, entries.single().bytes)
        val original = originalLicenses(mapOf("g:x" to listOf("MIT")), listOf(ArtifactFiles("g:x", "1.0", entries))).single()
        assertArrayEquals(bytes, original.content.toByteArray(Charsets.UTF_8))
        assertEquals(OriginalLicense("g:x", "MIT", "g:x:1.0", "META-INF/LICENSE.txt", original.content), original)
    }

    @Test
    fun `files are found in an aar and in a jar inside it`() {
        val classes = zipBytes("META-INF/LICENSE.md" to "inner".toByteArray(), "META-INF/NOTICE" to "n".toByteArray())
        val aar = archive("x.aar", "LICENSE" to "outer".toByteArray(), "classes.jar" to classes, "res/values/values.xml" to byteArrayOf())
        val entries = readArchiveEntries(aar) { isLicenseFile(it) || isNoticeFile(it) }!!
        assertEquals(listOf("LICENSE", "classes.jar!/META-INF/LICENSE.md", "classes.jar!/META-INF/NOTICE"), entries.map { it.path })
        assertEquals("inner", entries[1].bytes.toString(Charsets.UTF_8))
    }

    @Test
    fun `another file type is skipped and a corrupt archive throws`() {
        assertNull(readArchiveEntries(tmp.newFile("x.pom"), ::isLicenseFile))
        val corrupt = tmp.newFile("bad.jar").also { it.writeText("not a zip") }
        assertThrows(IOException::class.java) { readArchiveEntries(corrupt, ::isLicenseFile) }
    }

    @Test
    fun `license file names`() {
        for (path in listOf("LICENSE", "license.txt", "META-INF/LICENSE.md", "LICENSE-MIT", "META-INF/androidx/camera/camera-core/LICENSE.txt", "classes.jar!/META-INF/LICENSE")) {
            assertTrue(path, isLicenseFile(path))
        }
        for (path in listOf("org/x/License.class", "META-INF/LICENSES/", "NOTICE", "LICENSES", "META-INF/LICENSE/")) {
            assertFalse(path, isLicenseFile(path))
        }
    }

    @Test
    fun `notice file names are as before`() {
        assertTrue(isNoticeFile("META-INF/NOTICE.md"))
        assertTrue(isNoticeFile("notice.txt"))
        assertFalse(isNoticeFile("NOTICES"))
        assertFalse(isNoticeFile("META-INF/NOTICE/"))
    }

    @Test
    fun `license texts are recognised by their grant sentence`() {
        val rewrapped = MIT_TEXT.replace(" ", "\n").toByteArray()
        assertTrue(isLicenseText("MIT", rewrapped))
        assertTrue(isLicenseText("BSD-3-Clause", BSD_TEXT.toByteArray()))
        assertTrue(isLicenseText("BSD-2-Clause", BSD_TEXT.toByteArray()))
        assertFalse(isLicenseText("MIT", APACHE_TEXT.toByteArray()))
        assertFalse(isLicenseText("BSD-3-Clause", APACHE_TEXT.toByteArray()))
        assertFalse(isLicenseText("MIT", BSD_TEXT.toByteArray()))
        assertFalse(isLicenseText("Apache-2.0", APACHE_TEXT.toByteArray()))
    }

    @Test
    fun `licenses with their own copyright line are MIT and the BSD licenses`() {
        for (id in listOf("MIT", "BSD-2-Clause", "BSD-3-Clause", "BSD-4-Clause")) assertTrue(id, hasOwnCopyrightLine(id))
        for (id in listOf("Apache-2.0", "EPL-2.0", "MPL-2.0")) assertFalse(id, hasOwnCopyrightLine(id))
    }

    @Test
    fun `a part naming MIT without its original file fails, naming the part and the license`() {
        val e = assertThrows(LicenseFileException::class.java) {
            originalLicenses(mapOf("g:x" to listOf("MIT")), listOf(artifact("g:x", "META-INF/LICENSE.txt" to APACHE_TEXT.toByteArray())))
        }
        assertTrue(e.message!!, "g:x" in e.message!! && "MIT" in e.message!! && "g:x:1.0" in e.message!!)
    }

    @Test
    fun `a part naming a BSD license without an artifact fails`() {
        val e = assertThrows(LicenseFileException::class.java) {
            originalLicenses(mapOf("g:y" to listOf("Apache-2.0", "BSD-2-Clause")), emptyList())
        }
        assertTrue(e.message!!, "g:y" in e.message!! && "BSD-2-Clause" in e.message!! && "no runtime artifact" in e.message!!)
    }

    @Test
    fun `only libyuv's BSD-3-Clause in camera-core is exempt`() {
        val cameraCore = artifact(
            "androidx.camera:camera-core",
            "META-INF/androidx/camera/camera-core/LICENSE.txt" to APACHE_TEXT.toByteArray(),
        )
        assertEquals(
            emptyList<OriginalLicense>(),
            originalLicenses(mapOf("androidx.camera:camera-core" to listOf("Apache-2.0", "BSD-3-Clause")), listOf(cameraCore)),
        )
        assertThrows(LicenseFileException::class.java) {
            originalLicenses(mapOf("androidx.camera:camera-core" to listOf("MIT")), listOf(cameraCore))
        }
        assertThrows(LicenseFileException::class.java) {
            originalLicenses(mapOf("g:other" to listOf("BSD-3-Clause")), listOf(artifact("g:other", "LICENSE" to APACHE_TEXT.toByteArray())))
        }
    }

    @Test
    fun `a Kotlin Multiplatform artifact belongs to its root part`() {
        val found = originalLicenses(mapOf("g:x" to listOf("MIT")), listOf(artifact("g:x-android", "LICENSE" to MIT_TEXT.toByteArray())))
        assertEquals(listOf(OriginalLicense("g:x", "MIT", "g:x-android:1.0", "LICENSE", MIT_TEXT)), found)
    }

    @Test
    fun `an original file that is not UTF-8 fails`() {
        val latin1 = "Copyright \u00a9 X\n$MIT_TEXT".toByteArray(Charsets.ISO_8859_1)
        val e = assertThrows(LicenseFileException::class.java) {
            originalLicenses(mapOf("g:x" to listOf("MIT")), listOf(artifact("g:x", "META-INF/LICENSE" to latin1)))
        }
        assertTrue(e.message!!, "g:x" in e.message!! && "META-INF/LICENSE" in e.message!!)
    }

    @Test
    fun `originals are sorted by part, license, artifact and path`() {
        val found = originalLicenses(
            mapOf("g:b" to listOf("MIT"), "g:a" to listOf("MIT", "BSD-3-Clause")),
            listOf(
                artifact("g:b", "META-INF/LICENSE" to MIT_TEXT.toByteArray(), "LICENSE" to MIT_TEXT.toByteArray()),
                artifact("g:a", "LICENSE" to "$MIT_TEXT\n$BSD_TEXT".toByteArray()),
            ),
        )
        assertEquals(
            listOf("g:a BSD-3-Clause LICENSE", "g:a MIT LICENSE", "g:b MIT LICENSE", "g:b MIT META-INF/LICENSE"),
            found.map { "${it.uniqueId} ${it.licenseId} ${it.path}" },
        )
    }

    @Test
    fun `the build and the view agree on which licenses count and on the exemption`() {
        for (id in listOf("MIT", "BSD-2-Clause", "BSD-3-Clause", "BSD-4-Clause", "Apache-2.0", "EPL-2.0", "AFL-3.0")) {
            assertEquals(id, hasOwnCopyrightLine(id), viewHasOwnCopyrightLine(id))
        }
        assertEquals(listOf(EXEMPT_FROM_ORIGINAL_FILE), COMPONENT_LICENSES.map { it.hostUniqueId to it.licenseId })
    }

    private companion object {
        const val MIT_TEXT = "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
            "associated documentation files (the \"Software\"), to deal in the Software without restriction."
        const val BSD_TEXT = "Redistribution and use in source and binary forms, with or without\nmodification, are permitted " +
            "provided that the following conditions are met:"
        const val APACHE_TEXT = "Apache License\nVersion 2.0, January 2004\nhttp://www.apache.org/licenses/\n\n" +
            "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION"
    }
}
