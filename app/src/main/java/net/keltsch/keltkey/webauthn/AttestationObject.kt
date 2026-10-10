package net.keltsch.keltkey.webauthn

/** An attestation statement (`fmt` + `attStmt`). */
sealed interface AttestationStatement {
    val fmt: String
    fun toCbor(): CborValue

    /** `none` attestation: empty statement. The only format in Goal 1. */
    object None : AttestationStatement {
        override val fmt = "none"
        override fun toCbor(): CborValue = CborValue.CborMap(emptyList())
    }

    // EXTENSION POINT (android-key): add
    //   data class AndroidKey(val sig: ByteArray, val x5c: List<ByteArray>) : AttestationStatement
    //   with fmt "android-key" and attStmt {"alg": -7, "sig": sig, "x5c": [leaf, ..., root]}
    //   (x5c as CborArray of ByteString). See design §11.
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
