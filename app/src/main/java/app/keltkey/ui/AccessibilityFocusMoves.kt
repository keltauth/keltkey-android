package app.keltkey.ui

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent

/**
 * Notes when TalkBack's focus last moved in KeltKey's window (strongbox-self-test T18), for the early focus
 * move's diagnostics (talkback-focus-after-prompt). The countdown tones no longer use it: focus moves do not
 * silence them. Set on the content view; every accessibility event of
 * the Compose view passes through [onRequestSendAccessibilityEvent] and goes on unchanged. A focus move
 * KeltKey causes itself (the move to a row or the code card, talkback-focus-after-prompt §5) counts as
 * well. Runs on the main thread.
 *
 * It also reports every content change Compose sends (`TYPE_WINDOW_CONTENT_CHANGED`) to [onContentChanged], before
 * the event goes on, for the timing function of the early focus move (talkback-focus-after-prompt M17, T7, §4.2).
 * Only KeltKey's main window passes through this view, not the prompt's or a dialog's.
 *
 * Unverified: that Compose's events reach this delegate on every device is checked on the device
 * (check 234).
 */
class AccessibilityFocusMoves(private val onContentChanged: () -> Unit) : View.AccessibilityDelegate() {
    /** Wall-clock time of the last focus move, or null until the first. */
    var lastMoveAt: Long? = null
        private set

    override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_HOVER_ENTER
        ) {
            lastMoveAt = System.currentTimeMillis()
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) onContentChanged()
        return super.onRequestSendAccessibilityEvent(host, child, event)
    }
}
