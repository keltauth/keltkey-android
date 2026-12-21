package app.keltkey

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import app.keltkey.authenticator.Authenticator
import app.keltkey.data.AppSettings
import app.keltkey.data.CredentialRepository
import app.keltkey.data.KeltKeyDatabase
import app.keltkey.data.TotpRepository
import app.keltkey.data.TrashPurge
import app.keltkey.favicon.BitmapIconDecoder
import app.keltkey.favicon.FaviconFetcher
import app.keltkey.favicon.FaviconService
import app.keltkey.favicon.OkHttpHttpsGetter
import app.keltkey.keystore.HardwareCapabilities
import app.keltkey.keystore.HardwareKeyStore
import app.keltkey.keystore.StrongBoxProbe
import app.keltkey.keystore.TeeGate
import app.keltkey.net.AndroidNat64Sources
import app.keltkey.net.HttpClients
import app.keltkey.provider.AppCheckNotifier
import app.keltkey.totp.CodeClipboard
import app.keltkey.totp.QrImageReader
import app.keltkey.totp.TotpImporter
import app.keltkey.totp.TotpKeyCleanup
import app.keltkey.totp.TotpKeyStore
import app.keltkey.totp.TotpSettings
import app.keltkey.ui.ReceivedInbox
import app.keltkey.verification.AppCheck
import app.keltkey.verification.AppCheckNotifications
import app.keltkey.verification.AppListCache
import app.keltkey.verification.CallerVerifier
import app.keltkey.verification.Developer
import app.keltkey.verification.DigitalAssetLinks
import app.keltkey.verification.PolicyAccess
import app.keltkey.verification.PolicyDecision
import app.keltkey.verification.PrivilegedAllowlist
import app.keltkey.verification.buildLineKey
import app.keltkey.verification.PublicSuffixList
import app.keltkey.verification.SharedPreferencesAppListStorage
import app.keltkey.verification.SharedPreferencesNotificationStateStorage
import app.keltkey.verification.StubReason
import app.keltkey.verification.decidePolicyAccess

/** Manual dependency wiring: lazy singletons, reached via `(applicationContext as KeltKeyApplication).container`. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val db: KeltKeyDatabase by lazy { KeltKeyDatabase.create(appContext) }
    private val hasStrongBox: Boolean by lazy {
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
    }

    /** The four StrongBox states (strongbox-self-test T2). */
    val hardwareCapabilities: HardwareCapabilities by lazy { HardwareCapabilities(appContext) }
    val keyStore: HardwareKeyStore by lazy { HardwareKeyStore(appContext, hardwareCapabilities) }
    val repository: CredentialRepository by lazy { CredentialRepository(db, keyStore) }
    val totpKeyStore: TotpKeyStore by lazy { TotpKeyStore() }
    val totpRepository: TotpRepository by lazy { TotpRepository(db, totpKeyStore) }
    val settings: AppSettings by lazy { AppSettings(appContext) }
    val allowlist: PrivilegedAllowlist by lazy { PrivilegedAllowlist(appContext) }
    /** The OkHttp clients of every download: site icons, code pictures, assetlinks.json. */
    val httpClients: HttpClients by lazy { HttpClients(AndroidNat64Sources(appContext)) }
    val assetLinks: DigitalAssetLinks by lazy { DigitalAssetLinks(httpClients) }
    /** Each site's app list as last downloaded (app-check-on-use T1). */
    val appListCache: AppListCache by lazy { AppListCache(SharedPreferencesAppListStorage(appContext)) }
    /** The app check of a native caller: the cache in the query phase, a download after the prompt (T2). */
    val appCheck: AppCheck by lazy { AppCheck(assetLinks, appListCache) }
    /** The pending list per calling app behind the notifications and the Check dialog (T9). */
    val appCheckNotifications: AppCheckNotifications by lazy {
        AppCheckNotifications(SharedPreferencesNotificationStateStorage(appContext))
    }
    /** The pinned Public Suffix List, parsed once at its first use (design §7, §9). */
    val publicSuffixes: PublicSuffixList by lazy {
        PublicSuffixList { appContext.resources.openRawResource(R.raw.public_suffix_list).use { it.readBytes().toString(Charsets.UTF_8) } }
    }
    val callerVerifier: CallerVerifier by lazy { CallerVerifier(allowlist, publicSuffixes) }

    /**
     * App-lifetime background work (favicon fetch, trash purge, TOTP key cleanup, StrongBox probe, app-check
     * notifications). Never cancelled; dies with the process.
     */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** The per-app notifications (app-check-on-use T8), on [appScope] because the service's scope ends with it. */
    val appCheckNotifier: AppCheckNotifier by lazy {
        AppCheckNotifier(appContext, appCheckNotifications, repository, keyStore, appScope)
    }
    val faviconService: FaviconService by lazy {
        FaviconService(FaviconFetcher(OkHttpHttpsGetter(httpClients), BitmapIconDecoder()), repository, appScope)
    }
    val trashPurge: TrashPurge by lazy { TrashPurge(repository, totpRepository, appScope) }
    val totpSettings: TotpSettings by lazy { TotpSettings(appContext) }
    val totpKeyCleanup: TotpKeyCleanup by lazy { TotpKeyCleanup(totpKeyStore, totpRepository, appScope) }
    val totpImporter: TotpImporter by lazy {
        TotpImporter(
            totpKeyStore,
            totpRepository,
            settings,
            hardwareCapabilities,
            totpKeyCleanup,
            hasStrongBox = hasStrongBox,
        )
    }
    val strongBoxProbe: StrongBoxProbe by lazy {
        StrongBoxProbe(hardwareCapabilities, totpKeyCleanup, hasStrongBox, appScope)
    }

    /** The TEE gate (tee-hardware-gate T7). */
    val teeGate: TeeGate by lazy { TeeGate(hardwareCapabilities, strongBoxProbe, totpKeyCleanup) }

    /** insecure-build M3, M16, T7: true from process start in the insecure build until Continue; always false elsewhere. */
    private val _insecureNotice = MutableStateFlow(BuildSecurity.INSECURE)
    val insecureNotice: StateFlow<Boolean> = _insecureNotice.asStateFlow()
    fun dismissInsecureNotice() {
        _insecureNotice.value = false
        Log.i(TAG, "InsecureNotice: dismissed for this process")
    }
    val qrImageReader: QrImageReader by lazy { QrImageReader(appContext.contentResolver) }
    val receivedInbox: ReceivedInbox by lazy { ReceivedInbox() }
    val codeClipboard: CodeClipboard by lazy {
        CodeClipboard(appContext, appContext.getSharedPreferences("clipboard", Context.MODE_PRIVATE))
    }
    val authenticator: Authenticator by lazy { Authenticator(appContext, keyStore, repository, settings) }

    /** The privacy policy or the stub, decided once per process (signed-build-policy M3, T6, T7). */
    val policyAccess: PolicyAccess by lazy {
        val pm = appContext.packageManager
        val decision = decidePolicyAccess(
            Developer(BuildConfig.DEVELOPER_NAME, BuildConfig.DEVELOPER_EMAIL),
            BuildConfig.POLICY_CERTIFICATES,
        ) { pm.hasSigningCertificate(appContext.packageName, it, PackageManager.CERT_INPUT_SHA256) }
        logPolicyDecision(decision)
        decision.access
    }

    /** The build line's key hash, once per process (post-build-signing M9, T8). */
    val buildLineKey: String? by lazy { buildLineKey(policyAccess, BuildConfig.SIGNING_KEY_ID, ::ownSigner) }

    /** The installed APK's certificate when it has exactly one current signer (singleSignerSha256's rule), else null. */
    private fun ownSigner(): ByteArray? = try {
        val info = appContext.packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
        ).signingInfo
        val signers = info?.apkContentsSigners
        if (info == null || info.hasMultipleSigners() || signers == null || signers.size != 1) null else signers[0].toByteArray()
    } catch (e: Exception) {
        Log.w(TAG, "BuildKey: own signer not readable", e)
        null
    }
}

private const val TAG = "KeltKey"

/** One line per decision (signed-build-policy §6.2, T17); never the developer's name or e-mail address. */
private fun logPolicyDecision(decision: PolicyDecision) {
    val matched = "matched ${decision.matched.joinToString(", ")} of ${decision.listed}"
    when (val access = decision.access) {
        is PolicyAccess.Policy ->
            if (access.developer.name.isEmpty() || access.developer.email.isEmpty()) {
                Log.w(TAG, "PolicyAccess: policy ($matched, developer not set)")
            } else {
                Log.i(TAG, "PolicyAccess: policy ($matched)")
            }
        is PolicyAccess.Stub -> when (access.reason) {
            StubReason.NOT_LISTED -> Log.i(TAG, "PolicyAccess: stub (NOT_LISTED, 0 of ${decision.listed} matched)")
            StubReason.NO_LIST -> Log.i(TAG, "PolicyAccess: stub (NO_LIST)")
            StubReason.CHECK_FAILED -> Log.w(TAG, "PolicyAccess: stub (CHECK_FAILED)", decision.error)
        }
    }
}
