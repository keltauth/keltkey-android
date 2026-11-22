package app.keltkey.ui.credentials

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Snackbar marker, the site list, the count and the ticks of the list of missing site icons (network-on-request M2, M5, T1, T3, §3.3). */
class PasskeyIconOfferTest {

    private fun candidate(
        id: String,
        rpId: String,
        hasIcon: Boolean = false,
        inTrash: Boolean = false,
        hasKey: Boolean = true,
    ) = OfferCandidate(id, rpId, hasIcon, inTrash, hasKey)

    @Test
    fun snackbarDueOnlyWhilePasskeysWereAddedSinceItEnded() {
        assertFalse(snackbarDue(0, 0))
        assertTrue(snackbarDue(1, 0))
        assertFalse(snackbarDue(3, 3))
    }

    @Test
    fun excludesTrashBrokenAndWithIcon() {
        val sites = iconOfferSites(
            listOf(
                candidate("a", "trash.example", inTrash = true),
                candidate("b", "broken.example", hasKey = false),
                candidate("c", "icon.example", hasIcon = true),
                candidate("d", "ok.example"),
            ),
        )
        assertEquals(listOf("ok.example"), sites.map { it.rpId })
        assertEquals(listOf("d"), sites.single().credentialIds)
    }

    @Test
    fun groupsOneSiteWithAllItsIdsAndSortsByRpId() {
        val sites = iconOfferSites(
            listOf(
                candidate("z1", "zeta.example"),
                candidate("a1", "alpha.example"),
                candidate("z2", "zeta.example"),
            ),
        )
        assertEquals(listOf("alpha.example", "zeta.example"), sites.map { it.rpId })
        assertEquals(listOf("z1", "z2"), sites[1].credentialIds)
    }

    @Test
    fun noEligibleCandidateGivesAnEmptyList() {
        assertTrue(iconOfferSites(emptyList()).isEmpty())
        assertTrue(iconOfferSites(listOf(candidate("a", "x.example", hasIcon = true))).isEmpty())
    }

    @Test
    fun missingCountCountsPasskeysNotSites() {
        val sites = iconOfferSites(
            listOf(candidate("a1", "a.example"), candidate("a2", "a.example"), candidate("b1", "b.example")),
        )
        assertEquals(3, missingCount(sites))
        assertEquals(0, missingCount(emptyList()))
    }

    private val three = iconOfferSites(
        listOf(candidate("a", "a.example"), candidate("b", "b.example"), candidate("c", "c.example")),
    )

    @Test
    fun allStateGivesAllNoneAndSome() {
        assertEquals(AllState.ALL, allState(three, setOf("a.example", "b.example", "c.example")))
        assertEquals(AllState.NONE, allState(three, emptySet()))
        assertEquals(AllState.SOME, allState(three, setOf("b.example")))
    }

    @Test
    fun allStateIgnoresAnRpIdNotInTheList() {
        assertEquals(AllState.NONE, allState(three, setOf("other.example")))
        assertEquals(AllState.ALL, allState(three, setOf("a.example", "b.example", "c.example", "other.example")))
    }

    @Test
    fun toggleAllClearsFromAllAndTicksEverySiteOtherwise() {
        val every = setOf("a.example", "b.example", "c.example")
        assertEquals(emptySet<String>(), toggleAll(three, every))
        assertEquals(every, toggleAll(three, emptySet()))
        assertEquals(every, toggleAll(three, setOf("a.example")))
    }

    @Test
    fun toggleSiteRemovesATickedAndAddsAnUntickedRpId() {
        assertEquals(setOf("b.example"), toggleSite(setOf("a.example", "b.example"), "a.example"))
        assertEquals(setOf("a.example", "c.example"), toggleSite(setOf("a.example"), "c.example"))
    }
}
