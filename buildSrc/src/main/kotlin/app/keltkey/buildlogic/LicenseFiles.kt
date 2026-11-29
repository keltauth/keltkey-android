package app.keltkey.buildlogic

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

// The license-file logic of app/build.gradle.kts's CollectLicenseTexts (setup-settings-info-tabs M27, T18, T21).
// JDK and Kotlin stdlib only: the app's unit tests compile this file too (app/build.gradle.kts, sourceSets "test").

/** One file of an artifact: its path, `!/`-joined for a `.jar` inside an `.aar`, and its bytes. */
class ArchiveEntry(val path: String, val bytes: ByteArray)

/** The accepted files of one runtime artifact; [uniqueId] is "group:name". */
data class ArtifactFiles(val uniqueId: String, val version: String, val entries: List<ArchiveEntry>)

/**
 * The original license file [path] of the artifact [artifact] ("group:name:version") of the part [uniqueId], for
 * its license [licenseId]; [content] holds the file's bytes exactly (strict UTF-8).
 */
data class OriginalLicense(val uniqueId: String, val licenseId: String, val artifact: String, val path: String, val content: String)

/** A part's license file is missing or cannot be shown byte for byte; the build fails with [message]. */
class LicenseFileException(message: String) : Exception(message)

private val NOTICE_NAME = Regex("(?i)NOTICE(\\.(txt|md))?")
private val LICENSE_NAME = Regex("(?i)LICENSE([-._][^/]*)?")

/** A NOTICE file (Apache License 2.0 §4(d)): NOTICE, NOTICE.txt or NOTICE.md in any directory, any case. */
fun isNoticeFile(path: String): Boolean =
    !path.endsWith("/") && NOTICE_NAME.matches(path.substringAfterLast('/'))

/** A license file: LICENSE, or LICENSE followed by `-`, `.` or `_` and more (LICENSE.txt, LICENSE-MIT), in any directory, any case; no `.class`. */
fun isLicenseFile(path: String): Boolean {
    if (path.endsWith("/")) return false
    val name = path.substringAfterLast('/')
    return LICENSE_NAME.matches(name) && !name.endsWith(".class", ignoreCase = true)
}

/**
 * The entries of a `.jar`, of an `.aar` and of every `.jar` inside an `.aar` whose path [accept]s; null for any
 * other file. ZipException and IOException propagate, so an unreadable artifact fails the build.
 */
fun readArchiveEntries(file: File, accept: (String) -> Boolean): List<ArchiveEntry>? {
    val entries = mutableListOf<ArchiveEntry>()
    when (file.extension) {
        "jar" -> ZipFile(file).use { zip ->
            zip.entries().asSequence().filter { accept(it.name) }.forEach { entries += ArchiveEntry(it.name, zip.getInputStream(it).readBytes()) }
        }
        "aar" -> ZipFile(file).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                if (accept(entry.name)) entries += ArchiveEntry(entry.name, zip.getInputStream(entry).readBytes())
                if (!entry.isDirectory && entry.name.endsWith(".jar")) {
                    ZipInputStream(zip.getInputStream(entry)).use { nested ->
                        generateSequence { nested.nextEntry }.filter { accept(it.name) }
                            .forEach { entries += ArchiveEntry("${entry.name}!/${it.name}", nested.readBytes()) }
                    }
                }
            }
        }
        else -> return null
    }
    return entries
}

/**
 * A license whose text carries the copyright line of the single product it comes with (setup-settings-info-tabs
 * M27, T21): MIT and the BSD licenses. The view (Licenses.kt) applies the same rule; LicenseFilesTest keeps both in step.
 */
fun hasOwnCopyrightLine(licenseId: String): Boolean = licenseId == "MIT" || licenseId.startsWith("BSD-")

private const val MIT_GRANT = "permission is hereby granted, free of charge, to any person obtaining a copy"
private const val BSD_GRANT = "redistribution and use in source and binary forms, with or without modification, are permitted"

/** Whether [bytes] hold the text of [licenseId], recognised by its grant sentence across any line breaks; false for other licenses. */
fun isLicenseText(licenseId: String, bytes: ByteArray): Boolean {
    val grant = when {
        licenseId == "MIT" -> MIT_GRANT
        licenseId.startsWith("BSD-") -> BSD_GRANT
        else -> return false
    }
    val text = bytes.toString(Charsets.ISO_8859_1).replace(Regex("\\s+"), " ").lowercase()
    return grant in text
}

/**
 * The one part and license that needs no original file (setup-settings-info-tabs T21): camera-core's artifact
 * (checked for 1.6.2 and 1.7.0) contains only `META-INF/androidx/camera/camera-core/LICENSE.txt`, the Apache
 * License 2.0, and no license file of the libyuv code it includes. libyuv's text with its copyright line is the
 * checked-in `app/aboutlibraries/licenses/BSD-3-Clause.json`, shown as "libyuv (in Camera Core)"
 * (`COMPONENT_LICENSES` in Licenses.kt). The pair is neither required nor collected.
 */
val EXEMPT_FROM_ORIGINAL_FILE: Pair<String, String> = "androidx.camera:camera-core" to "BSD-3-Clause"

/**
 * The original license files of every part in [partLicenses] (uniqueId → its license ids) for each of its licenses
 * that [hasOwnCopyrightLine], except [EXEMPT_FROM_ORIGINAL_FILE], found in the part's [artifacts] (the artifact's
 * "group:name" as is or without `-android` or `-jvm`); sorted by uniqueId, licenseId, artifact and path. Throws
 * [LicenseFileException] when such a license has no file with its text, or when the file is not UTF-8: there is
 * no generic fallback.
 */
fun originalLicenses(partLicenses: Map<String, List<String>>, artifacts: List<ArtifactFiles>): List<OriginalLicense> {
    val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    val result = mutableListOf<OriginalLicense>()
    for ((part, ids) in partLicenses) {
        val own = artifacts.filter {
            it.uniqueId == part || it.uniqueId.removeSuffix("-android") == part || it.uniqueId.removeSuffix("-jvm") == part
        }
        for (id in ids.distinct()) {
            if (!hasOwnCopyrightLine(id) || part to id == EXEMPT_FROM_ORIGINAL_FILE) continue
            val found = own.flatMap { artifact ->
                val coordinate = "${artifact.uniqueId}:${artifact.version}"
                artifact.entries.filter { isLicenseFile(it.path) && isLicenseText(id, it.bytes) }.map { entry ->
                    val content = try {
                        decoder.reset().decode(ByteBuffer.wrap(entry.bytes)).toString()
                    } catch (e: CharacterCodingException) {
                        throw LicenseFileException(
                            "$part: $coordinate!/${entry.path} is the $id license file but not UTF-8 text; it cannot be shown byte for byte",
                        )
                    }
                    OriginalLicense(part, id, coordinate, entry.path, content)
                }
            }
            if (found.isEmpty()) {
                val searched = own.joinToString { "${it.uniqueId}:${it.version}" }.ifEmpty { "no runtime artifact" }
                throw LicenseFileException(
                    "$part names the license $id, but its artifact ($searched) has no license file with the $id text " +
                        "(LICENSE* in the .jar, the .aar and every .jar inside an .aar). $id carries the part's own " +
                        "copyright line, so its original file is required; there is no generic fallback.",
                )
            }
            result += found
        }
    }
    return result.sortedWith(compareBy({ it.uniqueId }, { it.licenseId }, { it.artifact }, { it.path }))
}
