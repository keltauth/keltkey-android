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

/**
 * Binds the caller to the rpId (design §9). The only place where a missing rpId is resolved. No network.
 * Privileged browsers are trusted to report the web origin. A native app must have exactly one signer; its
 * signing-certificate SHA-256 goes into [VerifiedClient.certSha256], and the selection activities check it against
 * the site's current app list after the biometric confirmation (app-check-on-use T4, T5, §11.3), so this class no
 * longer downloads anything. An rpId that is a public suffix is refused as [isRpIdAllowed] says. Every failure
 * rejects the request (fail closed).
 */
class CallerVerifier(
    private val allowlist: PrivilegedAllowlist,
    private val publicSuffixes: PublicSuffixList,
) {
    fun verify(
        info: CallingAppInfo,
        rawRpId: String?,
        type: String,
        challenge: ByteArray,
        requestClientDataHash: ByteArray?,
    ): VerifiedClient =
        if (info.isOriginPopulated()) {
            verifyPrivileged(info, rawRpId, type, challenge, requestClientDataHash)
        } else {
            verifyNative(info, rawRpId, type, challenge, requestClientDataHash)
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

    private fun verifyNative(
        info: CallingAppInfo,
        rawRpId: String?,
        type: String,
        challenge: ByteArray,
        requestClientDataHash: ByteArray?,
    ): VerifiedClient {
        val rpId = checkNativeRpId(rawRpId, publicSuffixes)
        if (requestClientDataHash != null) {
            Log.w(TAG, "CallerVerifier: ignoring clientDataHash from non-privileged caller ${info.packageName}")
        }
        val certSha256 = singleSignerSha256(info) ?: run {
            Log.w(TAG, "CallerVerifier: rejecting ${info.packageName}: not exactly one signer")
            throw AuthenticatorException(
                Reason.CallerNotVerified, "caller must have exactly one signer",
                refusal = Refusal.SeveralSigners(info.packageName),
            )
        }

        val origin = "android:apk-key-hash:" + Base64Url.encode(certSha256)
        val clientDataJson = ClientDataJson.build(type, challenge, origin, androidPackageName = info.packageName)
        return VerifiedClient(
            rpId, origin, info.packageName, clientDataJson, ClientDataJson.hash(clientDataJson), isPrivileged = false,
            // This path signs KeltKey's own client data, even when a hash was supplied (WARN above).
            callerIsWebAuthnClient = false,
            certSha256 = certSha256,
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
 * The SHA-256 of the native caller's signing certificate, or null unless it has exactly one signer (app-check-on-use
 * T4). Shared by [CallerVerifier] and the query phase, which offers nothing to a caller without exactly one signer.
 */
internal fun singleSignerSha256(info: CallingAppInfo): ByteArray? {
    val signing = info.signingInfo
    val signers = signing.apkContentsSigners
    if (signing.hasMultipleSigners() || signers.size != 1) return null
    return MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())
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
