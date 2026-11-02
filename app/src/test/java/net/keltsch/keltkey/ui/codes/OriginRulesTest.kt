package net.keltsch.keltkey.ui.codes

import net.keltsch.keltkey.R
import net.keltsch.keltkey.data.TotpChannel
import org.junit.Assert.assertEquals
import org.junit.Test

/** The origin a code shows, from its channel and whether it was imported (totp-codes §8.1, M3, T35). */
class OriginRulesTest {

    @Test
    fun everyImportedCodeShowsImportedWhateverItsChannel() {
        for (channel in TotpChannel.entries) {
            assertEquals(channel.name, ShownOrigin.IMPORTED, shownOrigin(channel, imported = true))
        }
    }

    @Test
    fun aCameraCodeShowsCamera() {
        assertEquals(ShownOrigin.CAMERA, shownOrigin(TotpChannel.CAMERA, imported = false))
    }

    @Test
    fun aGalleryCodeShowsGallery() {
        assertEquals(ShownOrigin.GALLERY, shownOrigin(TotpChannel.GALLERY, imported = false))
    }

    @Test
    fun aSharedImageAndASharedLinkBothShowShared() {
        assertEquals(ShownOrigin.SHARED, shownOrigin(TotpChannel.SHARED_IMAGE, imported = false))
        assertEquals(ShownOrigin.SHARED, shownOrigin(TotpChannel.SHARED_LINK, imported = false))
    }

    @Test
    fun aTypedCodeShowsTyped() {
        assertEquals(ShownOrigin.TYPED, shownOrigin(TotpChannel.TYPED, imported = false))
    }

    @Test
    fun eachShownOriginHasItsIcon() {
        assertEquals(R.drawable.ic_photo_camera, ShownOrigin.CAMERA.icon)
        assertEquals(R.drawable.ic_photo_library, ShownOrigin.GALLERY.icon)
        assertEquals(R.drawable.ic_share, ShownOrigin.SHARED.icon)
        assertEquals(R.drawable.ic_keyboard, ShownOrigin.TYPED.icon)
        assertEquals(R.drawable.ic_install_mobile, ShownOrigin.IMPORTED.icon)
    }

    @Test
    fun eachShownOriginHasItsLabel() {
        assertEquals(R.string.origin_camera, ShownOrigin.CAMERA.label)
        assertEquals(R.string.origin_gallery, ShownOrigin.GALLERY.label)
        assertEquals(R.string.origin_shared, ShownOrigin.SHARED.label)
        assertEquals(R.string.origin_typed, ShownOrigin.TYPED.label)
        assertEquals(R.string.origin_imported, ShownOrigin.IMPORTED.label)
    }
}
