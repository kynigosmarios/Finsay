package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.service.BankNotificationDismissReceiver
import java.util.Locale

object BankNotificationSystemManager {
    const val CHANNEL_ID = "finsay_bank_transactions_channel"
    private const val PREFS_NAME = "finsay_bank_catcher_prefs"
    private const val LEGACY_PREFS_NAME = "fintel_bank_catcher_prefs"
    private const val KEY_AUTO_CATCHER_ENABLED = "bank_auto_catcher_enabled"
    private const val KEY_PRO_ENTITLED = "bank_catcher_pro_entitled"
    private const val TAG = "BankNotifSysMgr"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedAutoCatcherEnabled: Boolean? = null

    @Volatile
    private var cachedProEntitled: Boolean? = null

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        // Warm volatile cache once on init to avoid repeated SharedPreferences lookups
        isAutoCatcherEnabled(app)
        isProEntitled(app)
        createNotificationChannel(context)
    }

    private fun getPrefs(context: Context): SharedPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_AUTO_CATCHER_ENABLED)) {
            val legacy = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            if (legacy.contains(KEY_AUTO_CATCHER_ENABLED)) {
                prefs.edit().putBoolean(
                    KEY_AUTO_CATCHER_ENABLED,
                    legacy.getBoolean(KEY_AUTO_CATCHER_ENABLED, false)
                ).apply()
            }
        }
        return prefs
    }

    fun isAutoCatcherEnabled(context: Context): Boolean {
        cachedAutoCatcherEnabled?.let { return it }
        val value = getPrefs(context).getBoolean(KEY_AUTO_CATCHER_ENABLED, false)
        cachedAutoCatcherEnabled = value
        return value
    }

    fun setAutoCatcherEnabled(context: Context, enabled: Boolean) {
        cachedAutoCatcherEnabled = enabled
        getPrefs(context).edit().putBoolean(KEY_AUTO_CATCHER_ENABLED, enabled).apply()
    }

    fun isProEntitled(context: Context): Boolean {
        cachedProEntitled?.let { return it }
        val value = getPrefs(context).getBoolean(KEY_PRO_ENTITLED, false)
        cachedProEntitled = value
        return value
    }

    fun setProEntitled(context: Context, isPro: Boolean) {
        cachedProEntitled = isPro
        getPrefs(context).edit().putBoolean(KEY_PRO_ENTITLED, isPro).apply()
    }

    fun isAutoCatcherActiveForPro(context: Context): Boolean {
        return isProEntitled(context) && isAutoCatcherEnabled(context)
    }

    private fun resolveAppLanguage(context: Context): Localization.Language {
        val code = try {
            context.getSharedPreferences("oikonomos_app_prefs", Context.MODE_PRIVATE)
                .getString("app_language", Localization.Language.ENGLISH.code)
        } catch (_: Throwable) {
            Localization.Language.ENGLISH.code
        }
        return Localization.Language.fromCode(code)
    }

    fun createNotificationChannel(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val lang = resolveAppLanguage(context)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    Localization.tr(lang, "Bank Transaction Detection", "Εντοπισμός Τραπεζικών Συναλλαγών"),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = Localization.tr(
                        lang,
                        "Alerts when new bank transactions are detected for quick logging",
                        "Ειδοποιήσεις όταν εντοπίζονται νέες τραπεζικές συναλλαγές για άμεση καταχώρηση"
                    )
                    enableVibration(true)
                    enableLights(true)
                    setShowBadge(true)
                }
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                notificationManager.createNotificationChannel(channel)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "createNotificationChannel warning: ${t.message}")
        }
    }

    fun showNotification(context: Context, tx: PendingBankTransaction) {
        try {
            if (!isAutoCatcherActiveForPro(context)) {
                Log.d(TAG, "Auto-catcher disabled or non-Pro; skipping system notification")
                return
            }

            createNotificationChannel(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != 0
            ) {
                Log.w(TAG, "POST_NOTIFICATIONS permission not granted")
                return
            }

            // Tap opens MainActivity and highlights/opens transaction
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("EXTRA_BANK_TX_ID", tx.id)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                tx.id.hashCode(),
                openIntent,
                flags
            )

            // Swipe away dismiss intent -> syncs with in-app banner
            val dismissIntent = Intent(context, BankNotificationDismissReceiver::class.java).apply {
                action = BankNotificationDismissReceiver.ACTION_DISMISS
                putExtra("EXTRA_TX_ID", tx.id)
            }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                tx.id.hashCode() + 100,
                dismissIntent,
                flags
            )

            val lang = resolveAppLanguage(context)
            val title = if (tx.isIncome) {
                "${Localization.tr(lang, "Income detected", "Εντοπίστηκε έσοδο")}: ${tx.bankName}"
            } else {
                "${Localization.tr(lang, "Expense detected", "Εντοπίστηκε έξοδο")}: ${tx.bankName}"
            }
            val curSymbol = CurrencyFormatter.currentSymbol
            val signPrefix = if (tx.isIncome) "+" else "-"
            val text = "${tx.merchantName} • $signPrefix${String.format(Locale.GERMANY, "%.2f", tx.amount)} $curSymbol"

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_infinity)
                .setColor(0xFF059669.toInt())
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)
                .setDeleteIntent(dismissPendingIntent)
                .build()

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            notificationManager.notify(tx.id.hashCode(), notification)
            Log.d(TAG, "Posted system notification for transaction ${tx.id}")
        } catch (t: Throwable) {
            Log.w(TAG, "showNotification warning: ${t.message}")
        }
    }

    fun cancelNotification(context: Context, txId: String) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            notificationManager.cancel(txId.hashCode())
            Log.d(TAG, "Cancelled system notification for transaction $txId")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to cancel notification: ${t.message}")
        }
    }
}
