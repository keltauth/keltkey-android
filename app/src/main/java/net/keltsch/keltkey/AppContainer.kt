package net.keltsch.keltkey

import android.content.Context
import net.keltsch.keltkey.authenticator.Authenticator
import net.keltsch.keltkey.data.AppSettings
import net.keltsch.keltkey.data.CredentialRepository
import net.keltsch.keltkey.data.KeltKeyDatabase
import net.keltsch.keltkey.keystore.HardwareKeyStore
import net.keltsch.keltkey.verification.CallerVerifier
import net.keltsch.keltkey.verification.DigitalAssetLinks
import net.keltsch.keltkey.verification.PrivilegedAllowlist

/** Manual dependency wiring: lazy singletons, reached via `(applicationContext as KeltKeyApplication).container`. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val db: KeltKeyDatabase by lazy { KeltKeyDatabase.create(appContext) }
    val keyStore: HardwareKeyStore by lazy { HardwareKeyStore(appContext) }
    val repository: CredentialRepository by lazy { CredentialRepository(db, keyStore) }
    val settings: AppSettings by lazy { AppSettings(appContext) }
    val allowlist: PrivilegedAllowlist by lazy { PrivilegedAllowlist(appContext) }
    val assetLinks: DigitalAssetLinks by lazy { DigitalAssetLinks() }
    val callerVerifier: CallerVerifier by lazy { CallerVerifier(allowlist, assetLinks) }
    val authenticator: Authenticator by lazy { Authenticator(appContext, keyStore, repository, settings) }
}
