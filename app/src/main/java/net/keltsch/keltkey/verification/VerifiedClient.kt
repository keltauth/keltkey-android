package net.keltsch.keltkey.verification

/** The result of caller verification. [rpId] is the ONLY rpId used after verification. */
class VerifiedClient(
    val rpId: String,
    val origin: String,
    val packageName: String,
    val clientDataJson: ByteArray,
    val clientDataHash: ByteArray,
    val isPrivileged: Boolean,
)
