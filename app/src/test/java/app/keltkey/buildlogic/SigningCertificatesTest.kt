package app.keltkey.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * The certificate list rules of buildSrc's SigningCertificates.kt (signed-build-policy M6; post-build-signing M4–M7,
 * T3, T4): one folder per effective app id holding only certificates.txt, the line rules, the overlap of `X/` and
 * `X.dev/`, the missing-folder messages of both build types, and the BuildConfig form.
 */
class SigningCertificatesTest {

    private val a = "19:DB:C6:2D:88:8A:C7:A2:FE:DD:DF:D7:9B:5E:78:BC:89:79:03:E2:E6:C5:A8:4D:AB:2D:5D:44:7E:07:78:6A"
    private val b = "2A:56:D0:7E:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB"

    private fun folder(name: String, text: String?, vararg extra: String) =
        CertificateFolder(name, true, listOfNotNull(CERTIFICATES_FILE.takeIf { text != null }) + extra, text)

    private fun failure(vararg entries: CertificateFolder): String =
        assertThrows(CertificateListException::class.java) { readCertificateFolders(entries.toList()) }.message!!

    @Test
    fun validPairIsRead() {
        val lists = readCertificateFolders(
            listOf(folder("x.y.dev", "# comment\n\n  $a  \n$b\n"), folder("x.y", "# empty until the first upload\n")),
        )
        assertEquals(listOf("x.y", "x.y.dev"), lists.keys.toList())
        assertEquals(listOf(a, b), lists["x.y.dev"])
        assertEquals(emptyList<String>(), lists["x.y"])
    }

    @Test
    fun emptyListIsAccepted() {
        assertEquals(emptyList<String>(), readCertificateFolders(listOf(folder("x.y", "")))["x.y"])
    }

    @Test
    fun overlapOfReleaseAndDevFails() {
        assertEquals(
            "$a is on both app/signing-certificates/x.y/certificates.txt and " +
                "app/signing-certificates/x.y.dev/certificates.txt; a certificate belongs to one build type " +
                "(signed-build-policy M6).",
            failure(folder("x.y.dev", "$b\n$a\n"), folder("x.y", "$a\n")),
        )
    }

    @Test
    fun sameFingerprintInUnrelatedFoldersIsAccepted() {
        readCertificateFolders(listOf(folder("x.y.dev", a), folder("z.w.dev", a), folder("z.w", b)))
    }

    @Test
    fun plainFileFails() {
        assertEquals(
            "app/signing-certificates/x.y must be a folder named after an app id, holding certificates.txt.",
            failure(CertificateFolder("x.y", false, emptyList(), null)),
        )
    }

    @Test
    fun reservedOrMalformedFolderNameFails() {
        assertEquals(
            "app/signing-certificates/localhost.keltkey is not named after an app id: it $RESERVED_RULE",
            failure(folder("localhost.keltkey", "")),
        )
        assertEquals(
            "app/signing-certificates/keltkey is not named after an app id: $APP_ID_RULE",
            failure(folder("keltkey", "")),
        )
    }

    @Test
    fun folderWithoutCertificatesFails() {
        assertEquals("app/signing-certificates/x.y/certificates.txt is missing.", failure(folder("x.y", null)))
    }

    @Test
    fun strayFileFails() {
        assertEquals(
            "app/signing-certificates/x.y holds debug.txt; a list folder holds only certificates.txt. The lists of " +
                "x.y.dev and x.y are two folders (see FORKING.md).",
            failure(folder("x.y", "", "debug.txt")),
        )
        assertEquals(
            "app/signing-certificates/x.y.dev holds release.txt; a list folder holds only certificates.txt. The lists " +
                "of x.y.dev and x.y are two folders (see FORKING.md).",
            failure(folder("x.y.dev", "", "release.txt")),
        )
    }

    @Test
    fun malformedLineFails() {
        assertEquals(
            "app/signing-certificates/x.y/certificates.txt line 2 is not a SHA-256 fingerprint in Play Console format " +
                "(AA:BB:…, 32 bytes).",
            failure(folder("x.y", "# c\n${a.lowercase()}\n")),
        )
    }

    @Test
    fun repeatedLineFails() {
        assertEquals(
            "app/signing-certificates/x.y/certificates.txt line 4 repeats line 1.",
            failure(folder("x.y", "$a\n$b\n# c\n$a\n")),
        )
    }

    @Test
    fun missingFolders() {
        val lists = mapOf("x.y.dev" to listOf(a))
        assertNull(missingDevFolder("x.y", lists))
        assertEquals(
            "APPLICATION_ID is x.y, but app/signing-certificates/x.y/ does not exist. Create it with certificates.txt " +
                "(see FORKING.md).",
            missingReleaseFolder("x.y", lists),
        )
        val release = mapOf("x.y" to emptyList<String>())
        assertNull(missingReleaseFolder("x.y", release))
        assertEquals(
            "APPLICATION_ID is x.y, so this dev build is x.y.dev, but app/signing-certificates/x.y.dev/ does not " +
                "exist. Create it with certificates.txt (see FORKING.md).",
            missingDevFolder("x.y", release),
        )
    }

    @Test
    fun normalisedIsLowercaseHexCommaJoined() {
        assertEquals(
            "19dbc62d888ac7a2fedddfd79b5e78bc897903e2e6c5a84dab2d5d447e07786a," +
                "2a56d07e00112233445566778899aabbccddeeff00112233445566778899aabb",
            normalised(listOf(a, b)),
        )
        assertEquals("", normalised(emptyList()))
    }
}
