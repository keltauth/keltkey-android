package app.keltkey.ui

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent

/**
 * Notes when TalkBack's focus last moved in KeltKey's window (strongbox-self-test M21, T18, §8.3), so the
 * countdown tones stay quiet while TalkBack reads. Set on the content view; every accessibility event of
 * the Compose view passes through [onRequestSendAccessibilityEvent] and goes on unchanged. A focus move
 * KeltKey causes itself (the focus request after a prompt) counts as well. Runs on the main thread.
 *
 * Unverified: that Compose's events reach this delegate on every device is checked on the device
 * (check 234).
 */
class AccessibilityFocusMoves : View.AccessibilityDelegate() {
    /** Wall-clock time of the last focus move, or null until the first. */
    var lastMoveAt: Long? = null
        private set

    override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_HOVER_ENTER
        ) {
            lastMoveAt = System.currentTimeMillis()
        }
        return super.onRequestSendAccessibilityEvent(host, child, event)
    }
}
