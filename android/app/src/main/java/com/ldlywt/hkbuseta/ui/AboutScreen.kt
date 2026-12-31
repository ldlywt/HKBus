package com.ldlywt.hkbuseta.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldlywt.hkbuseta.R

private const val REPO_URL = "https://github.com/ldlywt/HkBus"
private const val RELEASES_URL = "$REPO_URL/releases"
private const val ISSUES_URL = "$REPO_URL/issues"
private const val PRIVACY_URL =
    "https://github.com/ldlywt/HKBus/blob/master/docs/privacy-policy.md"
private const val LICENSE_URL = "$REPO_URL/blob/master/LICENSE"

/**
 * About page, modelled on NeriPlayer's about screen: centred app icon with
 * a soft glow, name + slogan, version chips, then grouped white cards
 * (update / support, build info, project links) and a footer pill.
 * Support, feedback, privacy and the GitHub link live only here; Settings
 * keeps a single About entry so nothing is duplicated.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenDonate: () -> Unit,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current

    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    val versionCode = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION") info.versionCode.toLong()
            }
        }.getOrNull()
    }
    val abi = remember { Build.SUPPORTED_ABIS.firstOrNull() }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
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
                    stringResource(R.string.about_title),
                    color = palette.ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(148.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        palette.accent.copy(alpha = 0.28f),
                                        Color.Transparent,
                                    ),
                                ),
                                CircleShape,
                            ),
                    )
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher),
                        contentDescription = null,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(24.dp)),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.app_name),
                    color = palette.ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.about_slogan),
                    color = palette.sub,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (versionName.isNotEmpty()) {
                        AboutChip(versionName, highlighted = true)
                    }
                    AboutChip(stringResource(R.string.about_release))
                    if (abi != null) AboutChip(abi)
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    AboutRow(
                        icon = AppIcons.Refresh,
                        title = stringResource(R.string.about_update),
                        subtitle = stringResource(R.string.about_update_sub),
                        trailing = "›",
                    ) { openUrl(RELEASES_URL) }
                    AboutDivider()
                    AboutRow(
                        icon = AppIcons.Star,
                        title = stringResource(R.string.donate_title),
                        subtitle = stringResource(R.string.donate_entry_sub),
                        trailing = "›",
                    ) { onOpenDonate() }
                }
            }
        }

        item {
            SectionTitle(stringResource(R.string.about_build_info))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    AboutRow(
                        icon = AppIcons.Refresh,
                        title = stringResource(R.string.about_version),
                        subtitle = if (versionCode != null) {
                            "$versionName ($versionCode)"
                        } else {
                            versionName
                        },
                        trailing = null,
                    ) {}
                }
            }
        }

        item {
            SectionTitle(stringResource(R.string.about_project))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    AboutRow(
                        icon = AppIcons.Bus,
                        title = stringResource(R.string.about_source),
                        subtitle = "github.com/ldlywt/HkBus",
                        trailing = "↗",
                    ) { openUrl(REPO_URL) }
                    AboutDivider()
                    AboutRow(
                        icon = AppIcons.Search,
                        title = stringResource(R.string.feedback),
                        subtitle = stringResource(R.string.about_feedback_sub),
                        trailing = "↗",
                    ) { openUrl(ISSUES_URL) }
                    AboutDivider()
                    AboutRow(
                        icon = AppIcons.Pin,
                        title = stringResource(R.string.privacy_policy),
                        subtitle = stringResource(R.string.privacy_policy_sub),
                        trailing = "↗",
                    ) { openUrl(PRIVACY_URL) }
                    AboutDivider()
                    AboutRow(
                        icon = AppIcons.Check,
                        title = stringResource(R.string.about_license),
                        subtitle = "GNU General Public License v3.0",
                        trailing = "↗",
                    ) { openUrl(LICENSE_URL) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.about_fork_note),
                color = palette.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        stringResource(R.string.about_footer),
                        color = palette.sub,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "© ldlywt",
                    color = palette.sub,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun AboutChip(text: String, highlighted: Boolean = false) {
    val palette = LocalPalette.current
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (highlighted) palette.accentSoft else palette.card)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            color = if (highlighted) palette.accent else palette.sub,
            fontSize = 12.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun AboutDivider() {
    val palette = LocalPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 44.dp)
            .height(1.dp)
            .background(palette.line),
    )
}

@Composable
private fun AboutRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    trailing: String?,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = trailing != null) { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = palette.ink,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = palette.sub, fontSize = 12.sp)
            }
        }
        if (trailing != null) {
            Text(trailing, color = palette.sub, fontSize = 16.sp)
        }
    }
}
