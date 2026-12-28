package com.finansio.app.data.budget

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.finansio.app.MainActivity
import com.finansio.app.R
import com.finansio.app.data.repository.AiRepository
import com.finansio.app.data.repository.BudgetLevel
import com.finansio.app.data.repository.BudgetProgress
import com.finansio.app.data.repository.BudgetRepository
import com.finansio.app.util.CurrencyFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Peringatan anggaran yang ditampilkan sebagai banner di Home. */
data class BudgetAlert(
    val month: BudgetMonth,
    val categoryId: Int,
    val categoryName: String,
    val percent: Int,
    val message: String,
    val isOver: Boolean
)

/**
 * Memantau anggaran bulan berjalan dan bulan depan (transaksi boleh dicatat lebih awal). Saat pengeluaran sebuah kategori pertama kali mencapai
 * 80% atau 100% dari batasnya, buat saran dengan AI (atau teks biasa bila AI gagal),
 * lalu tampilkan sebagai banner di Home dan notifikasi HP. Setiap level hanya diperingatkan
 * sekali per kategori per bulan.
 */
class BudgetAlertManager(
    private val context: Context,
    private val budgetRepository: BudgetRepository,
    private val aiRepository: AiRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("finansio_budget_alerts", Context.MODE_PRIVATE)

    private val _alerts = MutableStateFlow(loadSavedAlerts())
    val alerts: StateFlow<List<BudgetAlert>> = _alerts.asStateFlow()

    fun start() {
        createNotificationChannel()
        scope.launch {
            watchedMonths().collectLatest { months ->
                coroutineScope {
                    months.forEach { month ->
                        launch {
                            budgetRepository.progressForMonth(month.year, month.month)
                                .collect { list -> list.forEach { checkThreshold(month, it) } }
                        }
                    }
                }
            }
        }
    }

    /** Diperiksa ulang tiap jam supaya pergantian bulan terbaca walau aplikasi tidak pernah ditutup. */
    private fun watchedMonths(): Flow<List<BudgetMonth>> = flow {
        while (true) {
            emit(BudgetMonth.watched())
            delay(60 * 60 * 1000L)
        }
    }.distinctUntilChanged()

    fun dismiss(alert: BudgetAlert) {
        prefs.edit().putBoolean(dismissedKey(alert.categoryId, alert.month), true).apply()
        _alerts.update { current -> current.filterNot { it.isSameBudget(alert) } }
    }

    private fun BudgetAlert.isSameBudget(other: BudgetAlert) =
        categoryId == other.categoryId && month == other.month

    private fun checkThreshold(month: BudgetMonth, progress: BudgetProgress) {
        val level = progress.level
        if (level == BudgetLevel.SAFE) return
        val levelKey = levelKey(progress.category.id, month)
        // Sudah pernah diperingatkan untuk level ini (atau lebih tinggi) bulan ini
        if (prefs.getInt(levelKey, 0) >= level.threshold) return
        prefs.edit()
            .putInt(levelKey, level.threshold)
            .putBoolean(dismissedKey(progress.category.id, month), false)
            .apply()
        scope.launch { createAlert(month, progress) }
    }

    private suspend fun createAlert(month: BudgetMonth, progress: BudgetProgress) {
        val name = progress.category.name
        val isOver = progress.level == BudgetLevel.OVER
        val fallback = if (isOver) {
            "Pengeluaran $name sudah ${progress.percent}% dan melewati anggaran " +
                "${CurrencyFormatter.formatRupiah(progress.limit)}. Coba tahan pengeluaran $name sampai akhir ${month.label}."
        } else {
            "Pengeluaran $name sudah ${progress.percent}%. Sisa anggaran " +
                "${CurrencyFormatter.formatRupiah(progress.remaining)} untuk ${month.daysLeft()} hari di ${month.label}."
        }

        val advice = withTimeoutOrNull(30_000) {
            aiRepository.generateBudgetAdvice(
                categoryName = name,
                spent = progress.spent,
                limit = progress.limit,
                percent = progress.percent,
                daysLeft = month.daysLeft()
            ).getOrNull()
        }

        val message = advice ?: fallback
        val alert = BudgetAlert(month, progress.category.id, name, progress.percent, message, isOver)
        prefs.edit()
            .putString(messageKey(alert.categoryId, month), message)
            .putString(nameKey(alert.categoryId, month), name)
            .putInt(percentKey(alert.categoryId, month), progress.percent)
            .apply()

        _alerts.update { current -> current.filterNot { it.isSameBudget(alert) } + alert }
        showNotification(alert)
    }

    private fun loadSavedAlerts(): List<BudgetAlert> = BudgetMonth.watched().flatMap(::loadSavedAlerts)

    private fun loadSavedAlerts(month: BudgetMonth): List<BudgetAlert> {
        val suffix = "_${month.key}"
        return prefs.all.keys
            .filter { it.startsWith("msg_") && it.endsWith(suffix) }
            .mapNotNull { key ->
                val categoryId = key.removePrefix("msg_").removeSuffix(suffix).toIntOrNull()
                    ?: return@mapNotNull null
                if (prefs.getBoolean(dismissedKey(categoryId, month), false)) return@mapNotNull null
                val percent = prefs.getInt(percentKey(categoryId, month), 0)
                BudgetAlert(
                    month = month,
                    categoryId = categoryId,
                    categoryName = prefs.getString(nameKey(categoryId, month), "") ?: "",
                    percent = percent,
                    message = prefs.getString(key, "") ?: "",
                    isOver = percent >= 100
                )
            }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Peringatan Anggaran",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Pemberitahuan saat pengeluaran mendekati atau melewati anggaran" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun showNotification(alert: BudgetAlert) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, alert.categoryId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val budgetName = if (alert.month == BudgetMonth.current()) alert.categoryName
        else "${alert.categoryName} ${alert.month.label}"
        val title = if (alert.isOver) "Anggaran $budgetName terlampaui (${alert.percent}%)"
        else "Anggaran $budgetName sudah ${alert.percent}%"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_wallet)
            .setContentTitle(title)
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context)
                .notify(alert.month.key, NOTIFICATION_BASE_ID + alert.categoryId, notification)
        } catch (_: SecurityException) {
            // Izin notifikasi dicabut pengguna; banner di Home tetap tampil
        }
    }

    private fun levelKey(categoryId: Int, month: BudgetMonth) = "level_${categoryId}_${month.key}"
    private fun dismissedKey(categoryId: Int, month: BudgetMonth) = "dismissed_${categoryId}_${month.key}"
    private fun messageKey(categoryId: Int, month: BudgetMonth) = "msg_${categoryId}_${month.key}"
    private fun nameKey(categoryId: Int, month: BudgetMonth) = "name_${categoryId}_${month.key}"
    private fun percentKey(categoryId: Int, month: BudgetMonth) = "pct_${categoryId}_${month.key}"

    private companion object {
        const val CHANNEL_ID = "budget_alerts"
        const val NOTIFICATION_BASE_ID = 1000
    }
}
