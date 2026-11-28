package app.keltkey.keystore

/**
 * The TEE gate's rules (tee-hardware-gate M2, M3, M4, M8; T1, §3.1). Pure Kotlin without an `android.*`
 * import, so it is JVM-tested.
 */

/** The TEE gate (tee-hardware-gate M3, M4, M8, T1). */
enum class TeeGateState { OPEN, TESTING, CLOSED }

/** OPEN with the bypass file or once all four kinds passed in the TEE; CLOSED after a failure in this process; else TESTING. */
fun teeGateState(bypass: Boolean, passed: Set<KeyKind>, failed: Boolean): TeeGateState = when {
    bypass -> TeeGateState.OPEN
    passed.containsAll(KeyKind.entries) -> TeeGateState.OPEN
    failed -> TeeGateState.CLOSED
    else -> TeeGateState.TESTING
}

/** The kinds a TEE phase tests, in KeyKind order: every kind without a stored success (M2, T3). */
fun teeKindsToTest(passed: Set<KeyKind>): List<KeyKind> = KeyKind.entries.filter { it !in passed }
