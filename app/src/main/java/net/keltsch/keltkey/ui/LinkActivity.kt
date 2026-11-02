package net.keltsch.keltkey.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import net.keltsch.keltkey.appContainer

/**
 * The trampoline for `otpauth://` and `otpauth-migration://` links (totp-codes §7.7, T33): it puts the
 * link into the [ReceivedInbox] and starts [MainActivity] with an intent that carries no data and no
 * extras, so the link (secret included) never enters an intent KeltKey creates nor the base intent of
 * [MainActivity]'s task. It has no UI (`Theme.NoDisplay`) and finishes in [onCreate] on every path. The
 * link is never logged.
 */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val link = if (intent?.action == Intent.ACTION_VIEW) intent.dataString else null
            if (link != null) {
                appContainer.receivedInbox.putLink(link)
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .setAction(ACTION_RECEIVED_LINK)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else {
                Log.i(TAG, "Receive: ignored a link intent without a link")
            }
        } finally {
            finish()                                    // a Theme.NoDisplay activity must finish before onResume
        }
    }

    private companion object {
        const val TAG = "KeltKey"
    }
}
