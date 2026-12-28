package com.finansio.app.ui.transaction.list

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.ui.statistics.LegendDot
import com.finansio.app.ui.statistics.compactRupiah
import com.finansio.app.ui.theme.Surface
import com.finansio.app.ui.theme.SurfaceRaised
import com.finansio.app.ui.theme.TextPrimary
import com.finansio.app.ui.theme.TextSecondary
import com.finansio.app.util.CurrencyFormatter
import com.finansio.app.util.DateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

private val AxisWidth = 46.dp
private val RightPadding = 8.dp
private const val MaxDetailRows = 3

/** Jarak antar titik: di bawah [MinSpacing] tulisan mulai bertumpuk, jadi grafik dibuat bisa digeser. */
private val MinSpacing = 30.dp
private val ScrollSpacing = 46.dp

/** Ruang di kedua ujung supaya titik dan tanggal pertama/terakhir tidak terpotong. */
private val EdgeSpace = 16.dp
private val FadeWidth = 28.dp

private fun axisLabel(value: Long) = (if (value < 0) "-" else "") + compactRupiah(abs(value))

/** Mengubah nominal menjadi posisi vertikal; dipakai bersama oleh sumbu yang diam dan grafik yang digeser. */
private class ChartScale(density: Density, height: Float, ticks: List<Long>, expenseTicks: List<Long>) {
    val top = with(density) { 34.dp.toPx() } // ruang untuk label nominal di atas titik tertinggi
    val bottom = height - with(density) { 24.dp.toPx() }
    private val low = ticks.first().toDouble()
    private val span = (ticks.last() - ticks.first()).toDouble()
    private val expenseMax = expenseTicks.last().coerceAtLeast(1)

    fun y(value: Long): Float =
        if (span == 0.0) bottom else bottom - ((value - low) / span * (bottom - top)).toFloat()

    /** Puncak pengeluaran terbesar kira-kira sepertiga tinggi grafik, supaya tidak menutupi saldo. */
    fun expenseY(value: Long): Float = bottom - (value.toFloat() / expenseMax) * (bottom - top) * 0.36f
}

/** Kurva halus melewati semua titik, tanpa melebihi nilai aslinya. */
private fun mountainPath(xs: List<Float>, ys: List<Float>): Path {
    val slopes = monotoneSlopes(ys)
    return Path().apply {
        moveTo(xs[0], ys[0])
        for (i in 1..xs.lastIndex) {
            val third = (xs[i] - xs[i - 1]) / 3f
            cubicTo(
                xs[i - 1] + third, ys[i - 1] + slopes[i - 1] / 3f,
                xs[i] - third, ys[i] - slopes[i] / 3f,
                xs[i], ys[i]
            )
        }
    }
}

/**
 * Grafik saldo berbentuk pegunungan: Saldo, uang Masuk, dan uang Keluar dalam satu grafik.
 * Saldo dan Masuk memakai sumbu kiri. Keluar memakai sumbu kanan (merah), karena pengeluaran harian
 * biasanya jauh lebih kecil dari saldo dan akan terlihat rata di angka 0 bila memakai skala yang sama.
 * Satu titik untuk setiap tanggal yang punya transaksi. Titik yang disorot diberi label nominal
 * penuh: bawaannya titik terakhir (= Total Balance), atau titik yang diketuk.
 *
 * Bila tanggalnya banyak, grafik bisa digeser: angka sumbu tetap diam, grafik terbuka di titik
 * terakhir, dan tepinya memudar selama masih ada bagian yang tersembunyi.
 */
@Composable
fun BalanceChart(
    trend: BalanceTrend,
    balanceColor: Color,
    incomeColor: Color,
    expenseColor: Color,
    modifier: Modifier = Modifier
) {
    val points = trend.points
    if (points.isEmpty()) return

    var selected by remember(trend) { mutableStateOf<Int?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trend) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    // Mulai dari ujung kanan (titik Akhir); nilainya otomatis dibatasi ke posisi gulir terjauh
    val scrollState = remember(trend) { ScrollState(Int.MAX_VALUE) }
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = TextStyle(color = TextSecondary, fontSize = 11.sp)
    val axisFocusStyle = TextStyle(color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val valueStyle = TextStyle(color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)

    val focusIndex = selected ?: points.lastIndex
    val focus = points[focusIndex]
    val ticks = remember(trend) { balanceAxisTicks(points.flatMap { listOf(it.balance, it.income) }) }
    val hasExpense = points.any { it.expense > 0 }
    val rightPadding = if (hasExpense) AxisWidth else RightPadding
    val expenseTicks = remember(trend) { balanceAxisTicks(points.map { it.expense }) }
    val dateOf = { day: Int, pattern: String ->
        val calendar = Calendar.getInstance(DateUtils.localeID)
        calendar.clear()
        calendar.set(trend.year, trend.month, day)
        SimpleDateFormat(pattern, DateUtils.localeID).format(calendar.time)
    }
    // Titik akhir merangkum sebulan penuh; titik lain merinci tanggalnya
    val focusDate = when (focus.day) {
        START_DAY -> "Awal bulan"
        END_DAY -> "Total bulan ini"
        else -> dateOf(focus.day, "dd MMM yyyy")
    }
    val focusIncome = if (focus.day == END_DAY) points.sumOf { it.income } else focus.income
    val focusExpense = if (focus.day == END_DAY) points.sumOf { it.expense } else focus.expense

    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendDot(balanceColor, "Saldo")
            LegendDot(incomeColor, "Masuk")
            LegendDot(expenseColor, if (hasExpense) "Keluar (angka kanan)" else "Keluar")
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                // Bulan tanpa transaksi cukup garis 0, tidak perlu ruang kosong besar
                .height(if (ticks.size > 1 || hasExpense) 240.dp else 84.dp)
                .semantics {
                    contentDescription =
                        "Grafik saldo, $focusDate: ${CurrencyFormatter.formatRupiah(focus.balance)}"
                }
        ) {
            val viewportWidth = maxWidth - AxisWidth - rightPadding
            val gaps = points.lastIndex.coerceAtLeast(1)
            val fitSpacing = (viewportWidth - EdgeSpace * 2) / gaps
            val spacing = if (fitSpacing < MinSpacing) ScrollSpacing else fitSpacing
            val contentWidth = spacing * gaps + EdgeSpace * 2

            // Lapisan diam: garis bantu dan angka sumbu; garis 0 dibuat lebih terang
            Canvas(Modifier.fillMaxSize()) {
                val scale = ChartScale(this, size.height, ticks, expenseTicks)
                val left = AxisWidth.toPx()
                val right = size.width - rightPadding.toPx()
                ticks.forEach { tick ->
                    val lineY = scale.y(tick)
                    drawLine(
                        color = if (tick == 0L) TextSecondary.copy(alpha = 0.6f) else SurfaceRaised,
                        start = Offset(left, lineY), end = Offset(right, lineY), strokeWidth = 1.dp.toPx()
                    )
                    val layout = textMeasurer.measure(axisLabel(tick), axisStyle)
                    drawText(layout, topLeft = Offset(left - layout.size.width - 8.dp.toPx(), lineY - layout.size.height / 2f))
                }
                // Sumbu kanan khusus Keluar
                if (hasExpense) {
                    expenseTicks.forEach { tick ->
                        val layout = textMeasurer.measure(axisLabel(tick), axisStyle.copy(color = expenseColor))
                        drawText(layout, topLeft = Offset(right + 10.dp.toPx(), scale.expenseY(tick) - layout.size.height / 2f))
                    }
                }
            }

            // Lapisan yang bisa digeser
            Box(
                Modifier
                    .padding(start = AxisWidth, end = rightPadding)
                    .fillMaxSize()
                    .drawWithContent {
                        drawContent()
                        val fade = FadeWidth.toPx()
                        if (scrollState.canScrollBackward) {
                            drawRect(Brush.horizontalGradient(listOf(Surface, Color.Transparent), 0f, fade), size = Size(fade, size.height))
                        }
                        if (scrollState.canScrollForward) {
                            drawRect(
                                Brush.horizontalGradient(listOf(Color.Transparent, Surface), size.width - fade, size.width),
                                topLeft = Offset(size.width - fade, 0f), size = Size(fade, size.height)
                            )
                        }
                    }
                    .horizontalScroll(scrollState)
            ) {
                Canvas(
                    Modifier
                        .width(contentWidth)
                        .fillMaxHeight()
                        .pointerInput(trend, spacing) {
                            detectTapGestures { offset ->
                                val index = ((offset.x - EdgeSpace.toPx()) / spacing.toPx()).roundToInt()
                                    .coerceIn(points.indices)
                                selected = if (selected == index) null else index
                            }
                        }
                ) {
                    val scale = ChartScale(this, size.height, ticks, expenseTicks)
                    val bottom = scale.bottom
                    val xs = points.indices.map { EdgeSpace.toPx() + spacing.toPx() * it }

                    // Tanggal di sumbu bawah
                    points.forEachIndexed { i, p ->
                        val text = when (p.day) {
                            START_DAY -> "Awal"
                            END_DAY -> "Akhir"
                            // Bila rapat cukup angkanya; nama bulan sudah tertulis di atas grafik
                            else -> dateOf(p.day, if (spacing < 36.dp) "d" else "d MMM")
                        }
                        val layout = textMeasurer.measure(text, if (i == focusIndex) axisFocusStyle else axisStyle)
                        val labelX = (xs[i] - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                        drawText(layout, topLeft = Offset(labelX, bottom + 7.dp.toPx()))
                    }

                    fun drawMountain(
                        values: List<Long>, color: Color, fillAlpha: Float, lineWidth: Float, toY: (Long) -> Float
                    ) {
                        val line = mountainPath(xs, values.map(toY))
                        val area = Path().apply {
                            addPath(line)
                            lineTo(xs.last(), toY(0))
                            lineTo(xs.first(), toY(0))
                            close()
                        }
                        drawPath(
                            area,
                            Brush.verticalGradient(
                                listOf(color.copy(alpha = fillAlpha), color.copy(alpha = 0.03f)), scale.top, bottom
                            )
                        )
                        drawPath(line, color, style = Stroke(lineWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }

                    // Animasi muncul hanya di bagian yang sedang terlihat
                    val revealed = if (progress.value == 1f) size.width
                    else scrollState.value + viewportWidth.toPx() * progress.value
                    clipRect(right = revealed) {
                        if (points.size > 1) {
                            drawMountain(points.map { it.balance }, balanceColor, 0.45f, 3.dp.toPx(), scale::y)
                            if (points.any { it.income > 0 }) {
                                drawMountain(points.map { it.income }, incomeColor, 0.35f, 2.5.dp.toPx(), scale::y)
                            }
                            if (hasExpense) {
                                drawMountain(points.map { it.expense }, expenseColor, 0.6f, 2.5.dp.toPx(), scale::expenseY)
                            }
                            points.forEachIndexed { i, p ->
                                drawCircle(balanceColor, 3.5.dp.toPx(), Offset(xs[i], scale.y(p.balance)))
                            }
                        }
                    }

                    if (progress.value == 1f) {
                        // Titik dan nominal di tiap puncak Masuk dan Keluar.
                        // side: 0 = di atas titik, -1 = di kiri titik, 1 = di kanan titik
                        fun drawPeak(i: Int, amount: Long, peakY: Float, color: Color, side: Int, showLabel: Boolean) {
                            val peak = Offset(xs[i], peakY)
                            drawCircle(Surface, 5.5.dp.toPx(), peak)
                            drawCircle(color, 4.dp.toPx(), peak)
                            if (!showLabel) return
                            val layout = textMeasurer.measure(compactRupiah(amount), axisFocusStyle.copy(color = color))
                            val gap = 7.dp.toPx()
                            val labelX = when (side) {
                                -1 -> peak.x - layout.size.width - gap
                                1 -> peak.x + gap
                                else -> peak.x - layout.size.width / 2f
                            }
                            val labelY = if (side == 0) peak.y - layout.size.height - gap else peak.y - layout.size.height / 2f
                            drawText(layout, topLeft = Offset(labelX.coerceIn(0f, size.width - layout.size.width), labelY))
                        }

                        points.forEachIndexed { i, p ->
                            val incomeY = scale.y(p.income)
                            val outY = scale.expenseY(p.expense)
                            // Masuk dan Keluar di tanggal yang sama dengan tinggi berdekatan: label di kiri dan kanan
                            val clash = p.income > 0 && p.expense > 0 && abs(incomeY - outY) < 20.dp.toPx()
                            if (p.income > 0) {
                                // Label saldo yang disorot sudah menempati ruang yang sama
                                val underPill = i == focusIndex && abs(incomeY - scale.y(p.balance)) < 24.dp.toPx()
                                drawPeak(i, p.income, incomeY, incomeColor, if (clash) -1 else 0, !underPill)
                            }
                            if (p.expense > 0) {
                                drawPeak(i, p.expense, outY, expenseColor, if (clash) 1 else 0, true)
                            }
                        }

                        // Titik sorotan, garis penunjuk ke sumbu, dan nominal penuhnya
                        val center = Offset(xs[focusIndex], scale.y(focus.balance))
                        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                        drawLine(balanceColor.copy(alpha = 0.7f), Offset(0f, center.y), center, 1.dp.toPx(), pathEffect = dash)
                        drawLine(balanceColor.copy(alpha = 0.7f), center, Offset(center.x, bottom), 1.dp.toPx(), pathEffect = dash)
                        drawCircle(Surface, 7.dp.toPx(), center)
                        drawCircle(balanceColor, 5.dp.toPx(), center)

                        val layout = textMeasurer.measure(CurrencyFormatter.formatRupiah(focus.balance), valueStyle)
                        val padX = 8.dp.toPx()
                        val padY = 3.dp.toPx()
                        val pill = Size(layout.size.width + padX * 2, layout.size.height + padY * 2)
                        val pillLeft = (center.x - pill.width / 2f).coerceIn(0f, size.width - pill.width)
                        val pillTop = center.y - pill.height - 10.dp.toPx()
                        drawRoundRect(SurfaceRaised, Offset(pillLeft, pillTop), pill, CornerRadius(pill.height / 2f))
                        drawText(layout, topLeft = Offset(pillLeft + padX, pillTop + padY))
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // Rincian titik yang disorot
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceRaised)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val txs = focus.transactions
            DetailRow(focusDate, if (txs.isEmpty()) if (scrollState.maxValue in 1 until Int.MAX_VALUE) "Geser atau ketuk titik" else "Ketuk titik untuk rincian" else "${txs.size} transaksi", isTitle = true)
            txs.take(MaxDetailRows).forEach { tx ->
                val isIncome = tx.type == TransactionType.INCOME
                DetailRow(
                    label = if (tx.note.isNullOrBlank()) tx.categoryName else "${tx.note} · ${tx.categoryName}",
                    value = (if (isIncome) "+" else "-") + CurrencyFormatter.formatRupiah(tx.amount),
                    valueColor = if (isIncome) incomeColor else expenseColor
                )
            }
            if (txs.size > MaxDetailRows) {
                Text("+${txs.size - MaxDetailRows} transaksi lainnya", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            // Satu transaksi tidak perlu baris total
            if (txs.size != 1) {
                if (txs.isNotEmpty()) HorizontalDivider(color = TextSecondary.copy(alpha = 0.3f))
                if (focusIncome > 0 || txs.isEmpty()) DetailRow("Total masuk", CurrencyFormatter.formatRupiah(focusIncome))
                if (focusExpense > 0 || txs.isEmpty()) DetailRow("Total keluar", CurrencyFormatter.formatRupiah(focusExpense))
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = TextPrimary, isTitle: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = if (isTitle) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (isTitle) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = if (isTitle) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
            color = if (isTitle) TextSecondary else valueColor
        )
    }
}
