/*
 * Copyright (C) 2026 The AviumUI Project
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

package org.exthm.featuresettings.ui.statusbar

import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.exthm.featuresettings.R
import org.exthm.featuresettings.ui.compose.FeatureSettingsScaffold
import org.exthm.featuresettings.ui.compose.FeatureSettingsTheme
import org.exthm.featuresettings.ui.compose.SettingsCardGroup
import org.exthm.featuresettings.ui.compose.SettingsPreferenceItem
import org.exthm.featuresettings.ui.compose.SettingsSectionHeader
import org.exthm.featuresettings.ui.compose.SettingsSwitchItem
import org.exthm.featuresettings.ui.compose.cardPositionFor

private const val ICON_BLACKLIST_KEY = "icon_blacklist"

private data class StatusBarIconItem(
    val slotResId: Int,
    @StringRes val titleRes: Int,
)

class StatusBarIconsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FeatureSettingsTheme {
                StatusBarIconsScreen(onBack = { finish() })
            }
        }
    }
}

private fun readHiddenSlots(context: Context): Set<String> {
    val raw = Settings.Secure.getStringForUser(
        context.contentResolver,
        ICON_BLACKLIST_KEY,
        UserHandle.USER_CURRENT,
    ) ?: return emptySet()
    return raw.split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()
}

private fun writeHiddenSlots(context: Context, slots: Set<String>) {
    val value = slots.filter { it.isNotEmpty() }.sorted().joinToString(",")
    Settings.Secure.putStringForUser(
        context.contentResolver,
        ICON_BLACKLIST_KEY,
        value,
        UserHandle.USER_CURRENT,
    )
}

@Composable
private fun StatusBarIconsScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    val connectivityItems = remember {
        listOf(
            StatusBarIconItem(com.android.internal.R.string.status_bar_wifi, R.string.sb_icon_wifi),
            StatusBarIconItem(com.android.internal.R.string.status_bar_mobile, R.string.sb_icon_mobile),
            StatusBarIconItem(com.android.internal.R.string.status_bar_airplane, R.string.sb_icon_airplane),
            StatusBarIconItem(com.android.internal.R.string.status_bar_hotspot, R.string.sb_icon_hotspot),
            StatusBarIconItem(com.android.internal.R.string.status_bar_bluetooth, R.string.sb_icon_bluetooth),
            StatusBarIconItem(com.android.internal.R.string.status_bar_nfc, R.string.sb_icon_nfc),
            StatusBarIconItem(com.android.internal.R.string.status_bar_vpn, R.string.sb_icon_vpn),
            StatusBarIconItem(com.android.internal.R.string.status_bar_data_saver, R.string.sb_icon_data_saver),
            StatusBarIconItem(com.android.internal.R.string.status_bar_ethernet, R.string.sb_icon_ethernet),
            StatusBarIconItem(com.android.internal.R.string.status_bar_call_strength, R.string.sb_icon_call_strength),
        )
    }

    val systemItems = remember {
        listOf(
            StatusBarIconItem(com.android.internal.R.string.status_bar_clock, R.string.sb_icon_clock),
            StatusBarIconItem(com.android.internal.R.string.status_bar_battery, R.string.sb_icon_battery),
            StatusBarIconItem(com.android.internal.R.string.status_bar_alarm_clock, R.string.sb_icon_alarm),
            StatusBarIconItem(com.android.internal.R.string.status_bar_zen, R.string.sb_icon_zen),
            StatusBarIconItem(com.android.internal.R.string.status_bar_volume, R.string.sb_icon_volume),
            StatusBarIconItem(com.android.internal.R.string.status_bar_location, R.string.sb_icon_location),
            StatusBarIconItem(com.android.internal.R.string.status_bar_rotate, R.string.sb_icon_rotate),
            StatusBarIconItem(com.android.internal.R.string.status_bar_headset, R.string.sb_icon_headset),
            StatusBarIconItem(com.android.internal.R.string.status_bar_cast, R.string.sb_icon_cast),
            StatusBarIconItem(com.android.internal.R.string.status_bar_managed_profile, R.string.sb_icon_managed_profile),
        )
    }

    var hiddenSlots by remember { mutableStateOf(readHiddenSlots(context)) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                hiddenSlots = readHiddenSlots(context)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(ICON_BLACKLIST_KEY),
            false,
            observer,
            UserHandle.USER_CURRENT,
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    fun setSlotVisible(slot: String, visible: Boolean) {
        val updated = hiddenSlots.toMutableSet()
        if (visible) {
            updated.remove(slot)
        } else {
            updated.add(slot)
        }
        hiddenSlots = updated
        writeHiddenSlots(context, updated)
    }

    FeatureSettingsScaffold(
        title = stringResource(R.string.status_bar_icons_title),
        showBackButton = true,
        onBack = onBack,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header_connectivity") {
                SettingsSectionHeader(
                    title = stringResource(R.string.status_bar_icons_category_connectivity),
                )
            }
            item(key = "group_connectivity") {
                SettingsCardGroup {
                    connectivityItems.forEachIndexed { index, item ->
                        val slot = remember(item.slotResId) { context.getString(item.slotResId) }
                        val isVisible = slot !in hiddenSlots
                        SettingsSwitchItem(
                            title = stringResource(item.titleRes),
                            checked = isVisible,
                            onCheckedChange = { checked -> setSlotVisible(slot, checked) },
                            position = cardPositionFor(index, connectivityItems.size),
                        )
                    }
                }
            }

            item(key = "header_system") {
                SettingsSectionHeader(
                    title = stringResource(R.string.status_bar_icons_category_system),
                )
            }
            item(key = "group_system") {
                SettingsCardGroup {
                    systemItems.forEachIndexed { index, item ->
                        val slot = remember(item.slotResId) { context.getString(item.slotResId) }
                        val isVisible = slot !in hiddenSlots
                        SettingsSwitchItem(
                            title = stringResource(item.titleRes),
                            checked = isVisible,
                            onCheckedChange = { checked -> setSlotVisible(slot, checked) },
                            position = cardPositionFor(index, systemItems.size),
                        )
                    }
                }
            }

            item(key = "group_reset") {
                SettingsCardGroup {
                    SettingsPreferenceItem(
                        title = stringResource(R.string.status_bar_icons_reset),
                        summary = stringResource(R.string.status_bar_icons_reset_summary),
                        enabled = hiddenSlots.isNotEmpty(),
                        onClick = {
                            hiddenSlots = emptySet()
                            writeHiddenSlots(context, emptySet())
                        },
                    )
                }
            }
        }
    }
}
