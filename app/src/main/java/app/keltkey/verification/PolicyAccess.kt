package app.keltkey.verification

/** The developer values from `BuildConfig`, as the build injected them; either may be empty (signed-build-policy T17). */
data class Developer(val name: String, val email: String)

/** What the section *Privacy policy* shows (signed-build-policy M3, M4). */
sealed interface PolicyAccess {
    data class Policy(val developer: Developer) : PolicyAccess
    data class Stub(val reason: StubReason) : PolicyAccess
}

enum class StubReason { NO_LIST, NOT_LISTED, CHECK_FAILED }

/** [access] and, for the log, the 1-based list entries that matched, the list size and a failure (T6). */
class PolicyDecision(val access: PolicyAccess, val matched: List<Int>, val listed: Int, val error: Exception?)

private val DIGEST = Regex("[0-9a-f]{64}")

/** `POLICY_CERTIFICATES` (T3) as 32-byte digests; "" is the empty list. Throws IllegalArgumentException otherwise. */
fun parseCertificates(joined: String): List<ByteArray> {
    if (joined.isEmpty()) return emptyList()
    return joined.split(',').map { item ->
        require(DIGEST.matches(item)) { "POLICY_CERTIFICATES holds an item that is not 64 lowercase hex characters" }
        ByteArray(32) { item.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    }
}

/**
 * The policy or the stub (signed-build-policy M3, T6): the policy exactly when [isSignedBy] confirms at least one entry
 * of [certificates], whatever the [developer] values are (M9). Every entry is queried, so the log shows which ones
 * match. An [Exception] from parsing or from a query gives the stub (fail closed); an [Error] propagates.
 */
fun decidePolicyAccess(developer: Developer, certificates: String, isSignedBy: (ByteArray) -> Boolean): PolicyDecision {
    val digests = try {
        parseCertificates(certificates)
    } catch (e: Exception) {
        return PolicyDecision(PolicyAccess.Stub(StubReason.CHECK_FAILED), emptyList(), 0, e)
    }
    if (digests.isEmpty()) return PolicyDecision(PolicyAccess.Stub(StubReason.NO_LIST), emptyList(), 0, null)
    val matched = mutableListOf<Int>()
    var error: Exception? = null
    digests.forEachIndexed { index, digest ->
        try {
            if (isSignedBy(digest)) matched += index + 1
        } catch (e: Exception) {
            if (error == null) error = e
        }
    }
    error?.let { return PolicyDecision(PolicyAccess.Stub(StubReason.CHECK_FAILED), matched, digests.size, it) }
    val access = if (matched.isNotEmpty()) PolicyAccess.Policy(developer) else PolicyAccess.Stub(StubReason.NOT_LISTED)
    return PolicyDecision(access, matched, digests.size, null)
}
