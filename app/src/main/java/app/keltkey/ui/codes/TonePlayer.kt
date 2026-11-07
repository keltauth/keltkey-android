package app.keltkey.ui.codes

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

/**
 * Plays the three countdown tones (strongbox-self-test M18, T17, §8.3): one static [AudioTrack] per
 * tone, on the accessibility stream, so the tones follow the accessibility volume.
 * [open] runs off the main thread; [play] and [close] on it.
 */
class TonePlayer private constructor(private val tracks: Map<Tone, AudioTrack>) {
    private var playbackFailed = false

    /** Plays [tone] from its start; a failure loses this tone only, logged once per player (T19). */
    fun play(tone: Tone) {
        val track = tracks.getValue(tone)
        try {
            track.stop()
            track.reloadStaticData()
            track.play()
        } catch (e: IllegalStateException) {
            if (!playbackFailed) {
                playbackFailed = true
                Log.w(TAG, "Tones: playback failed (${e.javaClass.simpleName})")
            }
        }
    }

    /** Releases every track. */
    fun close() {
        tracks.values.forEach { it.release() }
    }

    companion object {
        private const val SAMPLE_RATE = 48_000

        /**
         * Builds and loads the three tracks, or returns null and logs WARN `Tones: audio unavailable (…)`
         * when the audio is unavailable; the tracks built so far are released (T19).
         */
        fun open(): TonePlayer? {
            val built = mutableMapOf<Tone, AudioTrack>()
            try {
                for (tone in Tone.entries) {
                    val samples = TonePcm.samples(tone, SAMPLE_RATE)
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        )
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(samples.size * 2)
                        .build()
                    built[tone] = track
                    // A static track is STATE_NO_STATIC_DATA until written; it must be STATE_INITIALIZED after.
                    if (track.write(samples, 0, samples.size) < samples.size ||
                        track.state != AudioTrack.STATE_INITIALIZED
                    ) {
                        return unavailable(built, "write")
                    }
                }
            } catch (e: UnsupportedOperationException) {
                return unavailable(built, e.javaClass.simpleName)
            } catch (e: IllegalArgumentException) {
                return unavailable(built, e.javaClass.simpleName)
            }
            return TonePlayer(built)
        }

        private fun unavailable(built: Map<Tone, AudioTrack>, reason: String): TonePlayer? {
            built.values.forEach { it.release() }
            Log.w(TAG, "Tones: audio unavailable ($reason)")
            return null
        }

        private const val TAG = "KeltKey"
    }
}
