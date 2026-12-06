package com.furki.kart38app.ui.screens.history

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.furki.kart38app.data.network.Kart38HtmlParser
import com.furki.kart38app.domain.model.DynamicFieldType
import com.furki.kart38app.domain.util.TransitCalculator
import com.furki.kart38app.ui.components.NativeCaptchaField
import com.furki.kart38app.ui.theme.EmeraldAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardHistoryScreen(
    cardName: String,
    cardNo: String,
    historyUrl: String,
    viewModel: CardHistoryViewModel,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var filterExpanded by remember(state.transactions.isEmpty()) {
        mutableStateOf(state.transactions.isEmpty())
    }

    LaunchedEffect(historyUrl, cardNo) {
        viewModel.load(historyUrl, preselectedCardNo = cardNo)
    }

    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            Toast.makeText(context, "Oturum süresi doldu, tekrar giriş yapın.", Toast.LENGTH_LONG).show()
            onSessionExpired()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Kart Hareketleri", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (cardName.isNotEmpty()) "$cardName ($cardNo)" else cardNo,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.load(historyUrl, preselectedCardNo = cardNo) }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Yenile")
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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

                state.infoMessage?.let { msg ->
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = msg,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                            )
                        }
                    }
                }

                val filterForm = state.filterForm
                if (filterForm != null) {
                    item {
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { filterExpanded = !filterExpanded },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Hareket Sorgulama Filtresi",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Icon(
                                        imageVector = if (filterExpanded) {
                                            Icons.Rounded.KeyboardArrowUp
                                        } else {
                                            Icons.Rounded.KeyboardArrowDown
                                        },
                                        contentDescription = null,
                                    )
                                }

                                AnimatedVisibility(visible = filterExpanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        filterForm.visibleFields.forEach { field ->
                                            val current = state.filterValues[field.name] ?: field.value
                                            if (field.type == DynamicFieldType.SELECT && field.options.isNotEmpty()) {
                                                var expanded by remember { mutableStateOf(false) }
                                                val labelText = field.options.firstOrNull { it.first == current }?.second ?: current
                                                ExposedDropdownMenuBox(
                                                    expanded = expanded,
                                                    onExpandedChange = { expanded = !expanded },
                                                ) {
                                                    OutlinedTextField(
                                                        value = labelText,
                                                        onValueChange = {},
                                                        readOnly = true,
                                                        label = { Text(field.label) },
                                                        trailingIcon = {
                                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                                                        },
                                                        shape = RoundedCornerShape(12.dp),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                                    )
                                                    ExposedDropdownMenu(
                                                        expanded = expanded,
                                                        onDismissRequest = { expanded = false },
                                                    ) {
                                                        field.options.forEach { (optVal, optLabel) ->
                                                            DropdownMenuItem(
                                                                text = { Text(optLabel) },
                                                                onClick = {
                                                                    viewModel.updateFilterValue(field.name, optVal)
                                                                    expanded = false
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                OutlinedTextField(
                                                    value = current,
                                                    onValueChange = { viewModel.updateFilterValue(field.name, it) },
                                                    label = { Text(field.label) },
                                                    placeholder = if (field.placeholder.isNotEmpty()) {
                                                        { Text(field.placeholder) }
                                                    } else null,
                                                    singleLine = true,
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }

                                        if (filterForm.hasImageCaptcha) {
                                            NativeCaptchaField(
                                                captchaBytes = state.captchaBytes,
                                                captchaInput = state.captchaCode,
                                                isLoadingCaptcha = state.isLoadingCaptcha,
                                                onCaptchaInputChange = viewModel::updateCaptcha,
                                                onRefreshClick = viewModel::refreshCaptcha,
                                                onDoneAction = viewModel::submitFilter,
                                            )
                                        }

                                        Button(
                                            onClick = viewModel::submitFilter,
                                            enabled = !state.isSubmittingFilter,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                        ) {
                                            if (state.isSubmittingFilter) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Sorgulanıyor...")
                                            } else {
                                                Text("Hareketleri Getir", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.transactions.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.List,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Görüntülenecek kart hareketi bulunamadı",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Yukarıdaki filtreden kart veya tarih seçip sorgulayabilirsiniz.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(historyUrl)))
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Kart38'de Hareketleri Aç")
                                }
                            }
                        }
                    }
                } else {
                    items(state.transactions) { tx ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = tx.description,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${tx.dateText} • ${tx.type}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Surface(
                                        color = if (tx.isCredit) {
                                            EmeraldAccent.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        val formattedAmount = tx.amountValue?.let { amt ->
                                            val absAmt = kotlin.math.abs(amt)
                                            val sign = if (tx.isCredit) "+" else "-"
                                            "$sign${TransitCalculator.formatTl(absAmt)}"
                                        } ?: tx.amountText
                                        Text(
                                            text = formattedAmount,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (tx.isCredit) {
                                                Color(0xFF059669)
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (tx.balanceAfterText.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        val formattedBal = Kart38HtmlParser.parseTurkishCurrency(tx.balanceAfterText)
                                            ?.let(TransitCalculator::formatTl)
                                            ?: tx.balanceAfterText
                                        Text(
                                            text = "Kalan: $formattedBal",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}
