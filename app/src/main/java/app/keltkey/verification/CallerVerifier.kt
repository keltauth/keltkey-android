package app.keltkey.verification

import android.util.Log
import androidx.credentials.provider.CallingAppInfo
import app.keltkey.authenticator.AuthenticatorException
import app.keltkey.authenticator.AuthenticatorException.Reason
import app.keltkey.authenticator.Refusal
import app.keltkey.authenticator.invalidRequest
import app.keltkey.webauthn.Base64Url
import app.keltkey.webauthn.ClientDataJson
import app.keltkey.webauthn.json.RpIdValidator
import java.net.URI
import java.net.URISyntaxException
import java.security.MessageDigest
import java.util.Locale

/** Asks the user whether KeltKey may check [packageName] with [rpId] (network-on-request M4). */
fun interface AppCheckConsent {
    suspend fun ask(rpId: String, packageName: String): Boolean
}

/**
 * Binds the caller to the rpId (design §9). The only place where a missing rpId is resolved.
 * Privileged browsers are trusted to report the web origin; native apps must be linked to the
 * rpId through Digital Asset Links, which needs the user's permission for the site and app first
 * (network-on-request M4, T6); this is the only caller of [DigitalAssetLinks.verify]. An rpId that is a
 * public suffix is refused as [isRpIdAllowed] says. Every failure rejects the request (fail closed).
 */
class CallerVerifier(
    private val allowlist: PrivilegedAllowlist,
    private val assetLinks: DigitalAssetLinks,
    private val permissions: AppCheckPermissions,
    private val publicSuffixes: PublicSuffixList,
) {
    suspend fun verify(
        info: CallingAppInfo,
        rawRpId: String?,
        type: String,
        challenge: ByteArray,
        requestClientDataHash: ByteArray?,
        consent: AppCheckConsent,
    ): VerifiedClient =
        if (info.isOriginPopulated()) {
            verifyPrivileged(info, rawRpId, type, challenge, requestClientDataHash)
        } else {
            verifyNative(info, rawRpId, type, challenge, requestClientDataHash, consent)
        }

    private fun verifyPrivileged(
        info: CallingAppInfo,
        rawRpId: String?,
        type: String,
        challenge: ByteArray,
        requestClientDataHash: ByteArray?,
    ): VerifiedClient {
        val rawOrigin = try {
            info.getOrigin(allowlist.json)
        } catch (e: IllegalStateException) {
            // The browser is not on the allowlist (network-on-request T18).
            notVerified(info, e, Refusal.UntrustedBrowser(info.packageName))
        } catch (e: IllegalArgumentException) {
            notVerified(info, e, refusal = null) // unusable allowlist: the safety net
        } ?: notVerified(info, null, refusal = null)

        val (origin, rpId) = try {
            checkBrowserOrigin(rawOrigin, rawRpId, publicSuffixes)
        } catch (e: AuthenticatorException) {
            if (e.reason == Reason.OriginMismatch) Log.w(TAG, "CallerVerifier: ${info.packageName}: ${e.message}")
            throw e
        }

        val clientDataJson = ClientDataJson.build(type, challenge, origin, androidPackageName = null)
        val clientDataHash = if (requestClientDataHash != null) {
            if (requestClientDataHash.size != 32) {
                throw AuthenticatorException(Reason.Internal, "browser clientDataHash is not 32 bytes")
            }
            requestClientDataHash // the browser's own clientDataJSON is authoritative
        } else {
            ClientDataJson.hash(clientDataJson)
        }
        return VerifiedClient(
            rpId, origin, info.packageName, clientDataJson, clientDataHash, isPrivileged = true,
            callerIsWebAuthnClient = requestClientDataHash != null,
        )
    }

    private suspend fun verifyNative(
        info: CallingAppInfo,
        rawRpId: String?,
        type: String,
        challenge: ByteArray,
        requestClientDataHash: ByteArray?,
        consent: AppCheckConsent,
    ): VerifiedClient {
        val rpId = checkNativeRpId(rawRpId, publicSuffixes)
        if (requestClientDataHash != null) {
            Log.w(TAG, "CallerVerifier: ignoring clientDataHash from non-privileged caller ${info.packageName}")
        }
        val signing = info.signingInfo
        val signers = signing.apkContentsSigners
        if (signing.hasMultipleSigners() || signers.size != 1) {
            Log.w(TAG, "CallerVerifier: rejecting ${info.packageName}: not exactly one signer")
            throw AuthenticatorException(
                Reason.CallerNotVerified, "caller must have exactly one signer",
                refusal = Refusal.SeveralSigners(info.packageName),
            )
        }
        val certSha256 = MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())
        val key = AppCheckKey(rpId, info.packageName, certSha256)
        if (!permissions.isAllowed(key)) {
            Log.i(TAG, "CallerVerifier: asking to check ${info.packageName} for $rpId")
            if (!consent.ask(rpId, info.packageName)) {
                throw AuthenticatorException(Reason.AppCheckDeclined, "app check declined")
            }
            // Stored before the fetch, so an offline failure does not make the user answer again (§5.2).
            if (!permissions.allow(key)) Log.w(TAG, "CallerVerifier: app check permission not saved")
        }
        assetLinks.verify(rpId, info.packageName, certSha256)

        val origin = "android:apk-key-hash:" + Base64Url.encode(certSha256)
        val clientDataJson = ClientDataJson.build(type, challenge, origin, androidPackageName = info.packageName)
        return VerifiedClient(
            rpId, origin, info.packageName, clientDataJson, ClientDataJson.hash(clientDataJson), isPrivileged = false,
            // This path signs KeltKey's own client data, even when a hash was supplied (WARN above).
            callerIsWebAuthnClient = false,
        )
    }

    private fun notVerified(info: CallingAppInfo, cause: Throwable?, refusal: Refusal?): Nothing {
        Log.w(TAG, "CallerVerifier: ${info.packageName} supplied an origin but is not an allowlisted browser")
        throw AuthenticatorException(Reason.CallerNotVerified, "caller is not an allowlisted browser", cause, refusal)
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}

/**
 * Whether a caller may use [rpId] (design §9). WebAuthn lets a web origin use an rpId that is a registrable
 * domain suffix of its host or the host itself, so a public suffix only when it equals the host; [browserHost]
 * is that host, null for a native app, which may never use a public suffix (WebAuthn does not cover native
 * apps). The query phase applies the same rule, so KeltKey offers no entry for a request it would refuse.
 */
internal fun isRpIdAllowed(rpId: String, browserHost: String?, suffixes: PublicSuffixList): Boolean =
    rpId == browserHost || !suffixes.isPublicSuffix(rpId)

/** A browser's normalised origin and the rpId it uses (design §9). */
internal data class BrowserOrigin(val origin: String, val rpId: String)

/**
 * The origin check of a privileged browser (design §9): [rawOrigin] must be https; a missing rpId is the
 * origin's host; the host must be the rpId or a subdomain of it, and the rpId must not be a public suffix
 * other than the host ([isRpIdAllowed]). Throws OriginMismatch, with [Refusal.OriginOutsideSite] for an rpId
 * the website may not use.
 */
internal fun checkBrowserOrigin(rawOrigin: String, rawRpId: String?, suffixes: PublicSuffixList): BrowserOrigin {
    val uri = try {
        URI(rawOrigin)
    } catch (e: URISyntaxException) {
        originMismatch("origin unparsable", refusal = null)
    }
    val host = uri.host?.lowercase(Locale.ROOT)
    if (uri.scheme?.lowercase(Locale.ROOT) != "https" || host.isNullOrEmpty()) {
        originMismatch("origin is not https", refusal = null)
    }
    // Normalised origin: https://host plus :port only for a non-default port.
    val origin = if (uri.port == -1 || uri.port == 443) "https://$host" else "https://$host:${uri.port}"

    val rpId = rawRpId ?: RpIdValidator.validate(host)
    if (!isRpIdAllowed(rpId, host, suffixes)) originMismatch("rpId $rpId is a public suffix", Refusal.OriginOutsideSite(host, rpId))
    if (host != rpId && !host.endsWith(".$rpId")) originMismatch("origin not within rpId $rpId", Refusal.OriginOutsideSite(host, rpId))
    return BrowserOrigin(origin, rpId)
}

/** The rpId of a native app (design §9): it must send one, and it must not be a public suffix ([isRpIdAllowed]). */
internal fun checkNativeRpId(rawRpId: String?, suffixes: PublicSuffixList): String {
    val rpId = rawRpId ?: throw AuthenticatorException(Reason.InvalidRequest, "native caller sent no rpId")
    if (!isRpIdAllowed(rpId, browserHost = null, suffixes)) invalidRequest("rpId $rpId is a public suffix")
    return rpId
}

private fun originMismatch(why: String, refusal: Refusal?): Nothing =
    throw AuthenticatorException(Reason.OriginMismatch, why, refusal = refusal)
