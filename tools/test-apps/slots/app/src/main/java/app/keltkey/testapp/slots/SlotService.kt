package app.keltkey.testapp.slots

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * After the start delay, creates one EC P-256 key without user authentication (on StrongBox or in the TEE) and opens
 * one `Signature.initSign` operation on it, which it holds unfinished until *Stop* (app-check-on-use §15.2).
 */
class SlotService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    /** The held operation: never finished, only dropped by Stop. */
    private var held: Signature? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val strongBox = intent?.getBooleanExtra(EXTRA_STRONGBOX, true) ?: true
        val delaySeconds = intent?.getIntExtra(EXTRA_DELAY, 6) ?: 6
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        report("waiting $delaySeconds s (${if (strongBox) "StrongBox" else "TEE"})")
        handler.postDelayed({ Thread { occupy(strongBox) }.start() }, delaySeconds * 1000L)
        return START_NOT_STICKY
    }

    private fun occupy(strongBox: Boolean) {
        val alias = "slot-" + (if (strongBox) "strongbox" else "tee")
        try {
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setIsStrongBoxBacked(strongBox)
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").run {
                initialize(spec)
                generateKeyPair()
            }
            val key = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(alias, null) as PrivateKey
            held = Signature.getInstance("SHA256withECDSA").apply { initSign(key) }
            report("holding one operation on $alias")
        } catch (e: Exception) {
            Log.w(TAG, "initSign failed on $alias", e)
            report("failed on $alias: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        report("the short service timed out; operation dropped")
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        held = null
        report("stopped")
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Held operation", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Holding a Keystore operation")
            .build()
    }

    companion object {
        private const val TAG = "KeltKeySlots"
        private const val CHANNEL = "slots"
        private const val EXTRA_STRONGBOX = "strongbox"
        private const val EXTRA_DELAY = "delay"

        /** The last status line; the activity shows it. */
        @Volatile
        var status: String = "idle"
            private set

        private fun report(line: String) {
            Log.i(TAG, line)
            status = line
        }

        fun start(context: Context, strongBox: Boolean, delaySeconds: Int) {
            context.startForegroundService(
                Intent(context, SlotService::class.java).putExtra(EXTRA_STRONGBOX, strongBox).putExtra(EXTRA_DELAY, delaySeconds),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, SlotService::class.java))
        }
    }
}
