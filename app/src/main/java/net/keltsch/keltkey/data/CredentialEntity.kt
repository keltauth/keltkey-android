package net.keltsch.keltkey.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import net.keltsch.keltkey.keystore.SecurityLevel

/**
 * Metadata of one passkey. The private key itself lives only in Android Keystore under
 * [keystoreAlias]. A plain class (not a data class) because it holds a ByteArray.
 */
@Entity(
    tableName = "credentials",
    indices = [
        Index(value = ["keystore_alias"], unique = true),
        Index(value = ["rp_id", "user_handle"]),
    ],
)
class CredentialEntity(
    /** Canonical base64url (no padding) of the raw credential ID. */
    @PrimaryKey @ColumnInfo(name = "credential_id") val credentialId: String,
    @ColumnInfo(name = "keystore_alias") val keystoreAlias: String,
    @ColumnInfo(name = "rp_id") val rpId: String,
    @ColumnInfo(name = "rp_name") val rpName: String,
    @ColumnInfo(name = "user_handle") val userHandle: ByteArray,
    @ColumnInfo(name = "user_name") val userName: String,
    @ColumnInfo(name = "user_display_name") val userDisplayName: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long?,
    @ColumnInfo(name = "sign_count") val signCount: Long,
    @ColumnInfo(name = "security_level") val securityLevel: SecurityLevel,
    @ColumnInfo(name = "aaguid") val aaguid: String,
    /** Attestation tag computed at registration (design §8.1). */
    @ColumnInfo(name = "attestation") val attestation: AttestationTag,
    /**
     * The site label shown as the header's top line (favicon-display-name D1). Set at registration
     * to normalizedName(rpId, rpName) (D2); changed only by the detail screen's editor (D8).
     * Not WebAuthn's user.displayName, which is [userDisplayName].
     */
    @ColumnInfo(name = "display_name") val displayName: String,
    /** Site favicon as PNG bytes, at most 128×128 px (D12); null = none, show the KeltKey chip. */
    @ColumnInfo(name = "icon") val icon: ByteArray?,
    /** Epoch millis when the passkey was moved to the trash (passkey-trash M1); null = not in the trash. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)
