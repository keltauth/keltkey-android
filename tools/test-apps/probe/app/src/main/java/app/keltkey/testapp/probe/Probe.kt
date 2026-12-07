package app.keltkey.testapp.probe

import android.content.ComponentName
import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.GetCredentialException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.SecureRandom

/**
 * The silent probe: `prepareGetCredential` with `allowedProviders` = KeltKey's provider service, read through
 * `hasCredentialResults`, which shows no system sheet. One request per rpId, with the *Origin* field's origin when
 * it is not empty.
 */
object Probe {
    private const val TAG = "KeltKeyProbe"

    /** KeltKey's provider service class; the package is the KeltKey build under test (dev ids vary). */
    const val PROVIDER_SERVICE = "app.keltkey.provider.KeltKeyCredentialProviderService"

    private val random = SecureRandom()
    private val _lines = MutableStateFlow<List<String>>(emptyList())

    /** The result lines of this process, newest last; the activity shows them, the log has them too. */
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    fun note(line: String) {
        Log.i(TAG, line)
        _lines.update { (it + line).takeLast(200) }
    }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also(random::nextBytes)

    /** The rpIds of the list field: one per line, trimmed, empty lines dropped. */
    fun rpIds(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * A sign-in request for [rpId] with `allowedProviders` = KeltKey; with [origin] (null or empty: none) set, the
     * probe counts as a browser (global-addresses-and-unlisted-origins T11).
     */
    fun request(keltkeyPackage: String, rpId: String, origin: String?): GetCredentialRequest {
        val json = """{"challenge":"${b64(randomBytes(32))}","rpId":"$rpId","userVerification":"required","timeout":60000}"""
        val option = GetPublicKeyCredentialOption(
            requestJson = json,
            allowedProviders = setOf(ComponentName(keltkeyPackage, PROVIDER_SERVICE)),
        )
        val builder = GetCredentialRequest.Builder().addCredentialOption(option)
        if (!origin.isNullOrEmpty()) builder.setOrigin(origin)
        return builder.build()
    }

    /**
     * Asks KeltKey whether it has a passkey for [rpId], with [origin] if not null or empty, and records
     * `rpId: hasCredentialResults=…`.
     */
    suspend fun ask(context: Context, keltkeyPackage: String, rpId: String, origin: String?) {
        val request = request(keltkeyPackage, rpId, origin)
        try {
            val response = CredentialManager.create(context).prepareGetCredential(request)
            note("$rpId: hasCredentialResults=${response.hasCredentialResults(PublicKeyCredential.TYPE_PUBLIC_KEY_CREDENTIAL)}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            note("$rpId: error ${e.type}: ${e.message}")
        } catch (e: Exception) {
            note("$rpId: error ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
