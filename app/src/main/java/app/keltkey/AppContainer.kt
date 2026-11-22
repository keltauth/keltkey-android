package app.keltkey

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.keltkey.authenticator.Authenticator
import app.keltkey.data.AppSettings
import app.keltkey.data.CredentialRepository
import app.keltkey.data.KeltKeyDatabase
import app.keltkey.data.TotpRepository
import app.keltkey.data.TrashPurge
import app.keltkey.favicon.BitmapIconDecoder
import app.keltkey.favicon.FaviconFetcher
import app.keltkey.favicon.FaviconService
import app.keltkey.favicon.UrlConnectionHttpsGetter
import app.keltkey.keystore.HardwareCapabilities
import app.keltkey.keystore.HardwareKeyStore
import app.keltkey.keystore.StrongBoxProbe
import app.keltkey.totp.CodeClipboard
import app.keltkey.totp.QrImageReader
import app.keltkey.totp.TotpImporter
import app.keltkey.totp.TotpKeyCleanup
import app.keltkey.totp.TotpKeyStore
import app.keltkey.totp.TotpSettings
import app.keltkey.ui.ReceivedInbox
import app.keltkey.verification.AppCheckPermissions
import app.keltkey.verification.CallerVerifier
import app.keltkey.verification.DigitalAssetLinks
import app.keltkey.verification.PrivilegedAllowlist
import app.keltkey.verification.SharedPreferencesAppCheckStorage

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
    val assetLinks: DigitalAssetLinks by lazy { DigitalAssetLinks() }
    /** The (site, app) permissions for app checks (network-on-request M4, T5). */
    val appCheckPermissions: AppCheckPermissions by lazy {
        AppCheckPermissions(SharedPreferencesAppCheckStorage(appContext))
    }
    val callerVerifier: CallerVerifier by lazy { CallerVerifier(allowlist, assetLinks, appCheckPermissions) }

    /** App-lifetime background work (favicon fetch, trash purge, TOTP key cleanup, StrongBox probe). Never cancelled; dies with the process. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val faviconService: FaviconService by lazy {
        FaviconService(FaviconFetcher(UrlConnectionHttpsGetter(), BitmapIconDecoder()), repository, appScope)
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
    val qrImageReader: QrImageReader by lazy { QrImageReader(appContext.contentResolver) }
    val receivedInbox: ReceivedInbox by lazy { ReceivedInbox() }
    val codeClipboard: CodeClipboard by lazy {
        CodeClipboard(appContext, appContext.getSharedPreferences("clipboard", Context.MODE_PRIVATE))
    }
    val authenticator: Authenticator by lazy { Authenticator(appContext, keyStore, repository, settings) }
}
