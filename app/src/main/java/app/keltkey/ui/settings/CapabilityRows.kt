package app.keltkey.ui.settings

import app.keltkey.keystore.StrongBoxState

/** What a row of Hardware capabilities shows (strongbox-self-test M10; insecure-build M6, T10). */
enum class CapabilityShown { STRONGBOX, TEE, SOFTWARE, TESTING, UNKNOWN }

/**
 * The row of a kind with StrongBox [state]: StrongBox, else the TEE, or "Software" when Keystore put this process's
 * TEE test key of that kind into software ([inSoftware], only possible in the insecure build, where the TEE gate
 * stays open); while the state is unknown, testing or unknown. Pure.
 */
fun capabilityShown(state: StrongBoxState, inSoftware: Boolean, probeRunning: Boolean): CapabilityShown = when (state) {
    StrongBoxState.SUPPORTED -> CapabilityShown.STRONGBOX
    StrongBoxState.NOT_SUPPORTED -> if (inSoftware) CapabilityShown.SOFTWARE else CapabilityShown.TEE
    StrongBoxState.UNKNOWN -> if (probeRunning) CapabilityShown.TESTING else CapabilityShown.UNKNOWN
}
