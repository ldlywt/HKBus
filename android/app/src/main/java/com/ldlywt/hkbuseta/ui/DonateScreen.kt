package com.ldlywt.hkbuseta.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ldlywt.hkbuseta.R

private const val KOFI_URL = "https://ko-fi.com/ldlywt"

/** The author's Alipay collection code content (decoded from the QR code). */
private const val ALIPAY_QR_URL = "https://qr.alipay.com/fkx177035pbjapxyrsyca48"

/**
 * Support / donate page, opened from Settings. HKBus is free and open source
 * and every feature stays free; donations are purely voluntary, via
 * Ko-fi, the author's WeChat Pay QR code, or an Alipay button that jumps
 * straight into the Alipay app (same approach as IdeaMemo). The WeChat QR
 * code is a vector drawable generated from the original code and verified
 * by round-trip decoding.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DonateScreen(onBack: () -> Unit) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val savedText = stringResource(R.string.donate_saved)
    val saveFailedText = stringResource(R.string.donate_save_failed)

    fun saveQr(drawableRes: Int, fileName: String) {
        val ok = saveQrToGallery(context, drawableRes, fileName)
        Toast.makeText(
            context,
            if (ok) savedText else saveFailedText,
            Toast.LENGTH_SHORT,
        ).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 6.dp,
            bottom = glassNavBottomContentPadding(),
        ),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onBack)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.donate_title),
                    color = palette.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(12.dp))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Star,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.donate_body),
                        color = palette.sub,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            SectionTitle(stringResource(R.string.donate_kofi))
            AppCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(KOFI_URL)),
                        )
                    }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Ko-fi · ko-fi.com/ldlywt",
                            color = palette.ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(R.string.donate_kofi_sub),
                            color = palette.sub,
                            fontSize = 12.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(
                            stringResource(R.string.donate_open),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            QrCard(
                titleRes = R.string.donate_wechat,
                hintRes = R.string.donate_wechat_hint,
                drawableRes = R.drawable.ic_wechat_pay_qr,
                onSave = { saveQr(R.drawable.ic_wechat_pay_qr, "hkbus-wechat-pay.png") },
            )
            AlipayCard()

            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.donate_thanks),
                color = palette.sub,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * Alipay entry: a button that jumps straight into the Alipay app's
 * collection page, ported from IdeaMemo's DonateUtils.openALiPay.
 */
@Composable
private fun AlipayCard() {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val failedText = stringResource(R.string.donate_alipay_failed)
    SectionTitle(stringResource(R.string.donate_alipay))
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            if (!openAlipay(context)) {
                Toast.makeText(context, failedText, Toast.LENGTH_SHORT).show()
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.donate_alipay),
                    color = palette.ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.donate_alipay_hint),
                    color = palette.sub,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1677FF))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text(
                    stringResource(R.string.donate_alipay_open),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Opens the author's Alipay collection page in the Alipay app via the
 * alipayqr scheme, exactly as IdeaMemo does. Returns false when Alipay
 * is not installed or the jump fails, so the caller can show a hint.
 */
private fun openAlipay(context: Context): Boolean {
    val qrcode = Uri.encode("$ALIPAY_QR_URL?_s=web-other")
    val url = "intent://platformapi/startapp?saId=10000007" +
        "&clientVersion=3.7.0.0718&qrcode=$qrcode" +
        "&_t=${System.currentTimeMillis()}" +
        "#Intent;scheme=alipayqr;package=com.eg.android.AlipayGphone;end"
    return runCatching {
        val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QrCard(
    titleRes: Int,
    hintRes: Int,
    drawableRes: Int,
    onSave: () -> Unit,
) {
    val palette = LocalPalette.current
    SectionTitle(stringResource(titleRes))
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onSave,
                    )
                    .padding(12.dp),
            ) {
                Image(
                    painter = painterResource(drawableRes),
                    contentDescription = stringResource(titleRes),
                    modifier = Modifier.size(216.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(hintRes),
                color = palette.sub,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft)
                    .combinedClickable(
                        onClick = onSave,
                        onLongClick = onSave,
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    stringResource(R.string.donate_save_qr),
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Renders the QR vector drawable to a PNG in Pictures/HKBus. */
private fun saveQrToGallery(
    context: Context,
    drawableRes: Int,
    fileName: String,
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return runCatching {
        val drawable = ContextCompat.getDrawable(
            context,
            drawableRes,
        ) ?: return false
        val size = 1230
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/HKBus")
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        true
    }.getOrDefault(false)
}
