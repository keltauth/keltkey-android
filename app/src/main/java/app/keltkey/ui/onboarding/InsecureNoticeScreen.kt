package app.keltkey.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.keltkey.R

/**
 * The insecure build's notice (insecure-build M3, M23, M25, T7, §7.4): shown before every other screen at every
 * start of the process until [onContinue]. The whole screen between the system bars is the theme's error red; the
 * system bars keep the theme's colours. Back leaves the app without dismissing it.
 */
@Composable
fun InsecureNoticeScreen(onContinue: () -> Unit) {
    val productName = stringResource(R.string.product_name)
    val colors = MaterialTheme.colorScheme
    Scaffold { padding ->
        Surface(
            Modifier
                .fillMaxSize()
                .padding(padding),
            color = colors.error,
            contentColor = colors.onError,
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_no_encryption), contentDescription = null, Modifier.size(48.dp))
                Text(
                    stringResource(R.string.insecure_notice_heading),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(stringResource(R.string.insecure_notice, productName))
                Text(stringResource(R.string.insecure_notice_passkeys, productName))
                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.onError, contentColor = colors.error),
                ) {
                    Text(stringResource(R.string.insecure_notice_continue))
                }
            }
        }
    }
}
