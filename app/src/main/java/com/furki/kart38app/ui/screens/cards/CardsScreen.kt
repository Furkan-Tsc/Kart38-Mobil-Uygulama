package com.furki.kart38app.ui.screens.cards

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.furki.kart38app.domain.model.AppThemeMode
import com.furki.kart38app.domain.model.KartModel
import com.furki.kart38app.domain.util.TransitCalculator
import com.furki.kart38app.ui.components.TransitCardItem
import com.furki.kart38app.ui.theme.KayseriNavyDeep
import com.furki.kart38app.ui.theme.KayseriNavyLight
import com.furki.kart38app.ui.theme.ThemeModeToggleButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(
    viewModel: CardsViewModel,
    themeMode: AppThemeMode,
    onCycleTheme: () -> Unit,
    onOpenNativeForm: (title: String, url: String) -> Unit,
    onOpenHistory: (cardName: String, cardNo: String, historyUrl: String) -> Unit,
    onOpenTariffs: () -> Unit,
    onSessionExpiredOrLogout: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.loadCards(isPullRefresh = false)
    }

    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            Toast.makeText(context, "Oturum süresi doldu, tekrar giriş yapın.", Toast.LENGTH_LONG).show()
            onSessionExpiredOrLogout()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Kartlarım", fontWeight = FontWeight.Bold)
                        if (state.userEmail.isNotEmpty()) {
                            Text(
                                text = state.userEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    ThemeModeToggleButton(themeMode = themeMode, onCycleTheme = onCycleTheme)
                    IconButton(onClick = { viewModel.loadCards(isPullRefresh = true) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Yenile")
                    }
                    IconButton(onClick = { viewModel.logout(onSessionExpiredOrLogout) }) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = "Çıkış Yap")
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadCards(isPullRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.isLoading && state.cards.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(KayseriNavyDeep, KayseriNavyLight),
                                        ),
                                    )
                                    .padding(18.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = "Toplam Bakiye (${state.cards.size} Kart)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.8f),
                                        )
                                        Text(
                                            text = TransitCalculator.formatTl(state.totalBalance),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                        )
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            onOpenNativeForm("Kart Tanımlama", "https://kart38.com/kart-tanimlama")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Kart Tanımla")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onOpenTariffs,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Biniş Hesapla")
                            }

                            FilledTonalButton(
                                onClick = {
                                    val first = state.cards.firstOrNull()
                                    onOpenHistory(
                                        first?.ad ?: "Kart38",
                                        first?.kartNo.orEmpty(),
                                        "https://kart38.com/kart-hareketleri",
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Hareketler")
                            }
                        }
                    }

                    if (state.isFromCache) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Info, contentDescription = null)
                                    Text(
                                        text = "Çevrimdışı önbellekten gösteriliyor. Güncellemek için aşağı çekin.",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }

                    state.errorMessage?.takeIf { !state.sessionExpired }?.let { err ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                )
                            }
                        }
                    }

                    if (state.cards.isEmpty() && !state.isLoading) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        modifier = Modifier.size(44.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "Tanımlı kart bulunamadı",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Hesabınıza Kart38 tanımlayarak bakiyenizi anında takip edebilirsiniz.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = {
                                            onOpenNativeForm("Kart Tanımlama", "https://kart38.com/kart-tanimlama")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) {
                                        Text("Kart Tanımla", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(state.cards, key = { "${it.kartNo}-${it.ad}" }) { kart ->
                            val tariffType = state.tariffFor(kart)
                            val fare = TransitCalculator.fareForType(tariffType, state.fares)
                            TransitCardItem(
                                kart = kart,
                                tariffType = tariffType,
                                fareForCard = fare,
                                onCycleTariffType = { item ->
                                    val next = viewModel.cycleCardTariffType(item)
                                    Toast.makeText(
                                        context,
                                        "Kart tipi: ${next.label}",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                onCopyCardNumber = { number ->
                                    copyToClipboard(context, number)
                                    Toast.makeText(context, "Kart no kopyalandı: $number", Toast.LENGTH_SHORT).show()
                                },
                                onTopUpClick = { item: KartModel ->
                                    onOpenNativeForm(
                                        "Para Yükle (${item.ad})",
                                        "https://kart38.com/onlineislem/kartimabakiyeyukle?cardbin=${item.kartNo}&cardno=${item.kartNo}",
                                    )
                                },
                                onSubscriptionClick = { item: KartModel ->
                                    onOpenNativeForm(
                                        "Abonman (${item.ad})",
                                        "https://kart38.com/onlineislem/kartimaabonmanyukle?cardbin=${item.kartNo}&cardno=${item.kartNo}",
                                    )
                                },
                                onHistoryClick = { item: KartModel ->
                                    val link = item.extraLinks.entries.firstOrNull { (k, v) ->
                                        val kl = k.lowercase()
                                        val vl = v.lowercase()
                                        (kl.contains("hareket") || kl.contains("gecmis") || kl.contains("geçmiş") ||
                                            kl.contains("detay") || kl.contains("incele") ||
                                            vl.contains("hareket") || vl.contains("gecmis")) &&
                                            !vl.contains("bakiye") && !vl.contains("abonman")
                                    }?.value ?: "https://kart38.com/kart-hareketleri"
                                    val resolved = if (link.startsWith("http")) link else "https://kart38.com$link"
                                    onOpenHistory(item.ad, item.kartNo, resolved)
                                },
                            )
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Kart38 No", text))
}
