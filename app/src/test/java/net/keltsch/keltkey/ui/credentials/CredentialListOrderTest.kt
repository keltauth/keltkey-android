package net.keltsch.keltkey.ui.credentials

import net.keltsch.keltkey.data.AttestationTag
import net.keltsch.keltkey.data.CredentialEntity
import net.keltsch.keltkey.keystore.SecurityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Pins the list order (display name, then user label, then creation time; case- and
 * accent-insensitive) and the search filter (display name and domain only, never the user).
 * Both are pure, so these are JVM tests: no Context, no Compose runtime.
 */
class CredentialListOrderTest {

    private val collator = listCollator(Locale.GERMAN)

    private fun sorted(vararg items: CredentialItem) =
        sortForList(items.toList(), UNNAMED, collator).map { it.entity.credentialId }

    @Test
    fun sortsByDisplayNameIgnoringCase() {
        assertEquals(listOf("Alpha", "beta", "gamma"), sorted(item("beta"), item("Alpha"), item("gamma")))
    }

    @Test
    fun umlautsSortWithTheirBaseLetter() {
        assertEquals(
            listOf("Apfel", "Ärzte", "Bank", "Zeta"),
            sorted(item("Zeta"), item("Ärzte"), item("Apfel"), item("Bank")),
        )
    }

    @Test
    fun tiesBreakOnUserLabelThenCreatedAt() {
        assertEquals(
            listOf("alice", "bob"),
            sorted(item("Site", userName = "bob", id = "bob"), item("Site", userName = "alice", id = "alice")),
        )
        assertEquals(
            listOf("early", "late"),
            sorted(item("Site", createdAt = 20L, id = "late"), item("Site", createdAt = 10L, id = "early")),
        )
        assertEquals(
            listOf("alice", "unnamed"),
            sorted(item("Site", userName = "", id = "unnamed"), item("Site", userName = "alice", id = "alice")),
        )
    }

    @Test
    fun blankQueryKeepsEverything() {
        val items = listOf(item("Alpha"), item("Beta"))
        assertSame(items, filterByQuery(items, ""))
        assertSame(items, filterByQuery(items, "   "))
    }

    @Test
    fun matchesDisplayNameSubstringFromTheFirstCharacter() {
        val items = listOf(item("Box", rpId = "b.org"), item("Alpha", rpId = "a.org"))
        assertEquals(listOf("Box"), ids(filterByQuery(items, "x")))
        assertEquals(listOf("Example"), ids(filterByQuery(listOf(item("Example", rpId = "e.org"), item("Other")), " AMP ")))
    }

    @Test
    fun matchesTheDomain() {
        val items = listOf(item("My Bank", rpId = "login.bank.example"), item("Other", rpId = "other.org"))
        assertEquals(listOf("My Bank"), ids(filterByQuery(items, "bank.ex")))
    }

    @Test
    fun doesNotMatchUserNameOrUserDisplayName() {
        val items = listOf(item("Shop", rpId = "shop.org", userName = "alice@mail.com", userDisplayName = "Alice"))
        assertTrue(filterByQuery(items, "alice").isEmpty())
    }

    @Test
    fun ignoresDiacritics() {
        val items = listOf(item("Café Müller"), item("Muller"), item("Other"))
        assertEquals(listOf("Café Müller"), ids(filterByQuery(items, "cafe")))
        assertEquals(listOf("Café Müller", "Muller"), ids(filterByQuery(items, "MULLER")))
        assertEquals(listOf("Café Müller", "Muller"), ids(filterByQuery(items, "Müll")))
    }

    private fun ids(items: List<CredentialItem>) = items.map { it.entity.credentialId }

    private fun item(
        displayName: String,
        rpId: String = "site.test",
        userName: String = "user",
        userDisplayName: String = "",
        createdAt: Long = 0L,
        id: String = displayName,
    ) = CredentialItem(
        CredentialEntity(
            credentialId = id,
            keystoreAlias = "alias-$id",
            rpId = rpId,
            rpName = rpId,
            userHandle = byteArrayOf(1),
            userName = userName,
            userDisplayName = userDisplayName,
            createdAt = createdAt,
            lastUsedAt = null,
            signCount = 0L,
            securityLevel = SecurityLevel.STRONGBOX,
            aaguid = "00000000-0000-0000-0000-000000000000",
            attestation = AttestationTag.NONE,
            displayName = displayName,
            icon = null,
        ),
        hasKey = true,
        icon = null,
    )

    private companion object {
        const val UNNAMED = "Unnamed account"
    }
}
