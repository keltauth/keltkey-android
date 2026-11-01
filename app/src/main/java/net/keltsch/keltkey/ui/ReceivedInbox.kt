package net.keltsch.keltkey.ui

/**
 * The action [LinkActivity] starts [MainActivity] with after it put a link into the [ReceivedInbox]
 * (totp-codes §7.7, T33). Another app can send it to the exported [MainActivity], but finds the inbox
 * empty: only [LinkActivity] fills it.
 */
const val ACTION_RECEIVED_LINK = "net.keltsch.keltkey.action.RECEIVED_LINK"

/**
 * The in-process hand-over of a received link from [LinkActivity] to [MainActivity] (§7.7, T33), so the
 * link never enters an intent KeltKey creates. Holds at most one link; main thread only. The link is
 * never logged.
 */
class ReceivedInbox {
    private var link: String? = null

    /** Keeps [text], replacing an older link that was not taken. */
    fun putLink(text: String) {
        link = text
    }

    /** The kept link, or null; the slot is empty afterwards. */
    fun takeLink(): String? = link.also { link = null }
}
