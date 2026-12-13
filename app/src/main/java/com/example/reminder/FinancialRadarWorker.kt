package com.example.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.AppDatabase
import com.example.util.CurrencyFormatter
import com.example.util.Localization
import com.example.util.RadarDismissStore
import com.example.util.SavingsImpactHelper
import com.example.util.SavingsImpactStore
import com.example.util.SubscriptionAndAnomalyRadarHelper
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Lightweight daily periodic WorkManager worker (0€ cloud cost, 100% on-device).
 * Evaluates local Room history via SubscriptionAndAnomalyRadarHelper and posts at most
 * 1 private notification per 24h when actionable radar insights exist.
 */
class FinancialRadarWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!RadarDismissStore.isRadarNotificationsEnabled(context)) {
            return Result.success()
        }
        if (!RadarDismissStore.canSendNotificationNow(context)) {
            return Result.success()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        return try {
            val nowMs = System.currentTimeMillis()
            val dao = AppDatabase.getDatabase(context).expenseDao()
            val expenses = dao.getAllExpenses().first()
            val recurring = dao.getAllRecurringExpenses().first()

            // Positive Weekly Radar Voice: max 1x/week (Sunday afternoon or Monday morning),
            // strictly when elastic spend is below weekly average by >= 5€.
            if (SavingsImpactHelper.isWeeklyPositiveNotificationWindow(nowMs)) {
                val positivePulse = SavingsImpactHelper.calculateWeeklyPositiveDelta(
                    allExpenses = expenses,
                    recurringExpenses = recurring,
                    nowMillis = nowMs
                )
                if (positivePulse.qualifiesForNotification &&
                    SavingsImpactStore.canSendWeeklyPositiveNotification(context, positivePulse.targetWeekKey, nowMs)
                ) {
                    FinancialRadarNotificationHelper.postPositiveWeeklyNotification(
                        context = context,
                        savedAmount = positivePulse.positiveSavingsDelta
                    )
                    SavingsImpactStore.recordWeeklyPositiveNotificationSent(
                        context = context,
                        targetWeekKey = positivePulse.targetWeekKey,
                        nowMillis = nowMs
                    )
                    RadarDismissStore.recordNotificationSent(context, nowMs)
                    return Result.success()
                }
            }

            val dismissed = RadarDismissStore.getDismissedKeys(context)

            val report = SubscriptionAndAnomalyRadarHelper.analyze(
                expenses = expenses,
                activeRecurring = recurring,
                dismissedKeys = dismissed
            )

            if (report.hasAnyInsights) {
                FinancialRadarNotificationHelper.postInsightNotification(context, report)
                RadarDismissStore.recordNotificationSent(context, nowMs)
            }
            Result.success()
        } catch (t: Throwable) {
            Log.w(TAG, "FinancialRadarWorker skipped due to transient state")
            Result.success()
        }
    }

    companion object {
        private const val TAG = "FinancialRadarWorker"
    }
}

object FinancialRadarWorkScheduler {
    private const val UNIQUE_WORK_NAME = "finsay_financial_radar_daily"

    fun scheduleDaily(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<FinancialRadarWorker>(24L, TimeUnit.HOURS)
                .setInitialDelay(6L, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } catch (t: Throwable) {
            Log.w("FinancialRadarSched", "Could not schedule radar work")
        }
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        } catch (t: Throwable) {
            Log.w("FinancialRadarSched", "Could not cancel radar work")
        }
        FinancialRadarNotificationHelper.cancelActiveNotification(context)
    }
}

object FinancialRadarNotificationHelper {
    const val EXTRA_OPEN_FINANCIAL_RADAR = "EXTRA_OPEN_FINANCIAL_RADAR"
    private const val CHANNEL_ID = "finsay_financial_radar_channel"
    private const val NOTIFICATION_ID = 9417

    fun cancelActiveNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
        } catch (_: Throwable) {
            // Safe no-op if notification manager unavailable
        }
    }

    fun postInsightNotification(
        context: Context,
        report: SubscriptionAndAnomalyRadarHelper.FinancialRadarReport
    ) {
        val prefs = context.applicationContext.getSharedPreferences("oikonomos_app_prefs", Context.MODE_PRIVATE)
        val langCode = prefs.getString("app_language", "EN") ?: "EN"
        val lang = Localization.Language.fromCode(langCode)
        val currencySymbol = prefs.getString("currency_symbol", CurrencyFormatter.currentSymbol) ?: "€"

        ensureChannel(context, lang)

        val (title, body) = when {
            report.billShocks.isNotEmpty() -> {
                val top = report.billShocks.first()
                val catLabel = Localization.translateCategory(top.label, lang)
                Localization.tr(lang, "Bill increase detected", "Εντοπίστηκε αύξηση λογαριασμού") to
                    Localization.trFormat(
                        lang,
                        "%1\$s is up +%2\$d%% compared to your 3-6 month average.",
                        "Η κατηγορία %1\$s αυξήθηκε +%2\$d%% σε σχέση με τον μέσο όρο 3-6 μηνών.",
                        catLabel,
                        top.increasePercent
                    )
            }
            report.hiddenSubscriptions.isNotEmpty() -> {
                val top = report.hiddenSubscriptions.first()
                val amountStr = "${String.format(Locale.GERMANY, "%.2f", top.latestAmount)} $currencySymbol"
                Localization.tr(lang, "Recurring charge spotted", "Εντοπίστηκε επαναλαμβανόμενη χρέωση") to
                    Localization.trFormat(
                        lang,
                        "\"%1\$s\" (%2\$s) repeats monthly. Tap to add it as a recurring bill.",
                        "Το «%1\$s» (%2\$s) επαναλαμβάνεται κάθε μήνα. Πατήστε για μετατροπή σε πάγιο.",
                        top.displayTitle,
                        amountStr
                    )
            }
            else -> {
                val count = report.upcomingRenewals7Days.size
                val totalStr = "${String.format(Locale.GERMANY, "%.2f", report.upcomingRenewalsTotalAmount)} $currencySymbol"
                Localization.tr(lang, "Upcoming bills (7 days)", "Επερχόμενα πάγια (7 ημερών)") to
                    Localization.trFormat(
                        lang,
                        "%1\$d recurring bills totaling %2\$s are due within 7 days.",
                        "%1\$d πάγια συνολικού ποσού %2\$s λήγουν τις επόμενες 7 μέρες.",
                        count,
                        totalStr
                    )
            }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FINANCIAL_RADAR, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_infinity)
            .setContentTitle(Localization.tr(lang, "Finsay Radar", "Ραντάρ Finsay"))
            .setContentText(Localization.tr(lang, "Open Finsay to view your financial update.", "Ανοίξτε το Finsay για να δείτε την ενημέρωση."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_infinity)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun postPositiveWeeklyNotification(
        context: Context,
        savedAmount: Double
    ) {
        if (savedAmount < SavingsImpactHelper.MIN_WEEKLY_POSITIVE_DELTA) return
        val prefs = context.applicationContext.getSharedPreferences("oikonomos_app_prefs", Context.MODE_PRIVATE)
        val langCode = prefs.getString("app_language", "EN") ?: "EN"
        val lang = Localization.Language.fromCode(langCode)
        val currencySymbol = prefs.getString("currency_symbol", CurrencyFormatter.currentSymbol) ?: "€"

        ensureChannel(context, lang)

        val amountStr = CurrencyFormatter.format(savedAmount, currencySymbol, decimals = 0)
        val title = Localization.tr(lang, "Great pace this week", "Εξαιρετικός ρυθμός αυτή την εβδομάδα")
        val body = Localization.trFormat(
            lang,
            "This week you spent %1\$s less than usual.",
            "Αυτή την εβδομάδα ξόδεψες %1\$s λιγότερα από το συνηθισμένο σου.",
            amountStr
        )

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FINANCIAL_RADAR, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_infinity)
            .setContentTitle(Localization.tr(lang, "Finsay Radar", "Ραντάρ Finsay"))
            .setContentText(Localization.tr(lang, "Open Finsay to view your financial update.", "Ανοίξτε το Finsay για να δείτε την ενημέρωση."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_infinity)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    private fun ensureChannel(context: Context, lang: Localization.Language) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                Localization.tr(lang, "Smart Financial Radar", "Έξυπνο Οικονομικό Ραντάρ"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = Localization.tr(
                    lang,
                    "Alerts for hidden subscriptions, bill hikes, and upcoming 7-day renewals",
                    "Ειδοποιήσεις για κρυφές συνδρομές, αυξήσεις λογαριασμών και επερχόμενα πάγια 7 ημερών"
                )
            }
            manager.createNotificationChannel(channel)
        }
    }
}
