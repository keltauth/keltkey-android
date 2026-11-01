package net.keltsch.keltkey.ui.codes

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpChannel

/**
 * The origin a code shows (totp-codes §8.1, M3, M43, M44, T35): its icon after the name and its label
 * on the pill, in the *Origin:* row and as the icon's TalkBack text in a list row.
 */
enum class ShownOrigin(@param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
    CAMERA(R.drawable.ic_photo_camera, R.string.origin_camera),
    GALLERY(R.drawable.ic_photo_library, R.string.origin_gallery),
    SHARED(R.drawable.ic_share, R.string.origin_shared),
    TYPED(R.drawable.ic_keyboard, R.string.origin_typed),
    IMPORTED(R.drawable.ic_sync_alt, R.string.origin_imported),
}

/** An imported code shows [ShownOrigin.IMPORTED] whatever its channel; a shared picture and a shared link both show [ShownOrigin.SHARED]. */
fun shownOrigin(channel: TotpChannel, imported: Boolean): ShownOrigin = when {
    imported -> ShownOrigin.IMPORTED
    channel == TotpChannel.CAMERA -> ShownOrigin.CAMERA
    channel == TotpChannel.GALLERY -> ShownOrigin.GALLERY
    channel == TotpChannel.SHARED_IMAGE || channel == TotpChannel.SHARED_LINK -> ShownOrigin.SHARED
    else -> ShownOrigin.TYPED
}
