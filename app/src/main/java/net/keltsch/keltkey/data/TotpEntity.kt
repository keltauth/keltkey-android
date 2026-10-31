package net.keltsch.keltkey.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import net.keltsch.keltkey.keystore.SecurityLevel
import net.keltsch.keltkey.totp.TotpAlgorithm

/** How a TOTP entry was added (totp-codes M3); always shown as a tag. Stored by name. */
enum class TotpOrigin { QR, TYPED, IMPORTED }

/**
 * Metadata of one TOTP entry (totp-codes §4.1, T3). The secret itself lives only as an HMAC key in
 * Android Keystore under [keystoreAlias]; it is never stored here. A plain class (not a data
 * class) because it holds a ByteArray, as [CredentialEntity].
 */
@Entity(tableName = "totp_entries", indices = [Index(value = ["keystore_alias"], unique = true)])
class TotpEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,                    // 16 random bytes, base64url without padding
    @ColumnInfo(name = "keystore_alias") val keystoreAlias: String,         // kt_<id>_sb or kt_<id>_tee
    @ColumnInfo(name = "issuer") val issuer: String,                        // cleaned (T25), may be ""
    @ColumnInfo(name = "user_name") val userName: String,                   // cleaned (T25), may be ""
    @ColumnInfo(name = "display_name") val displayName: String,             // may be "" (shown as "Unnamed code")
    @ColumnInfo(name = "algorithm") val algorithm: TotpAlgorithm,
    @ColumnInfo(name = "digits") val digits: Int,                           // 6, 7 or 8
    @ColumnInfo(name = "period_seconds") val periodSeconds: Int,            // 10..300
    @ColumnInfo(name = "origin") val origin: TotpOrigin,                    // QR, TYPED, IMPORTED
    @ColumnInfo(name = "security_level") val securityLevel: SecurityLevel,
    @ColumnInfo(name = "domain") val domain: String?,                       // ASCII host or null (§10.4)
    @ColumnInfo(name = "icon") val icon: ByteArray?,                        // PNG as for passkeys, null = KeltKey icon
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)
