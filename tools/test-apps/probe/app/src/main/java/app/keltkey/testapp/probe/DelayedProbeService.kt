package app.keltkey.testapp.probe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Waits 15 s, then asks for each rpId one after another, while holding a short foreground service, so the probe
 * asks while another app (KeltKey's Check dialog) is in front (device check 335).
 */
class DelayedProbeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val keltkey = intent?.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val rpIds = intent?.getStringArrayListExtra(EXTRA_RP_IDS).orEmpty()
        val origin = intent?.getStringExtra(EXTRA_ORIGIN)
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        Probe.note("after 15 s: waiting for ${rpIds.size} rpIds")
        scope.launch {
            delay(15_000)
            for (rpId in rpIds) Probe.ask(this@DelayedProbeService, keltkey, rpId, origin)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Probe.note("after 15 s: the short service timed out")
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Delayed probe", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("Probe asks in 15 s")
            .build()
    }

    companion object {
        private const val CHANNEL = "delayed_probe"
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_RP_IDS = "rp_ids"
        private const val EXTRA_ORIGIN = "origin"

        fun start(context: Context, keltkeyPackage: String, rpIds: List<String>, origin: String?) {
            val intent = Intent(context, DelayedProbeService::class.java)
                .putExtra(EXTRA_PACKAGE, keltkeyPackage)
                .putStringArrayListExtra(EXTRA_RP_IDS, ArrayList(rpIds))
                .putExtra(EXTRA_ORIGIN, origin)
            context.startForegroundService(intent)
        }
    }
}
