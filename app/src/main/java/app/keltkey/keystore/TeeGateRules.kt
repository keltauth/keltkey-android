package app.keltkey.keystore

/**
 * The TEE gate's rules (tee-hardware-gate M2, M3, M4; T1, §3.1; insecure-build M1, M3, T6). Pure Kotlin without an `android.*`
 * import, so it is JVM-tested.
 */

/** The TEE gate (tee-hardware-gate M3, M4, T1). */
enum class TeeGateState { OPEN, TESTING, CLOSED }

/**
 * OPEN in the insecure build or once all four kinds passed in the TEE; CLOSED after a failure in this process; else
 * TESTING (tee-hardware-gate M3, M4; insecure-build M1, M3).
 */
fun teeGateState(insecure: Boolean, passed: Set<KeyKind>, failed: Boolean): TeeGateState = when {
    insecure -> TeeGateState.OPEN
    passed.containsAll(KeyKind.entries) -> TeeGateState.OPEN
    failed -> TeeGateState.CLOSED
    else -> TeeGateState.TESTING
}

/** The kinds a TEE phase tests, in KeyKind order: every kind without a stored success (M2, T3). */
fun teeKindsToTest(passed: Set<KeyKind>): List<KeyKind> = KeyKind.entries.filter { it !in passed }
