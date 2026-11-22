package app.keltkey.ui

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier

/**
 * KeltKey's Snackbar host: Material's [SnackbarHost] with swipe-to-dismiss (network-on-request T19,
 * §3.4). A swipe dismisses the Snackbar, so its `showSnackbar` returns as on a time-out. Every
 * `Scaffold` with a Snackbar host uses it.
 */
@Composable
fun KeltKeySnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        key(data) {
            SwipeToDismissBox(rememberSwipeToDismissBoxState(), backgroundContent = {}, onDismiss = { data.dismiss() }) {
                Snackbar(data)
            }
        }
    }
}
