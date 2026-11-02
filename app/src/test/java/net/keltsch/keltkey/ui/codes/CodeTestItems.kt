package net.keltsch.keltkey.ui.codes

import net.keltsch.keltkey.data.TotpChannel
import net.keltsch.keltkey.data.TotpEntity
import net.keltsch.keltkey.keystore.SecurityLevel
import net.keltsch.keltkey.totp.TotpAlgorithm

internal const val UNNAMED_CODE = "Unnamed code"

/** A Codes list row built directly, as the passkey list tests build theirs. */
internal fun code(
    name: String,
    id: String = name,
    issuer: String = "",
    userName: String = "",
    domain: String? = null,
    createdAt: Long = 0L,
    deletedAt: Long? = null,
    hasKey: Boolean = true,
) = CodeItem(
    TotpEntity(
        id = id,
        keystoreAlias = "kt_${id}_tee",
        issuer = issuer,
        userName = userName,
        displayName = name,
        algorithm = TotpAlgorithm.SHA1,
        digits = 6,
        periodSeconds = 30,
        channel = TotpChannel.CAMERA,
        imported = false,
        securityLevel = SecurityLevel.TRUSTED_ENVIRONMENT,
        domain = domain,
        icon = null,
        createdAt = createdAt,
        lastUsedAt = null,
        deletedAt = deletedAt,
    ),
    hasKey = hasKey,
    icon = null,
)
