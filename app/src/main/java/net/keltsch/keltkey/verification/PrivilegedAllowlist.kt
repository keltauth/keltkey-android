package net.keltsch.keltkey.verification

import android.content.Context
import net.keltsch.keltkey.R

/**
 * Pinned copy of Google's privileged-browser allowlist
 * (https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json), bundled in res/raw.
 * Read once, lazily; never refreshed at runtime.
 */
class PrivilegedAllowlist(private val context: Context) {
    val json: String by lazy {
        context.resources.openRawResource(R.raw.privileged_apps).use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
