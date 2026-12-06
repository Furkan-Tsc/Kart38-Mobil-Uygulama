package com.furki.kart38app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Displays kart38.com's 4-digit CAPTCHA image inside Compose for direct user verification.
 */
@Composable
fun NativeCaptchaField(
    captchaBytes: ByteArray,
    captchaInput: String,
    isLoadingCaptcha: Boolean,
    onCaptchaInputChange: (String) -> Unit,
    onRefreshClick: () -> Unit,
    onDoneAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val imageBitmap = remember(captchaBytes) {
        if (captchaBytes.isNotEmpty()) {
            runCatching {
                BitmapFactory.decodeByteArray(captchaBytes, 0, captchaBytes.size)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoadingCaptcha -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = Color(0xFF0B2E6B),
                        )
                    }
                    imageBitmap != null -> {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Güvenlik kodu görseli",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .padding(horizontal = 6.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    else -> {
                        Text(
                            text = "Kod yüklenemedi",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569),
                        )
                    }
                }
            }

            IconButton(
                onClick = onRefreshClick,
                enabled = !isLoadingCaptcha,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Güvenlik kodunu yenile",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        OutlinedTextField(
            value = captchaInput,
            onValueChange = { next ->
                val digitsOnly = next.filter { it.isDigit() }.take(4)
                onCaptchaInputChange(digitsOnly)
            },
            label = { Text("Güvenlik Kodu") },
            placeholder = { Text("4 haneli kod") },
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onDoneAction() },
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
