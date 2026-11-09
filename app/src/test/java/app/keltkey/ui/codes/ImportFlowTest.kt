package app.keltkey.ui.codes

import app.keltkey.data.TotpChannel
import app.keltkey.totp.ExportCollection
import app.keltkey.totp.MigrationEntry
import app.keltkey.totp.MigrationPart
import app.keltkey.totp.TotpAlgorithm
import app.keltkey.totp.TotpSecret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The import screen's state rules (import-confirmation §4.1, T1, T11). */
class ImportFlowTest {

    private fun totp(issuer: String, user: String) =
        MigrationEntry(MigrationEntry.Kind.TOTP, TotpSecret(ByteArray(10) { 3 }, TotpAlgorithm.SHA1), issuer, user, TotpAlgorithm.SHA1, 6)

    private fun rejected(issuer: String, user: String, kind: MigrationEntry.Kind) =
        MigrationEntry(kind, null, issuer, user, TotpAlgorithm.SHA1, 6)

    private fun collection(vararg entries: MigrationEntry, channel: TotpChannel = TotpChannel.SHARED_LINK): ExportCollection =
        ExportCollection.collect(null, MigrationPart(entries.toList(), 1L, 0L, 0L), channel) { "export-7" }.collection

    private fun confirmOf(toImport: Int) = ImportState.Confirm(
        "export-1",
        List(toImport) { ImportName("n$it", "") },
        emptyList(),
        Reminder.NONE,
        0,
        0,
    )

    @Test
    fun confirmNamesByDefaultCodeNameAndCarriesTheCountsAndTheId() {
        val c = collection(
            totp("Alpha", "alpha@example.com"),
            totp("", "bob"),
            totp("", ""),
            rejected("Counter", "c", MigrationEntry.Kind.HOTP),
            rejected("", "nine", MigrationEntry.Kind.UNSUPPORTED_DIGITS),
        )
        val s = ImportFlow.confirm(c, skippedSingle = 2, skippedOther = 1)
        assertEquals("export-7", s.id)
        assertEquals(listOf("Alpha", "bob", ""), s.toImport.map { it.name })
        assertEquals(listOf("alpha@example.com", "bob", ""), s.toImport.map { it.userName })
        assertEquals(listOf("Counter", "nine"), s.ignored.map { it.name })
        assertEquals(listOf("c", "nine"), s.ignored.map { it.userName })
        assertEquals(listOf(IgnoreReason.HOTP, IgnoreReason.DIGITS), s.ignored.map { it.reason })
        assertEquals(2, s.skippedSingle)
        assertEquals(1, s.skippedOther)
        assertEquals(Reminder.NONE, s.reminder)
    }

    @Test
    fun confirmOfAPictureExportHasTheExportReminder() {
        val s = ImportFlow.confirm(collection(totp("A", ""), channel = TotpChannel.GALLERY), 0, 0)
        assertEquals(Reminder.EXPORT, s.reminder)
    }

    @Test
    fun oneReasonPerKindAndNoneForTotp() {
        assertNull(ImportFlow.reason(MigrationEntry.Kind.TOTP))
        assertEquals(IgnoreReason.HOTP, ImportFlow.reason(MigrationEntry.Kind.HOTP))
        assertEquals(IgnoreReason.UNKNOWN_TYPE, ImportFlow.reason(MigrationEntry.Kind.UNKNOWN_TYPE))
        assertEquals(IgnoreReason.ALGORITHM, ImportFlow.reason(MigrationEntry.Kind.UNSUPPORTED_ALGORITHM))
        assertEquals(IgnoreReason.DIGITS, ImportFlow.reason(MigrationEntry.Kind.UNSUPPORTED_DIGITS))
        assertEquals(IgnoreReason.SECRET, ImportFlow.reason(MigrationEntry.Kind.BAD_SECRET))
    }

    @Test
    fun theReminderIsExportExactlyWhenAPictureChannelIsAmongTheChannels() {
        assertEquals(Reminder.NONE, ImportFlow.reminder(emptySet()))
        assertEquals(Reminder.NONE, ImportFlow.reminder(setOf(TotpChannel.CAMERA, TotpChannel.SHARED_LINK)))
        assertEquals(Reminder.EXPORT, ImportFlow.reminder(setOf(TotpChannel.CAMERA, TotpChannel.GALLERY)))
        assertEquals(Reminder.EXPORT, ImportFlow.reminder(setOf(TotpChannel.SHARED_IMAGE)))
    }

    @Test
    fun promptRequestOnlyForAConfirmWithCodesWhileNotBusy() {
        val p = ImportFlow.promptRequest(confirmOf(2), busy = false)
        assertNotNull(p)
        assertEquals("export-1", p!!.id)
        assertEquals(2, p.count)
        assertNull(ImportFlow.promptRequest(null, busy = false))
        assertNull(ImportFlow.promptRequest(ImportState.Importing(2, Reminder.NONE), busy = false))
        assertNull(ImportFlow.promptRequest(ImportState.Done(2, 0, Reminder.NONE), busy = false))
        assertNull(ImportFlow.promptRequest(confirmOf(0), busy = false))
        assertNull(ImportFlow.promptRequest(confirmOf(2), busy = true))
    }

    @Test
    fun acceptsOnlyWhenAllThreeIdsAreEqual() {
        val s = confirmOf(1)
        assertTrue(ImportFlow.accepts(s, "export-1", "export-1"))
        assertFalse(ImportFlow.accepts(s, "export-2", "export-1"))
        assertFalse(ImportFlow.accepts(s, "export-1", "export-2"))
        assertFalse(ImportFlow.accepts(s, null, "export-1"))
        assertFalse(ImportFlow.accepts(null, "export-1", "export-1"))
        assertFalse(ImportFlow.accepts(ImportState.Importing(1, Reminder.NONE), "export-1", "export-1"))
        assertFalse(ImportFlow.accepts(ImportState.Done(1, 0, Reminder.NONE), "export-1", "export-1"))
    }
}
