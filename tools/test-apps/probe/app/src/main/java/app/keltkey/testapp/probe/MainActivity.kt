package app.keltkey.testapp.probe

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The probe test app (app-check-on-use §15.1): KeltKey's package, a list of rpIds, the requests one after another, as
 * a burst, after 15 s, and a create request with `excludeCredentials`. Not named by any site's `assetlinks.json`.
 * An *Origin* field sets the origin of every request, so the probe counts as a browser not on KeltKey's list, and
 * *Sign in with the sheet* sends a `getCredential` request (global-addresses-and-unlisted-origins T11).
 */
class MainActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs by lazy { getSharedPreferences("probe", MODE_PRIVATE) }

    private lateinit var keltkey: EditText
    private lateinit var rpIds: EditText
    private lateinit var originField: EditText
    private lateinit var createRpId: EditText
    private lateinit var credentialId: EditText
    private lateinit var results: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        fun field(hint: String, value: String, multiLine: Boolean = false) = EditText(this).apply {
            this.hint = hint
            setText(value)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                (if (multiLine) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
            column.addView(this, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        fun button(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label
            setOnClickListener { save(); onClick() }
            column.addView(this, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        keltkey = field("KeltKey package (Settings › Apps › KeltKey Dev › App details)", prefs.getString("keltkey", "").orEmpty())
        rpIds = field("rpIds, one per line", prefs.getString("rp_ids", "").orEmpty(), multiLine = true)
        originField = field("Origin, for example https://example.org; empty: none", prefs.getString("origin", "").orEmpty())
        button("One after another") {
            scope.launch { for (rpId in list()) Probe.ask(this@MainActivity, pkg(), rpId, origin()) }
        }
        button("Burst") {
            // All requests at once, within one second.
            for (rpId in list()) scope.launch { Probe.ask(this@MainActivity, pkg(), rpId, origin()) }
        }
        button("After 15 s") { DelayedProbeService.start(this, pkg(), list(), origin()) }
        button("Sign in with the sheet") { list().firstOrNull()?.let { rpId -> scope.launch { signIn(rpId) } } }
        createRpId = field("Create: rpId", prefs.getString("create_rp_id", "").orEmpty())
        credentialId = field("Create: excludeCredentials id (base64url)", prefs.getString("credential_id", "").orEmpty())
        button("Create with excludeCredentials") { scope.launch { create() } }
        results = TextView(this).apply { setTextIsSelectable(true) }
        column.addView(results, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(ScrollView(this).apply { addView(column) })
        scope.launch { Probe.lines.collectLatest { results.text = it.joinToString("\n") } }
    }

    private fun pkg() = keltkey.text.toString().trim()

    private fun list() = Probe.rpIds(rpIds.text.toString())

    /** The *Origin* field, trimmed; null when empty. Not validated: Android or KeltKey decides what it means. */
    private fun origin(): String? = originField.text.toString().trim().ifEmpty { null }

    private fun save() {
        prefs.edit()
            .putString("keltkey", pkg())
            .putString("rp_ids", rpIds.text.toString())
            .putString("origin", originField.text.toString().trim())
            .putString("create_rp_id", createRpId.text.toString().trim())
            .putString("credential_id", credentialId.text.toString().trim())
            .apply()
    }

    /** A sign-in through `getCredential`: Android shows the system sheet only when KeltKey offers an entry. */
    private suspend fun signIn(rpId: String) {
        try {
            CredentialManager.create(this).getCredential(this, Probe.request(pkg(), rpId, origin()))
            Probe.note("sign-in $rpId: ok")
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            Probe.note("sign-in $rpId: error ${e.type}: ${e.message}")
        }
    }

    /**
     * A create request with a generated user whose `excludeCredentials` names [credentialId], or has none when the
     * field is empty; with the *Origin* field's origin when it is not empty.
     */
    private suspend fun create() {
        val rpId = createRpId.text.toString().trim()
        val excluded = credentialId.text.toString().trim()
        val exclude = if (excluded.isEmpty()) "" else """"excludeCredentials":[{"type":"public-key","id":"$excluded"}],"""
        val json = """{"rp":{"id":"$rpId","name":"$rpId"},""" +
            """"user":{"id":"${Probe.b64(Probe.randomBytes(16))}","name":"probe-${System.currentTimeMillis()}","displayName":"Probe"},""" +
            """"challenge":"${Probe.b64(Probe.randomBytes(32))}","pubKeyCredParams":[{"type":"public-key","alg":-7}],""" +
            exclude +
            """"authenticatorSelection":{"residentKey":"required","userVerification":"required"},"timeout":60000}"""
        val request = CreatePublicKeyCredentialRequest(
            json, clientDataHash = null, preferImmediatelyAvailableCredentials = false, origin = origin(),
        )
        try {
            CredentialManager.create(this).createCredential(this, request)
            Probe.note("create $rpId: ok")
        } catch (e: CancellationException) {
            throw e
        } catch (e: CreateCredentialException) {
            Probe.note("create $rpId: error ${e.type}: ${e.message}")
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
