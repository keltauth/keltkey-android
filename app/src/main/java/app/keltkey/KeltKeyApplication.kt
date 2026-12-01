package app.keltkey

import android.app.Application
import android.content.Context
import android.util.Log
import app.keltkey.provider.AppCheckNotifier

class KeltKeyApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    /**
     * The probe of release-without-logging M18, T13: what this process's start-up `Log.i` returned. A release without
     * logging removes the call and puts 0 here (T4); a build that logs writes the line and gets the bytes written.
     * A spot check only: the code scan `checkReleaseNoLogging` is the proof (M3).
     */
    var logProbe: Int = 0
        private set

    override fun onCreate() {
        super.onCreate()
        logProbe = Log.i(TAG, "Build with diagnostic messages (version for testing and troubleshooting)")
        AppCheckNotifier.createChannel(this) // before the first notification, so the channel shows in the system settings
    }
}

private const val TAG = "KeltKey"

/** The app's [AppContainer], from any Context. */
val Context.appContainer: AppContainer
    get() = (applicationContext as KeltKeyApplication).container
