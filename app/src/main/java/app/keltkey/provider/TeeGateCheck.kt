package app.keltkey.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.keystore.TeeGate
import app.keltkey.keystore.TeeGateState

/** tee-hardware-gate M5, T9: waits for a decided TEE gate; throws TeeUnavailable while it is closed. */
suspend fun requireTeeGate(gate: TeeGate) {
    val state = withContext(Dispatchers.IO) { gate.awaitDecided(gate.bypassed()) }
    if (state == TeeGateState.CLOSED) throw AuthenticatorException(Reason.TeeUnavailable, "TEE gate closed")
}
