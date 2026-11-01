package net.keltsch.keltkey.ui.codes

import net.keltsch.keltkey.data.TotpChannel
import net.keltsch.keltkey.totp.ImportReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure rules for received pictures and links (totp-codes §7.7, T31, T33, T34, M42). */
class ReceivedRulesTest {

    private val own = "net.keltsch.keltkey"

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
    fun severalReportSumsTheImportReports() {
        val report = severalReport(
            listOf(ImportReport(saved = 3, hotp = 1, invalid = 0), ImportReport(saved = 2, hotp = 0, invalid = 2)),
            listOf(PictureOutcome.IMPORTED, PictureOutcome.IMPORTED),
            batchDone = 2,
            batchSize = 2,
            reminder = Reminder.EXPORT,
        )
        assertEquals(5, report.saved)
        assertEquals(1, report.hotp)
        assertEquals(2, report.invalid)
        assertEquals(Reminder.EXPORT, report.reminder)
    }

    @Test
    fun severalReportCountsTheSkippedPictures() {
        val report = severalReport(
            listOf(ImportReport(saved = 1, hotp = 0, invalid = 0)),
            listOf(
                PictureOutcome.SINGLE_CODE,
                PictureOutcome.IMPORTED,
                PictureOutcome.OTHER,
                PictureOutcome.SINGLE_CODE,
                PictureOutcome.OTHER,
                PictureOutcome.OTHER,
            ),
            batchDone = 1,
            batchSize = 3,
            reminder = Reminder.EXPORT,
        )
        assertEquals(2, report.skippedSingle)
        assertEquals(3, report.skippedOther)
        assertEquals(1, report.done)
        assertEquals(3, report.size)
        assertFalse(report.complete)
    }

    @Test
    fun aReportWithoutATrackedBatchIsComplete() {
        val report = severalReport(
            emptyList(),
            listOf(PictureOutcome.SINGLE_CODE, PictureOutcome.OTHER),
            batchDone = 0,
            batchSize = 0,
            reminder = Reminder.NONE,
        )
        assertTrue(report.complete)
        assertEquals(0, report.saved)
    }
}
