package app.keltkey.ui.codes

import app.keltkey.data.TotpChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure rules for received pictures and links (totp-codes §7.7, T31, T33, T34, M42). */
class ReceivedRulesTest {

    private val own = "app.keltkey"

    @Test
    fun noPictureIsNone() {
        assertEquals(PictureCount.NONE, pictureCount(0))
    }

    @Test
    fun onePictureIsOne() {
        assertEquals(PictureCount.ONE, pictureCount(1))
    }

    @Test
    fun twoToTwentyPicturesAreSeveral() {
        assertEquals(PictureCount.SEVERAL, pictureCount(2))
        assertEquals(PictureCount.SEVERAL, pictureCount(20))
    }

    @Test
    fun twentyOnePicturesAreTooMany() {
        assertEquals(PictureCount.TOO_MANY, pictureCount(21))
    }

    @Test
    fun anotherAppsContentUriIsAccepted() {
        assertTrue(acceptsShareUri("content", "com.example.photos.provider", own))
    }

    @Test
    fun theContentSchemeIsAcceptedInAnyCase() {
        assertTrue(acceptsShareUri("CONTENT", "com.example.photos.provider", own))
    }

    @Test
    fun aFileUriIsRefused() {
        assertFalse(acceptsShareUri("file", "com.example.photos.provider", own))
    }

    @Test
    fun aUriWithoutSchemeIsRefused() {
        assertFalse(acceptsShareUri(null, "com.example.photos.provider", own))
    }

    @Test
    fun aUriWithoutAuthorityIsRefused() {
        assertFalse(acceptsShareUri("content", null, own))
    }

    @Test
    fun keltKeysOwnAuthorityIsRefused() {
        assertFalse(acceptsShareUri("content", own, own))
    }

    @Test
    fun aSubAuthorityOfKeltKeyIsRefused() {
        assertFalse(acceptsShareUri("content", "$own.fileprovider", own))
    }

    @Test
    fun aUserPrefixDoesNotHideKeltKeysOwnAuthority() {
        assertFalse(acceptsShareUri("content", "0@$own", own))
        assertFalse(acceptsShareUri("content", "10@$own.androidx-startup", own))
        assertFalse(acceptsShareUri("content", "0@", own))
    }

    @Test
    fun anotherProfilesProviderIsAccepted() {
        assertTrue(acceptsShareUri("content", "10@media", own))
    }

    @Test
    fun aLinkOf8192CharactersIsAccepted() {
        val link = "otpauth://totp/x?secret=" + "A".repeat(8192 - "otpauth://totp/x?secret=".length)
        assertEquals(8192, link.length)
        assertTrue(acceptsLink(link))
    }

    @Test
    fun aLinkOf8193CharactersIsRefused() {
        val link = "otpauth://totp/x?secret=" + "A".repeat(8193 - "otpauth://totp/x?secret=".length)
        assertEquals(8193, link.length)
        assertFalse(acceptsLink(link))
    }

    @Test
    fun bothPrefixesAreAcceptedInAnyCase() {
        assertTrue(acceptsLink("otpauth://totp/x?secret=AAAA"))
        assertTrue(acceptsLink("OTPAUTH://totp/x?secret=AAAA"))
        assertTrue(acceptsLink("otpauth-migration://offline?data=AA"))
        assertTrue(acceptsLink("OtpAuth-Migration://offline?data=AA"))
    }

    @Test
    fun anHttpsLinkIsRefused() {
        assertFalse(acceptsLink("https://example.com/otpauth://totp/x"))
    }

    @Test
    fun onlyPictureChannelsGetAReminder() {
        for (channel in listOf(TotpChannel.CAMERA, TotpChannel.SHARED_LINK, TotpChannel.TYPED)) {
            for (exportRead in listOf(false, true)) {
                for (codeRead in listOf(false, true)) {
                    assertEquals(channel.name, Reminder.NONE, reminder(channel, exportRead, codeRead))
                }
            }
        }
    }

    @Test
    fun aPictureWithAnExportGetsTheExportReminder() {
        for (channel in listOf(TotpChannel.GALLERY, TotpChannel.SHARED_IMAGE)) {
            assertEquals(channel.name, Reminder.EXPORT, reminder(channel, exportRead = true, codeRead = false))
            assertEquals(channel.name, Reminder.EXPORT, reminder(channel, exportRead = true, codeRead = true))
        }
    }

    @Test
    fun aPictureWithASingleCodeGetsTheCodeReminder() {
        for (channel in listOf(TotpChannel.GALLERY, TotpChannel.SHARED_IMAGE)) {
            assertEquals(channel.name, Reminder.CODE, reminder(channel, exportRead = false, codeRead = true))
        }
    }

    @Test
    fun aPictureThatAddedNothingGetsNoReminder() {
        for (channel in listOf(TotpChannel.GALLERY, TotpChannel.SHARED_IMAGE)) {
            assertEquals(channel.name, Reminder.NONE, reminder(channel, exportRead = false, codeRead = false))
        }
    }

    @Test
    fun aCompleteCollectionEndsInTheConfirmationWithTheSkipCounts() {
        val end = severalEnd(
            Progress(done = 2, size = 2, reminder = Reminder.EXPORT),
            listOf(PictureOutcome.COLLECTED, PictureOutcome.SINGLE_CODE, PictureOutcome.COLLECTED, PictureOutcome.OTHER, PictureOutcome.OTHER),
        )
        assertTrue(end is SeveralEnd.Confirm)
        end as SeveralEnd.Confirm
        assertEquals(1, end.skippedSingle)
        assertEquals(2, end.skippedOther)
    }

    @Test
    fun anIncompleteCollectionShowsItsProgressWithTheSkipCounts() {
        val end = severalEnd(
            Progress(done = 1, size = 3, reminder = Reminder.EXPORT),
            listOf(PictureOutcome.SINGLE_CODE, PictureOutcome.COLLECTED, PictureOutcome.OTHER, PictureOutcome.SINGLE_CODE),
        )
        val state = (end as SeveralEnd.Show).state
        assertTrue(state is ScanState.Collected)
        state as ScanState.Collected
        assertEquals(1, state.done)
        assertEquals(3L, state.size)
        assertEquals(Reminder.EXPORT, state.reminder)
        assertEquals(2, state.skippedSingle)
        assertEquals(1, state.skippedOther)
    }

    @Test
    fun withoutACollectionOnlyTheSkippedPicturesShow() {
        val end = severalEnd(null, listOf(PictureOutcome.SINGLE_CODE, PictureOutcome.OTHER, PictureOutcome.OTHER))
        val state = (end as SeveralEnd.Show).state
        assertTrue(state is ScanState.Skipped)
        state as ScanState.Skipped
        assertEquals(1, state.skippedSingle)
        assertEquals(2, state.skippedOther)
    }

    @Test
    fun anEarlierIncompleteCollectionShowsItsProgressAfterAPickWithoutAnExportPart() {
        // Part 1 by camera from a picture earlier; this pick held only single codes and other pictures.
        val end = severalEnd(
            Progress(done = 1, size = 2, reminder = Reminder.EXPORT),
            listOf(PictureOutcome.SINGLE_CODE, PictureOutcome.OTHER),
        )
        val state = (end as SeveralEnd.Show).state
        assertTrue(state is ScanState.Collected)
        state as ScanState.Collected
        assertEquals(Reminder.EXPORT, state.reminder)
        assertEquals(1, state.skippedSingle)
        assertEquals(1, state.skippedOther)
        assertFalse(Progress(1, 2, Reminder.NONE).complete)
    }
}
