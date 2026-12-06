package com.furki.kart38app.ui.screens.form

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.furki.kart38app.domain.model.DynamicFieldType
import com.furki.kart38app.domain.model.DynamicFormField
import com.furki.kart38app.ui.components.NativeCaptchaField
import com.furki.kart38app.ui.theme.EmeraldAccent

/**
 * 100% WebView-free native Compose screen that fetches kart38.com forms over OkHttp,
 * renders fields and 4-digit CAPTCHA natively, and falls back to the system browser only if
 * an external 3D Secure bank gateway redirect occurs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DynamicFormScreen(
    title: String,
    targetUrl: String,
    viewModel: DynamicFormViewModel,
    onCompleted: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(targetUrl) {
        viewModel.load(targetUrl)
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
                    Text(title, fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = onCompleted) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri")
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            state.successMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldAccent,
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = state.successMessage.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onCompleted,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text("Kartlarıma Dön")
                    }
                }
            }

            state.externalUrl != null -> {
                val extUrl = state.externalUrl.orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = state.externalMessage ?: "Banka / 3D Secure Ödeme Adımı",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Güvenlik nedeniyle 3D Secure banka doğrulaması cihazınızın varsayılan tarayıcısında açılır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(extUrl)))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Tarayıcıda Ödemeyi Tamamla")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(onClick = onCompleted, shape = RoundedCornerShape(14.dp)) {
                        Text("Kartlarıma Dön")
                    }
                }
            }

            else -> {
                val page = state.page
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.errorMessage?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }

                    page?.infoMessages?.forEach { info ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = info,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                            )
                        }
                    }

                    if (page == null || (page.visibleFields.isEmpty() && !page.hasImageCaptcha)) {
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Bu işlem doğrudan sistem tarayıcısından tamamlanabilir.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Tarayıcıda Aç")
                                }
                            }
                        }
                    } else {
                        page.visibleFields.forEach { field ->
                            DynamicFieldInput(
                                field = field,
                                currentValue = state.fieldValues[field.name] ?: field.value,
                                onValueChange = { viewModel.updateField(field.name, it) },
                            )
                        }

                        if (page.hasImageCaptcha) {
                            NativeCaptchaField(
                                captchaBytes = state.captchaBytes,
                                captchaInput = state.captchaCode,
                                isLoadingCaptcha = state.isLoadingCaptcha,
                                onCaptchaInputChange = viewModel::updateCaptcha,
                                onRefreshClick = viewModel::refreshCaptcha,
                                onDoneAction = viewModel::submit,
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = viewModel::submit,
                            enabled = !state.isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            if (state.isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gönderiliyor...", fontWeight = FontWeight.Bold)
                            } else {
                                Text("Gönder", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DynamicFieldInput(
    field: DynamicFormField,
    currentValue: String,
    onValueChange: (String) -> Unit,
) {
    when (field.type) {
        DynamicFieldType.CHECKBOX -> {
            val checked = currentValue.equals("true", ignoreCase = true) || currentValue == "1"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { isChecked -> onValueChange(if (isChecked) "1" else "false") },
                )
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        DynamicFieldType.SELECT -> {
            var expanded by remember { mutableStateOf(false) }
            val selectedLabel = field.options.firstOrNull { it.first == currentValue }?.second
                ?: currentValue

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
            ) {
                OutlinedTextField(
                    value = selectedLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(field.label) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    shape = RoundedCornerShape(14.dp),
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
                                onValueChange(optVal)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }

        else -> {
            val keyboardType = when (field.type) {
                DynamicFieldType.NUMBER -> KeyboardType.Number
                DynamicFieldType.EMAIL -> KeyboardType.Email
                DynamicFieldType.PHONE -> KeyboardType.Phone
                DynamicFieldType.PASSWORD -> KeyboardType.Password
                else -> KeyboardType.Text
            }
            val visual = if (field.type == DynamicFieldType.PASSWORD) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            }

            OutlinedTextField(
                value = currentValue,
                onValueChange = onValueChange,
                label = { Text(field.label) },
                placeholder = if (field.placeholder.isNotEmpty()) {
                    { Text(field.placeholder) }
                } else null,
                singleLine = field.type != DynamicFieldType.TEXTAREA,
                minLines = if (field.type == DynamicFieldType.TEXTAREA) 3 else 1,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = visual,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
