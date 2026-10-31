package net.keltsch.keltkey

import android.content.Context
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
import net.keltsch.keltkey.totp.TotpKeyStore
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

    /** App-lifetime background work (favicon fetch, trash purge). Never cancelled; dies with the process. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val faviconService: FaviconService by lazy {
        FaviconService(FaviconFetcher(UrlConnectionHttpsGetter(), BitmapIconDecoder()), repository, appScope)
    }
    val trashPurge: TrashPurge by lazy { TrashPurge(repository, totpRepository, appScope) }
    val authenticator: Authenticator by lazy { Authenticator(appContext, keyStore, repository, settings, faviconService) }
}
