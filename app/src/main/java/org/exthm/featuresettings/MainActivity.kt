/*
 * Copyright (C) 2025-2026 The AviumUI Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.exthm.featuresettings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.exthm.featuresettings.ui.compose.FeatureSettingsScaffold
import org.exthm.featuresettings.ui.compose.FeatureSettingsTheme
import org.exthm.featuresettings.ui.compose.SettingsChevron
import org.exthm.featuresettings.ui.compose.animateSettingsItem
import org.exthm.featuresettings.ui.settings.SettingsCategory
import org.exthm.featuresettings.ui.support.SupportActivity

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        title = getString(R.string.app_name)
        setContent {
            FeatureSettingsTheme {
                FeatureHomeScreen(
                    onBack = { finish() },
                    onOpenCategory = { category ->
                        if (category == SettingsCategory.PRIVACY_SECURITY) {
                            openSensorControl(this)
                        } else {
                            startActivity(CategoryActivity.newIntent(this, category))
                        }
                    },
                    onOpenSupport = {
                        startActivity(SupportActivity.newIntent(this))
                    },
                )
            }
        }
    }

    companion object {
        internal const val AVIUM_PERMISSION_PACKAGE = "org.avium.permission"
        internal const val AVIUM_SENSOR_ACTIVITY =
            "org.avium.permission.ui.sensor.SensorPermissionsActivity"
        internal const val AVIUM_PERMISSION_HOME_ACTIVITY =
            "org.avium.permission.ui.compose.PermissionHomeComposeActivity"

        internal fun sensorControlIntent(): Intent =
            Intent().setClassName(AVIUM_PERMISSION_PACKAGE, AVIUM_SENSOR_ACTIVITY)

        internal fun permissionHomeIntent(): Intent =
            Intent().setClassName(AVIUM_PERMISSION_PACKAGE, AVIUM_PERMISSION_HOME_ACTIVITY)

        internal fun openSensorControl(context: Context) {
            val pm = context.packageManager
            val target = sensorControlIntent().takeIf { it.resolveActivity(pm) != null }
                ?: permissionHomeIntent().takeIf { it.resolveActivity(pm) != null }
                ?: return
            runCatching { context.startActivity(target) }
        }
    }
}

private data class HomeTileData(
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    @DrawableRes val iconRes: Int,
    val onClick: () -> Unit,
)

@Composable
private fun FeatureHomeScreen(
    onBack: () -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit,
    onOpenSupport: () -> Unit,
) {
    val tiles = listOf(
        HomeTileData(
            titleRes = SettingsCategory.STATUS_BAR.titleRes,
            summaryRes = SettingsCategory.STATUS_BAR.summaryRes,
            iconRes = SettingsCategory.STATUS_BAR.iconRes,
            onClick = { onOpenCategory(SettingsCategory.STATUS_BAR) },
        ),
        HomeTileData(
            titleRes = SettingsCategory.SYSTEM.titleRes,
            summaryRes = SettingsCategory.SYSTEM.summaryRes,
            iconRes = SettingsCategory.SYSTEM.iconRes,
            onClick = { onOpenCategory(SettingsCategory.SYSTEM) },
        ),
        HomeTileData(
            titleRes = SettingsCategory.DESKTOP.titleRes,
            summaryRes = SettingsCategory.DESKTOP.summaryRes,
            iconRes = SettingsCategory.DESKTOP.iconRes,
            onClick = { onOpenCategory(SettingsCategory.DESKTOP) },
        ),
        HomeTileData(
            titleRes = SettingsCategory.LOCKSCREEN.titleRes,
            summaryRes = SettingsCategory.LOCKSCREEN.summaryRes,
            iconRes = SettingsCategory.LOCKSCREEN.iconRes,
            onClick = { onOpenCategory(SettingsCategory.LOCKSCREEN) },
        ),
        HomeTileData(
            titleRes = SettingsCategory.PRIVACY_SECURITY.titleRes,
            summaryRes = SettingsCategory.PRIVACY_SECURITY.summaryRes,
            iconRes = SettingsCategory.PRIVACY_SECURITY.iconRes,
            onClick = { onOpenCategory(SettingsCategory.PRIVACY_SECURITY) },
        ),
        HomeTileData(
            titleRes = R.string.support_title,
            summaryRes = R.string.support_tile_summary,
            iconRes = R.drawable.ic_flower,
            onClick = onOpenSupport,
        ),
    )

    FeatureSettingsScaffold(
        title = stringResource(R.string.app_name),
        showBackButton = true,
        onBack = onBack,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "home_header") {
                HomeHeaderCard(modifier = animateSettingsItem())
            }

            val rows = tiles.chunked(2)
            rows.forEachIndexed { rowIndex, rowTiles ->
                item(key = "home_row_$rowIndex") {
                    Row(
                        modifier = animateSettingsItem(
                            Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max)
                                .padding(horizontal = 16.dp),
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowTiles.forEach { tile ->
                            FeatureHomeTile(
                                title = stringResource(tile.titleRes),
                                summary = stringResource(tile.summaryRes),
                                iconRes = tile.iconRes,
                                onClick = tile.onClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                        if (rowTiles.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeaderCard(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_features_page),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(200.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.main_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.main_ps),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun FeatureHomeTile(
    title: String,
    summary: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                SettingsChevron(modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
