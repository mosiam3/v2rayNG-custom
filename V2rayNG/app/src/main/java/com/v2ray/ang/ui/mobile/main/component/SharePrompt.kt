package com.v2ray.ang.ui.mobile.main.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.v2ray.ang.handler.PingReportManager

private const val TEXT_PROMPT = "اگر از کانفیگ‌های رایگان راضی هستی، با بقیه به اشتراک بگذار"
private const val TEXT_SHARE = "به اشتراک‌گذاری"
private const val TEXT_ASK = "از کدام اپراتور استفاده می‌کنی؟"
private const val TEXT_CLOSE = "بستن"

/**
 * Small card that offers to share the free configs after a delay test.
 * The user can close it and nothing is sent.
 */
@Composable
fun SharePromptCard(
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = TEXT_PROMPT,
                    modifier = Modifier.padding(end = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Start,
                )
                IconButton(onClick = onDismiss) {
                    Text("✕", style = MaterialTheme.typography.bodyLarge)
                }
            }
            TextButton(onClick = onShare) {
                Text(TEXT_SHARE)
            }
        }
    }
}

/** Asks for the mobile operator, then closes without more questions. */
@Composable
fun OperatorPickerDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(TEXT_ASK) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OperatorButton("ADSL") { onPick(PingReportManager.OPERATOR_ADSL) }
                OperatorButton("ایرانسل") { onPick(PingReportManager.OPERATOR_IRANCELL) }
                OperatorButton("همراه اول") { onPick(PingReportManager.OPERATOR_HAMRAH_AVAL) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(TEXT_CLOSE)
            }
        },
    )
}

@Composable
private fun OperatorButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
