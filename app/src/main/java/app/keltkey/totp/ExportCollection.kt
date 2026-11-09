package app.keltkey.totp

import app.keltkey.data.TotpChannel
import app.keltkey.keystore.KeyKind
import app.keltkey.keystore.of
import java.util.TreeMap

/** One entry of a collected part, with the channel its part came through (saved with the entry, totp-codes T35). */
class CollectedEntry(val entry: MigrationEntry, val channel: TotpChannel)

/** What [ExportCollection.collect] did with a part (import-confirmation §2). */
sealed interface Collect {
    val collection: ExportCollection

    /** The part was added; [replaced] is true when it replaced another collection (whose secrets are zeroed). */
    class Added(override val collection: ExportCollection, val replaced: Boolean) : Collect

    /** The part's index was already read; the part's secrets are zeroed, the collection is unchanged. */
    class Duplicate(override val collection: ExportCollection) : Collect
}

/**
 * The parts of one Google Authenticator export read so far, with their secrets (import-confirmation M3, T3, §2).
 * It owns the secrets until the confirmed import or until it is abandoned; [destroy] zeroes all of them (I3).
 * A complete collection never takes another part, so the confirmed set cannot change (I2). Pure Kotlin, JVM-tested.
 * Main thread only.
 */
class ExportCollection private constructor(
    val id: String,
    /** 64-bit on purpose, as read from the export (see [MigrationPart]). */
    val batchId: Long,
    /** 64-bit on purpose, as read from the export (see [MigrationPart]). */
    val size: Long,
    private val trackable: Boolean,
) {
    private val parts = TreeMap<Long, Pair<MigrationPart, TotpChannel>>()

    var destroyed: Boolean = false
        private set

    val done: Int get() = parts.size
    val complete: Boolean get() = parts.size >= size

    /** The channel of every part. */
    val channels: Set<TotpChannel> get() = parts.values.mapTo(LinkedHashSet()) { it.second }

    /** Every entry, in part index order, then in the part's order. */
    val entries: List<CollectedEntry>
        get() = parts.values.flatMap { (part, channel) -> part.entries.map { CollectedEntry(it, channel) } }

    /** The entries to import: kind TOTP with a secret (import-confirmation M2). */
    val importable: List<CollectedEntry>
        get() = entries.filter { it.entry.kind == MigrationEntry.Kind.TOTP && it.entry.secret != null }

    /** Every other entry, in the same order. */
    val ignored: List<MigrationEntry>
        get() = entries.filterNot { it.entry.kind == MigrationEntry.Kind.TOTP && it.entry.secret != null }.map { it.entry }

    /** The key kinds of [importable]. */
    val kinds: Set<KeyKind> get() = importable.mapTo(LinkedHashSet()) { KeyKind.of(it.entry.algorithm) }

    /** Zeroes every secret of every part; idempotent. */
    fun destroy() {
        destroyed = true
        parts.values.forEach { (part, _) -> part.destroySecrets() }
    }

    companion object {
        /**
         * Adds [part] to [current] or starts a new collection with it (import-confirmation §2, rules 1–4; the batch
         * rules of totp-codes §7.3 without an import). A duplicate part and a replaced collection are zeroed.
         */
        fun collect(current: ExportCollection?, part: MigrationPart, channel: TotpChannel, newId: () -> String): Collect {
            require(channel != TotpChannel.TYPED) { "an export is never typed" }
            val live = current?.takeUnless { it.destroyed }
            if (live != null && part.isTrackable && live.trackable &&
                live.batchId == part.batchId && live.size == part.batchSize
            ) {
                if (live.parts.containsKey(part.batchIndex)) {
                    part.destroySecrets()
                    return Collect.Duplicate(live)
                }
                live.parts[part.batchIndex] = part to channel
                return Collect.Added(live, replaced = false)
            }
            live?.destroy()
            val created = ExportCollection(newId(), part.batchId, part.batchSize, part.isTrackable)
            created.parts[part.batchIndex] = part to channel
            return Collect.Added(created, replaced = live != null)
        }

        private fun MigrationPart.destroySecrets() = entries.forEach { it.secret?.destroy() }
    }
}
