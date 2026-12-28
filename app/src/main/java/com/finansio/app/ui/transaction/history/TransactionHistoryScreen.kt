package com.finansio.app.ui.transaction.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.finansio.app.ui.components.EmptyStateView
import com.finansio.app.ui.components.SegmentedPillFilter
import com.finansio.app.ui.components.TransactionRow
import com.finansio.app.ui.theme.TextSecondary
import com.finansio.app.util.CurrencyFormatter

/**
 * Halaman riwayat transaksi per bulan (mengikuti bulan di Beranda) dengan pencarian,
 * dikelompokkan per tanggal dan bisa diurutkan dari yang terbaru atau terlama.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransactionHistoryScreen(
    viewModel: TransactionHistoryViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransaction: (Int) -> Unit
) {
    val dayGroups by viewModel.dayGroups.collectAsState()
    val newestFirst by viewModel.newestFirst.collectAsState()
    val monthLabel by viewModel.monthLabel.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Riwayat Transaksi") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            // Month Navigator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = viewModel::previousMonth) {
                    Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Bulan Sebelumnya")
                }
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = viewModel::nextMonth) {
                    Icon(imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Bulan Berikutnya")
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Cari berdasarkan catatan atau kategori...") },
                singleLine = true
            )
            
            Spacer(modifier = Modifier.height(12.dp))

            SegmentedPillFilter(
                options = listOf("Terbaru", "Terlama"),
                selectedIndex = if (newestFirst) 0 else 1,
                onOptionSelected = { viewModel.setNewestFirst(it == 0) }
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (dayGroups.isEmpty()) {
                EmptyStateView(
                    if (searchQuery.isNotEmpty()) "Pencarian tidak ditemukan" 
                    else "Belum ada transaksi di bulan ini"
                )
            } else {
                // Ganti urutan atau bulan: mulai lagi dari atas. Item sengaja tanpa key, karena dengan key
                // daftar mengikuti item lama ke posisi barunya sehingga transaksi teratas tertutup.
                val listState = rememberSaveable(newestFirst, monthLabel, saver = LazyListState.Saver) { LazyListState() }
                LazyColumn(modifier = Modifier.fillMaxWidth(), state = listState) {
                    dayGroups.forEach { group ->
                        // Judul tanggal menempel di atas selama transaksinya digulir
                        stickyHeader { DayHeader(group) }
                        items(group.transactions) { tx ->
                            Box(modifier = Modifier.clickable { onNavigateToTransaction(tx.id) }) {
                                TransactionRow(transaction = tx, categoryColorHex = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(group: DayGroup) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = group.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when {
                    group.net > 0 -> "+${CurrencyFormatter.formatRupiah(group.net)}"
                    group.net < 0 -> "-${CurrencyFormatter.formatRupiah(-group.net)}"
                    else -> CurrencyFormatter.formatRupiah(0)
                },
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}
