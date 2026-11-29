package app.keltkey.ui.onboarding

import android.content.res.Resources
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.IOException
import app.keltkey.R
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// The open-source licenses at the bottom of the Info page's KeltKey tab (setup-settings-info-tabs M27, T19, T21, §7.1).
// The data is generated at build time (T17, T18) into res/raw and shown in English in every locale; the component
// labels of T21 are data here, also shown in English.

/** One shipped part (setup-settings-info-tabs M27): its name, its version if the generator provides one, and the names of its licenses. */
data class LicensedPart(val uniqueId: String, val name: String, val version: String?, val licenseNames: List<String>)

/**
 * A license text (setup-settings-info-tabs M27), shown once however many parts name it; [component] is the one
 * part it belongs to (T21): a component of [COMPONENT_LICENSES] or the part whose original license file it is,
 * null for a generic license.
 */
data class LicenseText(val name: String, val content: String, val component: String? = null)

/** A license that the generated part [hostUniqueId] names for a component it includes (setup-settings-info-tabs T21). */
data class ComponentLicense(val hostUniqueId: String, val licenseId: String, val uniqueId: String, val name: String)

/**
 * License ids whose text names no single product's copyright holder, so one text serves every part naming it
 * and is headed by its name alone (setup-settings-info-tabs T21).
 */
val GENERIC_LICENSE_IDS: Set<String> = setOf("Apache-2.0", "MPL-2.0")

/**
 * A license whose text carries the copyright line of the single product it comes with (setup-settings-info-tabs
 * M27, T21): MIT and the BSD licenses. Each such part shows its original license file, never the generic text. The
 * same rule as the build's (buildSrc/src/main/kotlin/app/keltkey/buildlogic/LicenseFiles.kt), kept in step by LicenseFilesTest.
 */
fun hasOwnCopyrightLine(licenseId: String): Boolean = licenseId == "MIT" || licenseId.startsWith("BSD-")

/**
 * The hand-written component labels (setup-settings-info-tabs T21): the generator credits libyuv's BSD 3-Clause
 * License to camera-core, which includes it. The label is license data, shown in English in every locale.
 */
val COMPONENT_LICENSES: List<ComponentLicense> = listOf(
    ComponentLicense("androidx.camera:camera-core", "BSD-3-Clause", "libyuv", "libyuv (in Camera Core)"),
)

/** The contents of one NOTICE file of a shipped part (setup-settings-info-tabs M27; Apache License 2.0 §4(d)). */
data class Notice(val partName: String, val version: String?, val content: String)

/** The parsed license data of the Info page (setup-settings-info-tabs T19): parts, license texts and notices, each sorted. */
data class LicenseInfo(val parts: List<LicensedPart>, val texts: List<LicenseText>, val notices: List<Notice>)

/**
 * Parses the generated `aboutlibraries.json` (setup-settings-info-tabs T17), `third_party_notices.json` (T18) and
 * `third_party_licenses.json` (the original license files, T18) by the rules of §7.1 and applies [components] (T21).
 * A license with its own copyright line ([hasOwnCopyrightLine]) shows each original file of a part, headed by that
 * part, and never its generic text, unless [components] moves it to a component. Throws JSONException on malformed
 * input (a missing required field or a wrong type).
 */
fun parseLicenseInfo(
    aboutLibrariesJson: String,
    noticesJson: String,
    originalsJson: String,
    components: List<ComponentLicense> = COMPONENT_LICENSES,
): LicenseInfo {
    val root = JSONObject(aboutLibrariesJson)
    val libraries = root.getJSONArray("libraries")
    val licenses = root.getJSONObject("licenses")

    val originalArray = JSONObject(originalsJson).getJSONArray("licenses")
    val originals = LinkedHashMap<Pair<String, String>, LinkedHashSet<String>>()   // (uniqueId, license id) -> contents
    for (i in 0 until originalArray.length()) {
        val original = originalArray.getJSONObject(i)
        val key = requiredString(original, "uniqueId") to requiredString(original, "licenseId")
        originals.getOrPut(key) { LinkedHashSet() } += requiredString(original, "content")
    }

    val usedLicenses = LinkedHashMap<Triple<String, String?, String>, LicenseText>()   // (license id, component, text) -> text
    fun register(id: String, text: LicenseText) {
        usedLicenses.putIfAbsent(Triple(id, text.component, text.content), text)
    }
    fun license(id: String) = if (licenses.has(id) && !licenses.isNull(id)) licenses.getJSONObject(id) else null
    fun licenseName(id: String): String = license(id)?.let { optionalString(it, "name") } ?: id
    // The stored text of a generic license, or of a license moved to its component (whose stored text is its own).
    fun storedText(id: String, component: String?): String {
        val name = licenseName(id)
        license(id)?.let { optionalString(it, "content") }?.let { register(id, LicenseText(name, it, component)) }
        return name
    }

    val parts = (0 until libraries.length()).flatMap { i ->
        val library = libraries.getJSONObject(i)
        val uniqueId = requiredString(library, "uniqueId")
        val ids = if (library.has("licenses") && !library.isNull("licenses")) library.getJSONArray("licenses") else JSONArray()
        val licenseIds = (0 until ids.length()).map { j ->
            ids.get(j) as? String ?: throw JSONException("licenses[$j] of $uniqueId is not a string")
        }
        // A license the host names for a component it includes moves to a part of its own (T21).
        val moved = components.filter { it.hostUniqueId == uniqueId && it.licenseId in licenseIds }
        val movedIds = moved.map(ComponentLicense::licenseId).toSet()
        val hostName = optionalString(library, "name") ?: uniqueId
        val host = LicensedPart(
            uniqueId = uniqueId,
            name = hostName,
            version = optionalString(library, "artifactVersion"),
            licenseNames = licenseIds.filterNot { it in movedIds }.map { id ->
                val own = originals[uniqueId to id]
                when {
                    own != null -> licenseName(id).also { name -> own.forEach { register(id, LicenseText(name, it, hostName)) } }
                    hasOwnCopyrightLine(id) -> licenseName(id)     // never the generic text; the build requires the original
                    else -> storedText(id, null)
                }
            },
        )
        listOf(host) + moved.map { LicensedPart(it.uniqueId, it.name, null, listOf(storedText(it.licenseId, it.name))) }
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, LicensedPart::name).thenBy(LicensedPart::uniqueId))

    // Generic licenses first, by name; then all others, by name and component (T21).
    val texts = usedLicenses.entries
        .sortedWith(
            compareBy<Map.Entry<Triple<String, String?, String>, LicenseText>> { it.key.first !in GENERIC_LICENSE_IDS }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.value.name }
                .thenBy { it.value.component },
        )
        .map { it.value }

    val partsById = parts.associateBy(LicensedPart::uniqueId)
    val noticeArray = JSONObject(noticesJson).getJSONArray("notices")
    val seen = HashSet<Pair<String, String>>()
    val notices = (0 until noticeArray.length()).mapNotNull { i ->
        val notice = noticeArray.getJSONObject(i)
        val uniqueId = requiredString(notice, "uniqueId")
        val content = requiredString(notice, "content")
        val version = optionalString(notice, "version")
        if (content.isBlank() || !seen.add(uniqueId to content)) return@mapNotNull null
        // The plugin reports Kotlin Multiplatform artifacts under their root coordinate (§9.3).
        val part = partsById[uniqueId] ?: partsById[uniqueId.removeSuffix("-android")] ?: partsById[uniqueId.removeSuffix("-jvm")]
        uniqueId to Notice(part?.name ?: uniqueId, version, content)
    }.sortedWith(compareBy<Pair<String, Notice>, String>(String.CASE_INSENSITIVE_ORDER) { it.second.partName }.thenBy { it.first })
        .map { it.second }

    return LicenseInfo(parts, texts, notices)
}

/** A required string field; a missing field or another type throws JSONException. */
private fun requiredString(obj: JSONObject, key: String): String =
    obj.get(key) as? String ?: throw JSONException("$key is not a string")

/** An optional string field: missing, null or blank is null; another type throws JSONException. */
private fun optionalString(obj: JSONObject, key: String): String? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val value = obj.get(key) as? String ?: throw JSONException("$key is not a string")
    return value.takeIf(String::isNotBlank)
}

/** The license section's data while the Info page is shown (setup-settings-info-tabs T19). */
sealed interface LicensesState {
    data object Loading : LicensesState
    data class Loaded(val keltKeyLicense: String, val info: LicenseInfo) : LicensesState
    data object Failed : LicensesState
}

/**
 * Reads R.raw.keltkey_license, R.raw.aboutlibraries, R.raw.third_party_notices and R.raw.third_party_licenses
 * (UTF-8) and parses them (setup-settings-info-tabs T19); never throws for unreadable or malformed data, which
 * yields [LicensesState.Failed].
 */
fun loadLicenses(resources: Resources): LicensesState {
    fun read(id: Int) = resources.openRawResource(id).use { it.readBytes().toString(Charsets.UTF_8) }
    return try {
        val keltKeyLicense = read(R.raw.keltkey_license)
        val info = parseLicenseInfo(read(R.raw.aboutlibraries), read(R.raw.third_party_notices), read(R.raw.third_party_licenses))
        LicensesState.Loaded(keltKeyLicense, info)
    } catch (e: Resources.NotFoundException) {
        failed(e)
    } catch (e: IOException) {
        failed(e)
    } catch (e: JSONException) {
        failed(e)
    }
}

private fun failed(e: Exception): LicensesState {
    Log.e(TAG, "Info: cannot read the open-source licenses (${e.javaClass.simpleName})", e)
    return LicensesState.Failed
}

private const val TAG = "KeltKey"

/**
 * The expanded *Open-source licenses* section (setup-settings-info-tabs M27, T19, T21, §7.1): directly below the
 * header the license texts in full, "MIT License · KeltKey" first, then each of `texts`, headed by its name or
 * "‹license name› · ‹component›" (a component's text, or a part's original license file of an MIT or BSD license); then *Included components* with one line per part (no KeltKey line); then the
 * notices, if any. While loading or after a failure, only "MIT License · KeltKey".
 */
@Composable
fun LicensesContent(state: LicensesState) {
    val keltKeyHeading = stringResource(R.string.license_entry, stringResource(R.string.mit_license), stringResource(R.string.product_name))
    if (state !is LicensesState.Loaded) {
        Text(keltKeyHeading, style = MaterialTheme.typography.bodyMedium)
        return
    }
    LicenseTextBlock(keltKeyHeading, state.keltKeyLicense)
    state.info.texts.forEach { text ->
        val heading = text.component?.let { stringResource(R.string.license_entry, text.name, it) } ?: text.name
        LicenseTextBlock(heading, text.content)
    }
    LicenseHeading(stringResource(R.string.info_components_heading))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.info.parts.forEach { part ->
            var line = nameVersion(part.name, part.version)
            part.licenseNames.forEach { line = stringResource(R.string.license_entry, line, it) }
            Text(line, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (state.info.notices.isNotEmpty()) {
        LicenseHeading(stringResource(R.string.info_notices_heading))
        state.info.notices.forEach { LicenseTextBlock(nameVersion(it.partName, it.version), it.content) }
    }
}

@Composable
private fun nameVersion(name: String, version: String?): String =
    if (version == null) name else stringResource(R.string.license_name_version, name, version)

@Composable
private fun LicenseHeading(title: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun LicenseTextBlock(title: String, content: String) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
    Text(content.trim { it == '\n' || it == '\r' }, style = MaterialTheme.typography.bodySmall)
}
