package app.mumchit

import android.app.Application
import android.content.res.Configuration
import android.content.res.Resources
import app.mumchit.core.data.AppLocale
import app.mumchit.core.data.Track
import app.mumchit.engine.EngineRuntime
import app.mumchit.feature.account.Push
import app.mumchit.feature.home.PauseNotifier

/** 푸시를 앱이 꺼져 있을 때도 받을 수 있게 가장 먼저 준비해요. */
class MumchitApp : Application() {
    private val localized by lazy { AppLocale.LocalizedResources(baseContext) }

    override fun getResources(): Resources = super.getResources().let { if (baseContext == null) it else localized.get(it) }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLocale.applyDefault(this)
    }

    override fun onCreate() {
        super.onCreate()
        app.mumchit.core.data.CrashLog.install(this)
        AppLocale.onAppStart(this)
        Track.init(this)
        Push.init(this)
        EngineRuntime.onPauseContinued = { PauseNotifier.show(this, it) }
    }
}
