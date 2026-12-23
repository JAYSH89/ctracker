package nl.jaysh.ctracker

import android.app.Application
import nl.jaysh.ctracker.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class CtrackerApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@CtrackerApplication)
            modules(appModule)
        }
    }
}
