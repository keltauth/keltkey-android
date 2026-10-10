package net.keltsch.keltkey.provider

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.concurrent.atomic.AtomicInteger

/**
 * PendingIntents for system-sheet entries (design §12.1). Every entry gets a unique request code
 * and identifier; FLAG_MUTABLE because the framework fills in the request; never FLAG_ONE_SHOT.
 */
object PendingIntents {
    /** Constant extra key; deliberately independent of the applicationId. */
    const val EXTRA_CREDENTIAL_ID = "net.keltsch.keltkey.extra.CREDENTIAL_ID"

    private val nextRequestCode = AtomicInteger(0)
    private const val FLAGS = PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun create(context: Context): PendingIntent {
        val requestCode = nextRequestCode.getAndIncrement()
        val intent = Intent(context, CreatePasskeyActivity::class.java).setIdentifier("create:$requestCode")
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }

    fun get(context: Context, credentialId: String): PendingIntent {
        val requestCode = nextRequestCode.getAndIncrement()
        val intent = Intent(context, GetPasskeyActivity::class.java)
            .setIdentifier("get:$credentialId")
            .putExtra(EXTRA_CREDENTIAL_ID, credentialId)
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }
}
