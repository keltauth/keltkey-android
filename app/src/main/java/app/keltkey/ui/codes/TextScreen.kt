package app.keltkey.ui.codes

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import app.keltkey.ui.KeltKeySnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.keltkey.R
import app.keltkey.data.TotpChannel
import app.keltkey.totp.Base32
import app.keltkey.totp.Base32Result
import app.keltkey.totp.DomainCheck
import app.keltkey.totp.EntryText
import app.keltkey.totp.OtpAuthUri
import app.keltkey.totp.TotpAlgorithm
import app.keltkey.totp.TotpSecret
import app.keltkey.totp.TotpSource

/**
 * The text screen (totp-codes §7.4, M35, R2.4): the typing form with the M25 message above it and
 * *Use camera instead* and *Use a picture instead* below it. The
 * errors appear under their fields when *Continue* is tapped, and an edit clears its field's error.
 * *Continue* checks every other field first and decodes the secret last, only when they are all valid;
 * a decoded secret that does not reach [onContinue] is zeroed here. The secret field is masked by
 * default; *Show* / *Hide* toggles it, and the toggle is not saved, so a rotation masks it again. The
 * secret's text lives in `AddCodeViewModel` ([secret]), never in saved state.
 */
@OptIn(ExperimentalMaterial3Api::class)                 // TopAppBar
@Composable
fun TextScreen(
    secret: String,
    onSecretChange: (String) -> Unit,
    busy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    /** A valid entry: [TotpSource] owns its secret from here on; the domain is a checked host or null. */
    onContinue: (TotpSource, String?) -> Unit,
    /** *Use camera instead*: always the camera screen (M35). */
    onUseCamera: () -> Unit,
    /** *Use a picture instead*: the photo picker (§7.1, T31); a cancelled picker leaves the form as it was. */
    onUsePicture: () -> Unit,
) {
    var issuer by rememberSaveable { mutableStateOf("") }
    var userName by rememberSaveable { mutableStateOf("") }
    var domain by rememberSaveable { mutableStateOf("") }
    var algorithm by rememberSaveable { mutableStateOf(TotpAlgorithm.SHA1) }
    var digits by rememberSaveable { mutableIntStateOf(OtpAuthUri.DEFAULT_DIGITS) }
    var period by rememberSaveable { mutableStateOf(OtpAuthUri.DEFAULT_PERIOD.toString()) }
    var secretError by rememberSaveable { mutableStateOf<Int?>(null) }
    var domainInvalid by rememberSaveable { mutableStateOf(false) }
    var periodInvalid by rememberSaveable { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }                 // masked again after a rotation

    val submit = submit@{
        val host = EntryText.domain(domain)
        val seconds = period.trim().toIntOrNull()
        domainInvalid = host == DomainCheck.Invalid
        periodInvalid = seconds == null || seconds !in OtpAuthUri.MIN_PERIOD..OtpAuthUri.MAX_PERIOD
        secretError = if (secret.isBlank()) R.string.secret_error_empty else null
        if (domainInvalid || periodInvalid || secretError != null || seconds == null) return@submit
        // The secret is decoded last, only when every other field is valid (§7.4).
        val bytes = when (val decoded = Base32.decode(secret)) {
            Base32Result.BadCharacter -> { secretError = R.string.secret_error_invalid; return@submit }
            Base32Result.BadLength -> { secretError = R.string.secret_error_length; return@submit }
            is Base32Result.Ok -> decoded.bytes
        }
        val key = TotpSecret(bytes, algorithm)
        var handed = false
        try {
            if (bytes.size !in OtpAuthUri.MIN_SECRET_BYTES..OtpAuthUri.MAX_SECRET_BYTES) {
                secretError = R.string.secret_error_length
                return@submit
            }
            val source = TotpSource(
                secret = key,
                issuer = EntryText.clean(issuer, EntryText.MAX_ISSUER),
                userName = EntryText.clean(userName, EntryText.MAX_USER_NAME),
                algorithm = algorithm,
                digits = digits,
                periodSeconds = seconds,
                channel = TotpChannel.TYPED,
            )
            handed = true
            onContinue(source, (host as? DomainCheck.Valid)?.host)
        } finally {
            if (!handed) key.destroy()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.text_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        snackbarHost = { KeltKeySnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // build-warnings M2, M19: kept deliberately. While masked, this field gives accessibility services only mask
            // characters; the secure text field of foundation 1.13.1 gives them the whole secret in both states.
            @Suppress("DEPRECATION")
            OutlinedTextField(
                value = secret,
                onValueChange = {
                    if (it != secret) secretError = null
                    onSecretChange(it)
                },
                label = { Text(stringResource(R.string.secret_label)) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { shown = !shown }) {
                        Text(stringResource(if (shown) R.string.secret_hide else R.string.secret_show))
                    }
                },
                isError = secretError != null,
                supportingText = errorText(secretError),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = issuer,
                onValueChange = { issuer = it },
                label = { Text(stringResource(R.string.issuer_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = userName,
                onValueChange = { userName = it },
                label = { Text(stringResource(R.string.username_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = domain,
                onValueChange = {
                    if (it != domain) domainInvalid = false
                    domain = it
                },
                label = { Text(stringResource(R.string.domain_optional_label)) },
                singleLine = true,
                isError = domainInvalid,
                supportingText = errorText(if (domainInvalid) R.string.domain_error_invalid else null),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.algorithm_label), style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val all = TotpAlgorithm.entries
                all.forEachIndexed { i, alg ->
                    SegmentedButton(
                        selected = alg == algorithm,
                        onClick = { algorithm = alg },
                        shape = SegmentedButtonDefaults.itemShape(i, all.size),
                    ) { Text(stringResource(alg.labelRes)) }
                }
            }
            Text(stringResource(R.string.digits_label), style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                DIGIT_CHOICES.forEachIndexed { i, n ->
                    SegmentedButton(
                        selected = n == digits,
                        onClick = { digits = n },
                        shape = SegmentedButtonDefaults.itemShape(i, DIGIT_CHOICES.size),
                    ) { Text(n.toString()) }
                }
            }
            OutlinedTextField(
                value = period,
                onValueChange = {
                    if (it != period) periodInvalid = false
                    period = it
                },
                label = { Text(stringResource(R.string.period_label)) },
                singleLine = true,
                isError = periodInvalid,
                supportingText = errorText(if (periodInvalid) R.string.period_error else null),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { submit() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.continue_add))
                }
            }
            OutlinedButton(onClick = onUseCamera, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.use_camera_instead))
            }
            OutlinedButton(onClick = onUsePicture, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.use_picture_instead))
            }
        }
    }
}

private val DIGIT_CHOICES = listOf(6, 7, 8)

private fun errorText(@StringRes text: Int?): (@Composable () -> Unit)? = text?.let { { Text(stringResource(it)) } }
