package eco.ai.data
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import eco.ai.MainActivity
import eco.ai.R
import java.util.concurrent.TimeUnit
class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        if (Repository(applicationContext).setting("reminders") != "true") return Result.success()
        if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("eco_reminder", "Напоминания о сортировке", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = PendingIntent.getActivity(applicationContext, 0, Intent(applicationContext, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(1, NotificationCompat.Builder(applicationContext, "eco_reminder").setSmallIcon(R.drawable.eco_leaf).setContentTitle("Маленький шаг для природы").setContentText("Проверьте накопившееся вторсырьё и условия приёма.").setContentIntent(intent).setAutoCancel(true).build())
        return Result.success()
    }
    companion object {
        fun schedule(context: Context, enabled: Boolean) {
            val work = WorkManager.getInstance(context)
            if (enabled) work.enqueueUniquePeriodicWork("eco_reminder", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).build())
            else { work.cancelUniqueWork("eco_reminder"); context.getSystemService(NotificationManager::class.java).cancel(1) }
        }
    }
}
