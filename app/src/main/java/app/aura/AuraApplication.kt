package app.aura

import android.app.Application
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AuraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidDownloadStore.initialize(this)
        LayoutConfig.initialize(this)
        ReaderSettingsState.initialize(this)
        kotlinx.coroutines.runBlocking {
            AuraKernel.initialize(this@AuraApplication)
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val writer = StringWriter()
                throwable.printStackTrace(PrintWriter(writer))
                val report = buildString {
                    append("Aura 崩溃报告\n")
                    append("时间：").append(timestamp).append('\n')
                    append("线程：").append(thread.name).append('\n')
                    append(writer.toString())
                }
                filesDir.resolve("last_crash.txt").writeText(report)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
