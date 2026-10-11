package net.keltsch.keltkey.webauthn

/** An attestation statement (`fmt` + `attStmt`). */
sealed interface AttestationStatement {
    val fmt: String
    fun toCbor(): CborValue

    /** `none` attestation: empty statement. Used when the RP did not ask for attestation or android-key is unavailable. */
    object None : AttestationStatement {
        override val fmt = "none"
        override fun toCbor(): CborValue = CborValue.CborMap(emptyList())
    }

    /** `android-key` (WebAuthn L3 §8.4). [sig] = DER ECDSA over authData || clientDataHash; [x5c] leaf first. */
    class AndroidKey(val sig: ByteArray, val x5c: List<ByteArray>) : AttestationStatement {
        init {
            require(sig.isNotEmpty()) { "sig must not be empty" }
            require(x5c.isNotEmpty() && x5c.all { it.isNotEmpty() }) { "x5c must hold at least one certificate" }
        }

        override val fmt = "android-key"
        override fun toCbor(): CborValue = CborValue.CborMap(
            listOf(
                CborValue.TextString("alg") to CborValue.int(WebAuthn.COSE_ALG_ES256.toLong()),
                CborValue.TextString("sig") to CborValue.ByteString(sig),
                CborValue.TextString("x5c") to CborValue.CborArray(x5c.map { CborValue.ByteString(it) }),
            ),
        )
    }
}

object AttestationObject {
    /** Canonical `{"fmt": tstr, "attStmt": map, "authData": bstr}`. */
    fun build(authData: ByteArray, statement: AttestationStatement): ByteArray = Cbor.encode(
        CborValue.CborMap(
            listOf(
                CborValue.TextString("fmt") to CborValue.TextString(statement.fmt),
                CborValue.TextString("attStmt") to statement.toCbor(),
                CborValue.TextString("authData") to CborValue.ByteString(authData),
            ),
        ),
    )
}
