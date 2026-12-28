package app.aura

import android.app.Application
import app.aura.download.DownloadStatus
import app.aura.download.DownloadWorker
import app.aura.host.AuraPackage
import app.aura.host.syncHistoryLater
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost
import com.facebook.react.views.view.setEdgeToEdgeFeatureFlagOn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AuraApplication : Application(), ReactApplication {
    val core by lazy { AuraCore(this) }

    override val reactHost: ReactHost by lazy {
        getDefaultReactHost(
            context = applicationContext,
            packageList = PackageList(this).packages.apply { add(AuraPackage()) },
        )
    }

    override fun onCreate() {
        super.onCreate()
        recordCrashes()
        setEdgeToEdgeFeatureFlagOn()
        loadReactNative(this)
        CoroutineScope(Dispatchers.IO).launch {
            core.syncHistoryLater()
            val unfinished = setOf(DownloadStatus.Queued, DownloadStatus.Running)
            if (core.downloads.all().any { it.status in unfinished }) DownloadWorker.start(this@AuraApplication)
        }
    }

    private fun recordCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                filesDir.resolve("last_crash.txt")
                    .writeText("Aura 崩溃报告\n时间：$time\n线程：${thread.name}\n${error.stackTraceToString()}")
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
