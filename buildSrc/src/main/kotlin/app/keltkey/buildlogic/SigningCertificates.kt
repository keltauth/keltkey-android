package app.keltkey.buildlogic

// The certificate list rules of app/build.gradle.kts (signed-build-policy M6; post-build-signing M4–M7, T1, T3, T4):
// one folder per effective app id under app/signing-certificates/, each holding only certificates.txt. Play Console
// format in the files, lowercase hex without colons in BuildConfig. Every folder is checked in every build; a broken
// one is a source error.
// JDK and Kotlin stdlib only: the app's unit tests compile this file too (app/build.gradle.kts, sourceSets "test").

/** A list folder or file is broken; the build fails with [message]. */
class CertificateListException(message: String) : Exception(message)

/**
 * One entry of app/signing-certificates/: its [name], whether it [isDirectory], the names of its [children] that do not
 * start with ".", and the text of its certificates.txt ([certificates], null if absent).
 */
class CertificateFolder(val name: String, val isDirectory: Boolean, val children: List<String>, val certificates: String?)

private val PLAY_CONSOLE_FINGERPRINT = Regex("^[0-9A-F]{2}(:[0-9A-F]{2}){31}$")
private const val ROOT = "app/signing-certificates"
const val CERTIFICATES_FILE = "certificates.txt"

/** The Play Console fingerprints of the file [path] with [text], in file order; throws on a malformed or repeated line. */
fun parseCertificateList(path: String, text: String): List<String> {
    val lines = LinkedHashMap<String, Int>()                                 // fingerprint → first line number
    text.lines().forEachIndexed { index, raw ->
        val line = raw.trim()
        val number = index + 1
        if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
        if (!PLAY_CONSOLE_FINGERPRINT.matches(line)) {
            throw CertificateListException(
                "$path line $number is not a SHA-256 fingerprint in Play Console format (AA:BB:…, 32 bytes).",
            )
        }
        lines[line]?.let { throw CertificateListException("$path line $number repeats line $it.") }
        lines[line] = number
    }
    return lines.keys.toList()
}

/**
 * Every folder validated (post-build-signing T4), sorted by name: folder name → its fingerprints. Throws the first
 * problem, in folder-name order; the overlap of `X/` and `X.dev/` (M6) is checked after every folder has been read.
 */
fun readCertificateFolders(entries: List<CertificateFolder>): Map<String, List<String>> {
    val lists = sortedMapOf<String, List<String>>()
    entries.sortedBy { it.name }.forEach { entry ->
        val name = entry.name
        if (!entry.isDirectory) {
            throw CertificateListException("$ROOT/$name must be a folder named after an app id, holding $CERTIFICATES_FILE.")
        }
        folderNameProblem(name)?.let { throw CertificateListException("$ROOT/$name is not named after an app id: $it") }
        val text = entry.certificates ?: throw CertificateListException("$ROOT/$name/$CERTIFICATES_FILE is missing.")
        entry.children.sorted().firstOrNull { it != CERTIFICATES_FILE }?.let { child ->
            val base = name.removeSuffix(".dev")
            throw CertificateListException(
                "$ROOT/$name holds $child; a list folder holds only $CERTIFICATES_FILE. The lists of $base.dev and " +
                    "$base are two folders (see FORKING.md).",
            )
        }
        lists[name] = parseCertificateList("$ROOT/$name/$CERTIFICATES_FILE", text)
    }
    lists.forEach { (name, release) ->
        val dev = lists["$name.dev"] ?: return@forEach
        release.firstOrNull { it in dev }?.let {
            throw CertificateListException(
                "$it is on both $ROOT/$name/$CERTIFICATES_FILE and $ROOT/$name.dev/$CERTIFICATES_FILE; a certificate " +
                    "belongs to one build type (signed-build-policy M6).",
            )
        }
    }
    return lists
}

/** The message of a missing folder for the dev build type of [applicationId], or null (post-build-signing T3). */
fun missingDevFolder(applicationId: String, folders: Map<String, List<String>>): String? =
    if ("$applicationId.dev" in folders) {
        null
    } else {
        "APPLICATION_ID is $applicationId, so this dev build is $applicationId.dev, but $ROOT/$applicationId.dev/ does " +
            "not exist. Create it with $CERTIFICATES_FILE (see FORKING.md)."
    }

/** The message of a missing folder for the release build type of [applicationId], or null (post-build-signing T3). */
fun missingReleaseFolder(applicationId: String, folders: Map<String, List<String>>): String? =
    if (applicationId in folders) {
        null
    } else {
        "APPLICATION_ID is $applicationId, but $ROOT/$applicationId/ does not exist. Create it with $CERTIFICATES_FILE " +
            "(see FORKING.md)."
    }

/** Lowercase hex without colons, comma-joined (signed-build-policy T3). */
fun normalised(list: List<String>): String = list.joinToString(",") { it.replace(":", "").lowercase() }
