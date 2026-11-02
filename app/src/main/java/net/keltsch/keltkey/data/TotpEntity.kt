package net.keltsch.keltkey.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import net.keltsch.keltkey.keystore.SecurityLevel
import net.keltsch.keltkey.totp.TotpAlgorithm

/**
 * Which way a TOTP entry reached KeltKey (totp-codes §4.1, M3, T35). Stored by name. Whether it came
 * from a Google Authenticator export is the separate [TotpEntity.imported]; [TYPED] is never imported.
 */
enum class TotpChannel { CAMERA, GALLERY, SHARED_IMAGE, SHARED_LINK, TYPED }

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
    @ColumnInfo(name = "channel") val channel: TotpChannel,                 // CAMERA, GALLERY, SHARED_IMAGE, SHARED_LINK, TYPED
    @ColumnInfo(name = "imported") val imported: Boolean,                   // from a Google Authenticator export (M3)
    @ColumnInfo(name = "security_level") val securityLevel: SecurityLevel,
    @ColumnInfo(name = "domain") val domain: String?,                       // ASCII host or null (§10.4)
    @ColumnInfo(name = "icon") val icon: ByteArray?,                        // PNG as for passkeys, null = KeltKey icon
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long?,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)
