package app.keltkey.totp

import app.keltkey.data.TotpChannel
import app.keltkey.keystore.KeyKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The collection of an export's parts (import-confirmation §2, T3; I2, I3). */
class ExportCollectionTest {

    private var ids = 0
    private val newId = { "export-${++ids}" }

    private fun totp(name: String, alg: TotpAlgorithm = TotpAlgorithm.SHA1) =
        MigrationEntry(MigrationEntry.Kind.TOTP, TotpSecret(ByteArray(10) { 7 }, alg), name, "", alg, 6)

    private fun rejected(name: String, kind: MigrationEntry.Kind) =
        MigrationEntry(kind, null, name, "", TotpAlgorithm.SHA1, 6)

    private fun part(index: Long, vararg entries: MigrationEntry, size: Long = 3, batchId: Long = 42) =
        MigrationPart(entries.toList(), size, index, batchId)

    private fun secretsOf(p: MigrationPart) = p.entries.mapNotNull { it.secret }

    private fun added(r: Collect): ExportCollection {
        assertTrue(r is Collect.Added)
        return r.collection
    }

    @Test
    fun aTrackablePartStartsACollection() {
        val r = ExportCollection.collect(null, part(0, totp("a")), TotpChannel.CAMERA, newId)
        val c = added(r)
        assertFalse((r as Collect.Added).replaced)
        assertEquals("export-1", c.id)
        assertEquals(42L, c.batchId)
        assertEquals(3L, c.size)
        assertEquals(1, c.done)
        assertFalse(c.complete)
        assertEquals(setOf(TotpChannel.CAMERA), c.channels)
    }

    @Test
    fun morePartsOfTheSameBatchRaiseDone() {
        val c = added(ExportCollection.collect(null, part(0, totp("a")), TotpChannel.CAMERA, newId))
        val r2 = ExportCollection.collect(c, part(2, totp("c")), TotpChannel.GALLERY, newId)
        assertSame(c, added(r2))
        assertFalse((r2 as Collect.Added).replaced)
        assertEquals(2, c.done)
        assertFalse(c.complete)
        assertSame(c, added(ExportCollection.collect(c, part(1, totp("b")), TotpChannel.CAMERA, newId)))
        assertEquals(3, c.done)
        assertTrue(c.complete)
        assertEquals(setOf(TotpChannel.CAMERA, TotpChannel.GALLERY), c.channels)
        assertEquals(listOf("a", "b", "c"), c.entries.map { it.entry.issuer })
        assertEquals(listOf(TotpChannel.CAMERA, TotpChannel.CAMERA, TotpChannel.GALLERY), c.entries.map { it.channel })
        assertEquals(1, ids)
    }

    @Test
    fun aDuplicateIndexIsZeroedAndLeavesTheCollectionUnchanged() {
        val first = part(0, totp("a"))
        val c = added(ExportCollection.collect(null, first, TotpChannel.CAMERA, newId))
        val again = part(0, totp("a"))
        val r = ExportCollection.collect(c, again, TotpChannel.CAMERA, newId)
        assertTrue(r is Collect.Duplicate)
        assertSame(c, r.collection)
        assertEquals(1, c.done)
        assertTrue(secretsOf(again).all { it.isDestroyed })
        assertFalse(secretsOf(first).any { it.isDestroyed })
    }

    @Test
    fun aPartOfAnotherBatchReplacesTheCollectionAndZeroesIt() {
        val old = part(0, totp("a"))
        val c = added(ExportCollection.collect(null, old, TotpChannel.CAMERA, newId))
        val r = ExportCollection.collect(c, part(0, totp("x"), batchId = 99), TotpChannel.SHARED_LINK, newId)
        val n = added(r)
        assertTrue((r as Collect.Added).replaced)
        assertNotSame(c, n)
        assertEquals("export-2", n.id)
        assertTrue(c.destroyed)
        assertTrue(secretsOf(old).all { it.isDestroyed })
        assertFalse(n.destroyed)
    }

    /** Batch id and size are 64-bit on purpose (see `MigrationPart`): values equal only in their low 32 bits do not match. */
    @Test
    fun batchIdAndSizeAreComparedWithAll64Bits() {
        val c = added(ExportCollection.collect(null, part(0, totp("a"), size = 2, batchId = 2), TotpChannel.CAMERA, newId))
        val otherId = ExportCollection.collect(c, part(1, totp("b"), size = 2, batchId = 4294967298L), TotpChannel.CAMERA, newId)
        assertTrue((otherId as Collect.Added).replaced)
        assertFalse(otherId.collection.complete)

        val d = added(ExportCollection.collect(null, part(0, totp("c"), size = 2, batchId = 7), TotpChannel.CAMERA, newId))
        val otherSize = ExportCollection.collect(d, part(1, totp("d"), size = 4294967298L, batchId = 7), TotpChannel.CAMERA, newId)
        assertTrue((otherSize as Collect.Added).replaced)
        assertFalse(otherSize.collection.complete)
    }

    @Test
    fun aPartOfTheSameIdButAnotherSizeIsAnotherExport() {
        val c = added(ExportCollection.collect(null, part(0, totp("a")), TotpChannel.CAMERA, newId))
        val r = ExportCollection.collect(c, part(1, totp("b"), size = 4), TotpChannel.CAMERA, newId)
        assertTrue((r as Collect.Added).replaced)
        assertTrue(c.destroyed)
    }

    @Test
    fun anUntrackablePartIsCompleteAtOnceAndReplacesATrackedOne() {
        val c = added(ExportCollection.collect(null, part(0, totp("a")), TotpChannel.CAMERA, newId))
        val r = ExportCollection.collect(c, part(0, totp("u"), size = 1, batchId = 0), TotpChannel.SHARED_LINK, newId)
        val u = added(r)
        assertTrue((r as Collect.Added).replaced)
        assertTrue(c.destroyed)
        assertTrue(u.complete)
        assertEquals(1, u.done)
        // A second untrackable part is another export, never a duplicate.
        val r2 = ExportCollection.collect(u, part(0, totp("u"), size = 1, batchId = 0), TotpChannel.SHARED_LINK, newId)
        assertTrue((r2 as Collect.Added).replaced)
        assertTrue(u.destroyed)
    }

    @Test
    fun aCompleteCollectionReturnsDuplicateForEveryPartOfItsBatch() {
        var c = added(ExportCollection.collect(null, part(0, totp("a"), size = 2), TotpChannel.CAMERA, newId))
        c = added(ExportCollection.collect(c, part(1, totp("b"), size = 2), TotpChannel.CAMERA, newId))
        assertTrue(c.complete)
        val before = c.entries.map { it.entry }
        for (i in 0L until 2L) {
            val p = part(i, totp("z"), size = 2)
            val r = ExportCollection.collect(c, p, TotpChannel.GALLERY, newId)
            assertTrue(r is Collect.Duplicate)
            assertTrue(secretsOf(p).all { it.isDestroyed })
        }
        assertEquals(before, c.entries.map { it.entry })
        assertEquals(setOf(TotpChannel.CAMERA), c.channels)
    }

    @Test
    fun aDestroyedCollectionCountsAsNone() {
        val c = added(ExportCollection.collect(null, part(0, totp("a")), TotpChannel.CAMERA, newId))
        c.destroy()
        val r = ExportCollection.collect(c, part(1, totp("b")), TotpChannel.CAMERA, newId)
        assertFalse((r as Collect.Added).replaced)
        assertNotSame(c, r.collection)
        assertEquals(1, r.collection.done)
    }

    @Test
    fun importableAndIgnoredSplitByKindInIndexOrder() {
        var c = added(
            ExportCollection.collect(
                null,
                part(1, rejected("h", MigrationEntry.Kind.HOTP), totp("b"), size = 2),
                TotpChannel.GALLERY,
                newId,
            ),
        )
        c = added(
            ExportCollection.collect(
                c,
                part(0, totp("a"), rejected("s", MigrationEntry.Kind.BAD_SECRET), size = 2),
                TotpChannel.CAMERA,
                newId,
            ),
        )
        assertEquals(listOf("a", "b"), c.importable.map { it.entry.issuer })
        assertEquals(listOf(TotpChannel.CAMERA, TotpChannel.GALLERY), c.importable.map { it.channel })
        assertEquals(listOf("s", "h"), c.ignored.map { it.issuer })
        assertEquals(listOf("a", "s", "h", "b"), c.entries.map { it.entry.issuer })
    }

    @Test
    fun kindsAreThoseOfTheEntriesToImport() {
        val c = added(
            ExportCollection.collect(
                null,
                part(
                    0,
                    totp("a", TotpAlgorithm.SHA256),
                    totp("b", TotpAlgorithm.SHA256),
                    totp("c", TotpAlgorithm.SHA512),
                    rejected("h", MigrationEntry.Kind.HOTP),
                    size = 1,
                ),
                TotpChannel.SHARED_IMAGE,
                newId,
            ),
        )
        assertEquals(setOf(KeyKind.HMAC_SHA256, KeyKind.HMAC_SHA512), c.kinds)
    }

    @Test
    fun destroyZeroesEverythingAndIsIdempotent() {
        val p0 = part(0, totp("a"), totp("b"))
        val p1 = part(1, totp("c"))
        var c = added(ExportCollection.collect(null, p0, TotpChannel.CAMERA, newId))
        c = added(ExportCollection.collect(c, p1, TotpChannel.CAMERA, newId))
        c.destroy()
        assertTrue(c.destroyed)
        assertTrue((secretsOf(p0) + secretsOf(p1)).all { it.isDestroyed })
        c.destroy()
        assertTrue(c.destroyed)
    }

    @Test(expected = IllegalArgumentException::class)
    fun typedThrows() {
        ExportCollection.collect(null, part(0, totp("a")), TotpChannel.TYPED, newId)
    }
}
