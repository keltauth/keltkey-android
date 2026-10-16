package net.keltsch.keltkey.data

import net.keltsch.keltkey.keystore.SecurityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the trash's time rules (passkey-trash M2, M8): the 30-day expiry the purge applies and
 * the countdown the UI shows. Both are pure, so these are JVM tests.
 */
class TrashTest {

    private val deletedAt = 1_000_000_000_000L

    /** [now] such that exactly [left] millis remain until the purge. */
    private fun nowWithLeft(left: Long) = deletedAt + TRASH_GRACE_MILLIS - left

    @Test
    fun notExpiredOneMillisecondBeforeThirtyDays() {
        assertFalse(isExpired(deletedAt, deletedAt + TRASH_GRACE_MILLIS - 1))
    }

    @Test
    fun expiredAtExactlyThirtyDays() {
        assertTrue(isExpired(deletedAt, deletedAt + TRASH_GRACE_MILLIS))
    }

    @Test
    fun expiredOneMillisecondAfterThirtyDays() {
        assertTrue(isExpired(deletedAt, deletedAt + TRASH_GRACE_MILLIS + 1))
    }

    @Test
    fun noCountdownOutsideTheTrash() {
        assertNull(scheduledDeletion(null, deletedAt))
    }

    @Test
    fun aFreshDeletionReadsTwentyNineDays() {
        assertEquals(Countdown.Days(29), scheduledDeletion(deletedAt, deletedAt + 1))
    }

    @Test
    fun atTheMomentOfDeletionThirtyDaysRemain() {
        assertEquals(Countdown.Days(30), scheduledDeletion(deletedAt, deletedAt))
    }

    @Test
    fun exactlyOneDayLeftReadsOneDay() {
        assertEquals(Countdown.Days(1), scheduledDeletion(deletedAt, nowWithLeft(DAY)))
    }

    @Test
    fun justUnderOneDayLeftReadsTwentyThreeHours() {
        assertEquals(Countdown.Hours(23), scheduledDeletion(deletedAt, nowWithLeft(DAY - 1)))
    }

    @Test
    fun exactlyOneHourLeftReadsOneHour() {
        assertEquals(Countdown.Hours(1), scheduledDeletion(deletedAt, nowWithLeft(HOUR)))
    }

    @Test
    fun justUnderOneHourLeftReadsUnderAnHour() {
        assertEquals(Countdown.UnderAnHour, scheduledDeletion(deletedAt, nowWithLeft(HOUR - 1)))
    }

    @Test
    fun nothingLeftReadsUnderAnHour() {
        assertEquals(Countdown.UnderAnHour, scheduledDeletion(deletedAt, nowWithLeft(0)))
    }

    @Test
    fun overdueReadsUnderAnHour() {
        assertEquals(Countdown.UnderAnHour, scheduledDeletion(deletedAt, nowWithLeft(-DAY)))
    }

    @Test
    fun inTrashFollowsDeletedAt() {
        assertFalse(entity(deletedAt = null).inTrash)
        assertTrue(entity(deletedAt = deletedAt).inTrash)
    }

    private fun entity(deletedAt: Long?) = CredentialEntity(
        credentialId = "id",
        keystoreAlias = "alias-id",
        rpId = "example.com",
        rpName = "example.com",
        userHandle = byteArrayOf(1),
        userName = "alice",
        userDisplayName = "Alice",
        createdAt = 0L,
        lastUsedAt = null,
        signCount = 0L,
        securityLevel = SecurityLevel.STRONGBOX,
        aaguid = "00000000-0000-0000-0000-000000000000",
        attestation = AttestationTag.NONE,
        displayName = "example.com",
        icon = null,
        deletedAt = deletedAt,
    )

    private companion object {
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
    }
}
