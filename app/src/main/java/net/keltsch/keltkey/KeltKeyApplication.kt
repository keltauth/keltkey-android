package net.keltsch.keltkey

import android.app.Application
import android.content.Context

class KeltKeyApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

/** The app's [AppContainer], from any Context. */
val Context.appContainer: AppContainer
    get() = (applicationContext as KeltKeyApplication).container
