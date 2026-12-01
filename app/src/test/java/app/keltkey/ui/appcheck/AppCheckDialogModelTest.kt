package app.keltkey.ui.appcheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** The Check dialog's pure logic (app-check-on-use M12, T10, §7.3). */
class AppCheckDialogModelTest {

    private val sites = listOf("b.example", "a.example", "c.example")
    private val explain = AppCheckDialogModel.Explain(sites, more = false)

    @Test
    fun theHintFromTwoSitesAndTheSevereWarningFromFourOrBeyondTheCap() {
        assertEquals(DialogWarning.NONE, warningFor(1, more = false))
        assertEquals(DialogWarning.HINT, warningFor(2, more = false))
        assertEquals(DialogWarning.HINT, warningFor(3, more = false))
        assertEquals(DialogWarning.SEVERE, warningFor(4, more = false))
        assertEquals(DialogWarning.SEVERE, warningFor(64, more = false))
        for (n in listOf(1, 2, 3, 64)) assertEquals(DialogWarning.SEVERE, warningFor(n, more = true))
    }

    @Test
    fun downloadThenOutcomesGiveTheResultsInTheSnapshotsOrder() {
        val working = next(explain, AppCheckEvent.Download)
        assertEquals(AppCheckDialogModel.Working(sites, more = false), working)
        val outcomes = mapOf(
            "a.example" to SiteResult.NOT_LINKED,
            "c.example" to SiteResult.UNAVAILABLE,
            "b.example" to SiteResult.LINKED,
        )
        assertEquals(
            AppCheckDialogModel.Results(
                listOf("b.example" to SiteResult.LINKED, "a.example" to SiteResult.NOT_LINKED, "c.example" to SiteResult.UNAVAILABLE),
            ),
            next(working, AppCheckEvent.Outcomes(outcomes)),
        )
    }

    @Test
    fun aSiteWithoutAnOutcomeCountsAsUnavailable() {
        val results = next(AppCheckDialogModel.Working(listOf("a.example"), false), AppCheckEvent.Outcomes(emptyMap()))
        assertEquals(AppCheckDialogModel.Results(listOf("a.example" to SiteResult.UNAVAILABLE)), results)
    }

    @Test
    fun linkedAndNotLinkedSitesLeaveAndAFailedSiteStaysPending() {
        val results = listOf(
            "a.example" to SiteResult.LINKED,
            "b.example" to SiteResult.NOT_LINKED,
            "c.example" to SiteResult.UNAVAILABLE,
        )
        assertEquals(setOf("a.example", "b.example"), leaving(results))
        assertEquals(emptySet<String>(), leaving(listOf("c.example" to SiteResult.UNAVAILABLE)))
    }

    @Test
    fun rejectFromExplainCloses() {
        assertNull(next(explain, AppCheckEvent.Reject))
    }

    @Test
    fun closeClosesEveryState() {
        assertNull(next(explain, AppCheckEvent.Close))
        assertNull(next(AppCheckDialogModel.Working(sites, false), AppCheckEvent.Close))
        assertNull(next(AppCheckDialogModel.Results(listOf("a.example" to SiteResult.LINKED)), AppCheckEvent.Close))
        assertNull(next(null, AppCheckEvent.Close))
    }

    @Test
    fun otherEventsLeaveTheStateAsItIs() {
        val working = AppCheckDialogModel.Working(sites, false)
        val results = AppCheckDialogModel.Results(listOf("a.example" to SiteResult.LINKED))
        assertSame(working, next(working, AppCheckEvent.Download))
        assertSame(working, next(working, AppCheckEvent.Reject))          // no Reject while downloading
        assertSame(results, next(results, AppCheckEvent.Download))
        assertSame(results, next(results, AppCheckEvent.Reject))
        assertSame(explain, next(explain, AppCheckEvent.Outcomes(emptyMap())))
        assertNull(next(null, AppCheckEvent.Download))
    }
}
