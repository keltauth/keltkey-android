package net.keltsch.keltkey

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import net.keltsch.keltkey.authenticator.Authenticator
import net.keltsch.keltkey.data.AppSettings
import net.keltsch.keltkey.data.CredentialRepository
import net.keltsch.keltkey.data.KeltKeyDatabase
import net.keltsch.keltkey.data.TotpRepository
import net.keltsch.keltkey.data.TrashPurge
import net.keltsch.keltkey.favicon.BitmapIconDecoder
import net.keltsch.keltkey.favicon.FaviconFetcher
import net.keltsch.keltkey.favicon.FaviconService
import net.keltsch.keltkey.favicon.UrlConnectionHttpsGetter
import net.keltsch.keltkey.keystore.HardwareKeyStore
import net.keltsch.keltkey.totp.CodeClipboard
import net.keltsch.keltkey.totp.QrImageReader
import net.keltsch.keltkey.totp.TotpImporter
import net.keltsch.keltkey.totp.TotpKeyCleanup
import net.keltsch.keltkey.totp.TotpKeyStore
import net.keltsch.keltkey.totp.TotpSettings
import net.keltsch.keltkey.ui.ReceivedInbox
import net.keltsch.keltkey.verification.CallerVerifier
import net.keltsch.keltkey.verification.DigitalAssetLinks
import net.keltsch.keltkey.verification.PrivilegedAllowlist

/** Manual dependency wiring: lazy singletons, reached via `(applicationContext as KeltKeyApplication).container`. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val db: KeltKeyDatabase by lazy { KeltKeyDatabase.create(appContext) }
    val keyStore: HardwareKeyStore by lazy { HardwareKeyStore(appContext) }
    val repository: CredentialRepository by lazy { CredentialRepository(db, keyStore) }
    val totpKeyStore: TotpKeyStore by lazy { TotpKeyStore() }
    val totpRepository: TotpRepository by lazy { TotpRepository(db, totpKeyStore) }
    val settings: AppSettings by lazy { AppSettings(appContext) }
    val allowlist: PrivilegedAllowlist by lazy { PrivilegedAllowlist(appContext) }
    val assetLinks: DigitalAssetLinks by lazy { DigitalAssetLinks() }
    val callerVerifier: CallerVerifier by lazy { CallerVerifier(allowlist, assetLinks) }

    /** App-lifetime background work (favicon fetch, trash purge, TOTP key cleanup). Never cancelled; dies with the process. */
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
            totpSettings,
            totpKeyCleanup,
            hasStrongBox = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE),
        )
    }
    val qrImageReader: QrImageReader by lazy { QrImageReader(appContext.contentResolver) }
    val receivedInbox: ReceivedInbox by lazy { ReceivedInbox() }
    val codeClipboard: CodeClipboard by lazy {
        CodeClipboard(appContext, appContext.getSharedPreferences("clipboard", Context.MODE_PRIVATE))
    }
    val authenticator: Authenticator by lazy { Authenticator(appContext, keyStore, repository, settings, faviconService) }
}
