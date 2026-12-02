package my.hana.meena.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.hana.meena.R
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaOnAccent
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextSecondary
import my.hana.meena.theme.MeenaTextWhite

/**
 * Builds a vCard 3.0 string from the card fields.
 * https://www.rfc-editor.org/rfc/rfc6350
 */
fun buildVCard(
    name: String,
    title: String,
    company: String,
    email: String,
    phone: String,
    website: String
): String = buildString {
    appendLine("BEGIN:VCARD")
    appendLine("VERSION:3.0")
    if (name.isNotBlank()) {
        val parts = name.trim().split(" ", limit = 2)
        val first = parts.getOrElse(0) { "" }
        val last = parts.getOrElse(1) { "" }
        appendLine("N:$last;$first;;;")
        appendLine("FN:${name.trim()}")
    }
    if (title.isNotBlank()) appendLine("TITLE:${title.trim()}")
    if (company.isNotBlank()) appendLine("ORG:${company.trim()}")
    if (email.isNotBlank()) appendLine("EMAIL:${email.trim()}")
    if (phone.isNotBlank()) appendLine("TEL:${phone.trim()}")
    if (website.isNotBlank()) appendLine("URL:${website.trim()}")
    appendLine("END:VCARD")
}

/**
 * Generates a QR code bitmap from text using ZXing (already in the project for the scanner).
 */
fun generateQrBitmap(text: String, sizePx: Int = 512): ImageBitmap? {
    if (text.isBlank()) return null
    return try {
        val hints = mapOf(
            com.google.zxing.EncodeHintType.MARGIN to 1,
            com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M
        )
        val matrix = com.google.zxing.MultiFormatWriter().encode(
            text, com.google.zxing.BarcodeFormat.QR_CODE, sizePx, sizePx, hints
        )
        val bitmap = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        bitmap.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

/**
 * Full-screen business card sub-page with vCard QR code.
 * Metro style: large light name, clean details, square QR at the bottom.
 */
@Composable
fun BusinessCardPage(
    name: String,
    title: String,
    company: String,
    email: String,
    phone: String,
    website: String,
    customHtml: String,
    onBack: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val vcard = remember(name, title, company, email, phone, website) {
        buildVCard(name, title, company, email, phone, website)
    }
    val qrBitmap = remember(vcard) { generateQrBitmap(vcard) }
    val hasAnyField = name.isNotBlank() || title.isNotBlank() || email.isNotBlank()
    val useCustomHtml = customHtml.isNotBlank() && hasAnyField

    // For custom HTML: generate QR as base64 data URI
    val qrBase64 = remember(vcard) {
        generateQrBitmap(vcard, 300)?.let { bmp ->
            val stream = java.io.ByteArrayOutputStream()
            val androidBmp = android.graphics.Bitmap.createBitmap(
                bmp.width, bmp.height, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(androidBmp)
            canvas.drawColor(android.graphics.Color.WHITE)
            // Copy pixels from ImageBitmap to Android Bitmap
            val buffer = IntArray(bmp.width * bmp.height)
            bmp.readPixels(buffer)
            androidBmp.setPixels(buffer, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            androidBmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)
            "data:image/png;base64," + android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
        } ?: ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MeenaBlack)
    ) {
        if (useCustomHtml) {
            // Custom HTML card rendered in a WebView
            val renderedHtml = remember(customHtml, name, title, company, email, phone, website, qrBase64) {
                customHtml
                    .replace("{{name}}", name)
                    .replace("{{title}}", title)
                    .replace("{{company}}", company)
                    .replace("{{email}}", email)
                    .replace("{{phone}}", phone)
                    .replace("{{website}}", website)
                    .replace("{{qr}}", qrBase64)
                    .replace("{{vcard}}", vcard.replace("\n", "\\n"))
            }
            Column(modifier = Modifier.fillMaxSize()) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.webkit.WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            loadDataWithBaseURL(null, renderedHtml, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                // Back button below the WebView
                Text(
                    text = stringResource(R.string.action_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable(onClick = onBack)
                        .padding(MeenaSpacing.l)
                )
            }
        } else {
        // Default Metro layout
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = MeenaSpacing.l),
            verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)
        ) {
            item { Spacer(modifier = Modifier.height(MeenaSpacing.l)) }

            if (hasAnyField) {
                // Name as hero
                item {
                    if (name.isNotBlank()) {
                        Text(
                            text = name.lowercase(),
                            style = MaterialTheme.typography.displayLarge,
                            color = MeenaTextWhite
                        )
                    }
                }

                // Title + company as accent tile
                if (title.isNotBlank() || company.isNotBlank()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(accent)
                                .padding(MeenaSpacing.l)
                        ) {
                            Column {
                                if (title.isNotBlank()) {
                                    Text(
                                        text = title.lowercase(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MeenaOnAccent
                                    )
                                }
                                if (company.isNotBlank()) {
                                    Text(
                                        text = company.lowercase(),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MeenaOnAccent
                                    )
                                }
                            }
                        }
                    }
                }

                // Contact details
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                        if (email.isNotBlank()) {
                            CardDetailRow(
                                label = stringResource(R.string.card_email),
                                value = email.lowercase()
                            )
                        }
                        if (phone.isNotBlank()) {
                            CardDetailRow(
                                label = stringResource(R.string.card_phone),
                                value = phone
                            )
                        }
                        if (website.isNotBlank()) {
                            CardDetailRow(
                                label = stringResource(R.string.card_website),
                                value = website.lowercase()
                            )
                        }
                    }
                }

                // QR code
                if (qrBitmap != null) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.height(MeenaSpacing.m))
                            Text(
                                text = stringResource(R.string.card_scan_to_save),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted
                            )
                            Spacer(modifier = Modifier.height(MeenaSpacing.m))
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = stringResource(R.string.card_qr_description),
                                modifier = Modifier.size(200.dp)
                            )
                        }
                    }
                }
            } else {
                item {
                    Text(
                        text = stringResource(R.string.card_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeenaTextMuted
                    )
                    Spacer(modifier = Modifier.height(MeenaSpacing.m))
                    Text(
                        text = stringResource(R.string.card_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            }

            // Back button
            item {
                Text(
                    text = stringResource(R.string.action_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable(onClick = onBack)
                        .padding(vertical = MeenaSpacing.l)
                )
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
        } // end else (default Metro layout)
    }

    androidx.activity.compose.BackHandler(onBack = onBack)
}

@Composable
private fun CardDetailRow(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MeenaTextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MeenaTextWhite
        )
    }
}
