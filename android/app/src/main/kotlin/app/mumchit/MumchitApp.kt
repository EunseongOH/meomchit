package app.mumchit

import android.app.Application
import app.mumchit.feature.account.Push

/** 푸시를 앱이 꺼져 있을 때도 받을 수 있게 가장 먼저 준비해요. */
class MumchitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        app.mumchit.core.data.CrashLog.install(this)
        Push.init(this)
    }
}
