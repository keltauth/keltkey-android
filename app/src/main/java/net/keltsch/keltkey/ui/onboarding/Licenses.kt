package net.keltsch.keltkey.ui.onboarding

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
import net.keltsch.keltkey.R
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// The open-source licenses at the bottom of the Info page's KeltKey tab (setup-settings-info-tabs M27, T19, §7.1).
// The data is generated at build time (T17, T18) into res/raw and shown in English in every locale.

/** One shipped part (setup-settings-info-tabs M27): its name, its version if the generator provides one, and the names of its licenses. */
data class LicensedPart(val uniqueId: String, val name: String, val version: String?, val licenseNames: List<String>)

/** A license text (setup-settings-info-tabs M27), shown once however many parts name it. */
data class LicenseText(val name: String, val content: String)

/** The contents of one NOTICE file of a shipped part (setup-settings-info-tabs M27; Apache License 2.0 §4(d)). */
data class Notice(val partName: String, val version: String?, val content: String)

/** The parsed license data of the Info page (setup-settings-info-tabs T19): parts, license texts and notices, each sorted. */
data class LicenseInfo(val parts: List<LicensedPart>, val texts: List<LicenseText>, val notices: List<Notice>)

/**
 * Parses the generated `aboutlibraries.json` (setup-settings-info-tabs T17) and `third_party_notices.json` (T18)
 * by the rules of §7.1; throws JSONException on malformed input (a missing required field or a wrong type).
 */
fun parseLicenseInfo(aboutLibrariesJson: String, noticesJson: String): LicenseInfo {
    val root = JSONObject(aboutLibrariesJson)
    val libraries = root.getJSONArray("libraries")
    val licenses = root.getJSONObject("licenses")

    val usedLicenses = LinkedHashMap<String, LicenseText>()            // license id -> name and content
    val parts = (0 until libraries.length()).map { i ->
        val library = libraries.getJSONObject(i)
        val uniqueId = requiredString(library, "uniqueId")
        val ids = if (library.has("licenses") && !library.isNull("licenses")) library.getJSONArray("licenses") else JSONArray()
        val licenseNames = (0 until ids.length()).map { j ->
            val id = ids.get(j) as? String ?: throw JSONException("licenses[$j] of $uniqueId is not a string")
            val license = if (licenses.has(id) && !licenses.isNull(id)) licenses.getJSONObject(id) else null
            val name = license?.let { optionalString(it, "name") } ?: id
            license?.let { optionalString(it, "content") }?.let { usedLicenses.putIfAbsent(id, LicenseText(name, it)) }
            name
        }
        LicensedPart(
            uniqueId = uniqueId,
            name = optionalString(library, "name") ?: uniqueId,
            version = optionalString(library, "artifactVersion"),
            licenseNames = licenseNames,
        )
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, LicensedPart::name).thenBy(LicensedPart::uniqueId))

    val texts = usedLicenses.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, LicenseText::name))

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
 * Reads R.raw.keltkey_license, R.raw.aboutlibraries and R.raw.third_party_notices (UTF-8) and parses them
 * (setup-settings-info-tabs T19); never throws for unreadable or malformed data, which yields [LicensesState.Failed].
 */
fun loadLicenses(resources: Resources): LicensesState {
    fun read(id: Int) = resources.openRawResource(id).use { it.readBytes().toString(Charsets.UTF_8) }
    return try {
        val keltKeyLicense = read(R.raw.keltkey_license)
        LicensesState.Loaded(keltKeyLicense, parseLicenseInfo(read(R.raw.aboutlibraries), read(R.raw.third_party_notices)))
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
 * The expanded *Open-source licenses* section (setup-settings-info-tabs M27, T19, §7.1): "KeltKey · MIT License"
 * and one line per part with its licenses; then the license texts, KeltKey's first; then the notices, if any.
 * While loading or after a failure, only the KeltKey line.
 */
@Composable
fun LicensesContent(state: LicensesState) {
    val keltKeyEntry = stringResource(R.string.license_entry, stringResource(R.string.product_name), stringResource(R.string.mit_license))
    if (state !is LicensesState.Loaded) {
        Text(keltKeyEntry, style = MaterialTheme.typography.bodyMedium)
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(keltKeyEntry, style = MaterialTheme.typography.bodyMedium)
        state.info.parts.forEach { part ->
            var line = nameVersion(part.name, part.version)
            part.licenseNames.forEach { line = stringResource(R.string.license_entry, line, it) }
            Text(line, style = MaterialTheme.typography.bodyMedium)
        }
    }
    LicenseHeading(stringResource(R.string.info_license_texts_heading))
    LicenseTextBlock(keltKeyEntry, state.keltKeyLicense)
    state.info.texts.forEach { LicenseTextBlock(it.name, it.content) }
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
