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
    IMPORTED(R.drawable.ic_install_mobile, R.string.origin_imported),
}

/**
 * The *Origin:* row's plain text (totp-codes M46): longer than the pill's word, so it reads correctly
 * without context, and it tells a shared picture from a shared link.
 */
@StringRes
fun originDetail(channel: TotpChannel, imported: Boolean): Int = when {
    imported -> R.string.origin_detail_imported
    channel == TotpChannel.CAMERA -> R.string.origin_camera
    channel == TotpChannel.GALLERY -> R.string.origin_detail_gallery
    channel == TotpChannel.SHARED_IMAGE -> R.string.origin_detail_shared_image
    channel == TotpChannel.SHARED_LINK -> R.string.origin_detail_shared_link
    else -> R.string.origin_detail_typed
}

/**
 * The sentences of the management screen's *Where copies of this key may exist* box (M47), in order:
 * KeltKey's own copy; the emphasized turn [R.string.copies_however], so the reader does not stop at
 * "cannot be copied out"; for an import one paragraph on the export app and the way the export arrived,
 * otherwise the channel the key arrived through (typed adds the clipboard); the remedy; and last the site,
 * whose copy the remedy does not remove.
 * Full sentences only, so each translates on its own.
 */
fun copiesSentences(channel: TotpChannel, imported: Boolean): List<Int> = buildList {
    add(R.string.copies_keltkey)
    add(R.string.copies_however)
    // An import has one paragraph naming the export app and how the export arrived (M47); an export is
    // never typed, so a typed import falls back to the camera wording.
    if (imported) {
        add(
            when (channel) {
                TotpChannel.GALLERY -> R.string.copies_imported_gallery
                TotpChannel.SHARED_IMAGE -> R.string.copies_imported_shared_image
                TotpChannel.SHARED_LINK -> R.string.copies_imported_shared_link
                TotpChannel.CAMERA, TotpChannel.TYPED -> R.string.copies_imported_camera
            },
        )
    } else {
        when (channel) {
            TotpChannel.CAMERA -> add(R.string.copies_camera)
            TotpChannel.GALLERY -> add(R.string.copies_gallery)
            TotpChannel.SHARED_IMAGE -> add(R.string.copies_shared_image)
            TotpChannel.SHARED_LINK -> add(R.string.copies_shared_link)
            TotpChannel.TYPED -> {
                add(R.string.copies_typed)
                add(R.string.copies_typed_clipboard)
            }
        }
    }
    add(R.string.copies_remedy)
    add(R.string.copies_site)
}

/** An imported code shows [ShownOrigin.IMPORTED] whatever its channel; a shared picture and a shared link both show [ShownOrigin.SHARED]. */
fun shownOrigin(channel: TotpChannel, imported: Boolean): ShownOrigin = when {
    imported -> ShownOrigin.IMPORTED
    channel == TotpChannel.CAMERA -> ShownOrigin.CAMERA
    channel == TotpChannel.GALLERY -> ShownOrigin.GALLERY
    channel == TotpChannel.SHARED_IMAGE || channel == TotpChannel.SHARED_LINK -> ShownOrigin.SHARED
    else -> ShownOrigin.TYPED
}
