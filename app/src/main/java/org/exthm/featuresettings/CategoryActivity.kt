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
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.exthm.featuresettings.tee.TeeSoftDebugActivity
import org.exthm.featuresettings.ui.statusbar.StatusBarIconsActivity
import org.exthm.featuresettings.ui.compose.FeatureSettingsScaffold
import org.exthm.featuresettings.ui.compose.FeatureSettingsTheme
import org.exthm.featuresettings.ui.compose.SettingsCardGroup
import org.exthm.featuresettings.ui.compose.SettingsCardPosition
import org.exthm.featuresettings.ui.compose.SettingsPreferenceItem
import org.exthm.featuresettings.ui.compose.SettingsSectionHeader
import org.exthm.featuresettings.ui.compose.SettingsSwitchItem
import org.exthm.featuresettings.ui.compose.animateSettingsItem
import org.exthm.featuresettings.ui.compose.cardPositionFor
import org.exthm.featuresettings.ui.settings.SettingsCategory
import org.exthm.featuresettings.utils.SystemPropertiesHelper
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

class CategoryActivity : ComponentActivity() {

    private data class ProfileImeState(
        val userId: Int,
        @StringRes val titleRes: Int,
        val enabled: Boolean,
    )

    private enum class PromptControlTarget {
        LAUNCH,
        CLIPBOARD,
    }

    private data class PromptControlOption(
        val level: Int,
        @StringRes val labelRes: Int,
        @StringRes val summaryRes: Int,
    )

    private lateinit var category: SettingsCategory
    private val ioWorker = Executors.newSingleThreadExecutor()

    // Status Bar
    private var statusbarColoredIcons by mutableStateOf(false)
    private var statusbarNotifCount by mutableStateOf(false)
    private var privacyIndicatorShowSystemApps by mutableStateOf(false)
    private var statusBarLyric by mutableStateOf(false)
    private var showMediaSquiggleAnimation by mutableStateOf(true)

    // Desktop
    private var launcherBlur by mutableStateOf(false)
    private var canOpenDesktopMoreSettings by mutableStateOf(false)

    // Lockscreen
    private var musicLockscreen by mutableStateOf(false)
    private var musicLockscreenUnlock by mutableStateOf(false)
    private var customLockscreen by mutableStateOf(false)
    private var depthWallpaper by mutableStateOf(false)
    private var lockscreenDim by mutableStateOf(false)

    // System
    private var fakeBlUnlockForcedOn by mutableStateOf(false)
    private var fakeBlUnlock by mutableStateOf(false)
    private var showFakeBlLockedDialog by mutableStateOf(false)
    private var showRebootDialog by mutableStateOf(false)
    private var vbmetaUpdate by mutableStateOf(false)
    private var force6GhzHotspot by mutableStateOf(false)
    private var forceScreenshot by mutableStateOf(false)
    private var mistouchPrevention by mutableStateOf(true)
    private var mistouchAutoSleep by mutableStateOf(true)
    private var unlockedSmartMistouch by mutableStateOf(false)
    private var gmsEnabled by mutableStateOf(false)
    private var launchPromptControlLevel by mutableIntStateOf(PROMPT_CONTROL_DEFAULT)
    private var clipboardPromptControlLevel by mutableIntStateOf(PROMPT_CONTROL_DEFAULT)
    private var activePromptControlDialog by mutableStateOf<PromptControlTarget?>(null)
    private var profileImeItems by mutableStateOf<List<ProfileImeState>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val categoryId = intent.getStringExtra(EXTRA_CATEGORY)
        category = SettingsCategory.fromId(categoryId)
        if (category == SettingsCategory.PRIVACY_SECURITY) {
            MainActivity.openSensorControl(this)
            finish()
            return
        }

        title = getString(category.titleRes)
        refreshState()

        setContent {
            FeatureSettingsTheme {
                CategoryScreen(
                    category = category,
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::category.isInitialized && category != SettingsCategory.PRIVACY_SECURITY) {
            refreshState()
        }
    }

    override fun onDestroy() {
        ioWorker.shutdown()
        super.onDestroy()
    }

    private fun refreshState() {
        when (category) {
            SettingsCategory.STATUS_BAR -> loadStatusBarState()
            SettingsCategory.DESKTOP -> loadDesktopState()
            SettingsCategory.PRIVACY_SECURITY -> Unit
            SettingsCategory.LOCKSCREEN -> loadLockscreenState()
            SettingsCategory.SYSTEM -> loadSystemState()
        }
    }

    private fun loadStatusBarState() {
        statusbarColoredIcons =
            Settings.System.getInt(contentResolver, STATUSBAR_COLORED_ICONS_KEY, 0) == 1
        statusbarNotifCount =
            Settings.System.getInt(contentResolver, STATUSBAR_NOTIF_COUNT_KEY, 0) == 1
        privacyIndicatorShowSystemApps =
            Settings.System.getInt(contentResolver, PRIVACY_INDICATOR_SHOW_SYSTEM_APPS_KEY, 0) == 1
        statusBarLyric = getLyricEnabled()
        showMediaSquiggleAnimation =
            Settings.Secure.getInt(contentResolver, SHOW_MEDIA_SQUIGGLE_ANIMATION_KEY, 1) == 1
    }

    private fun loadDesktopState() {
        launcherBlur = SystemPropertiesHelper.getBoolean(LAUNCHER_BLUR_KEY, false)
        canOpenDesktopMoreSettings = desktopMoreSettingsIntent().resolveActivity(packageManager) != null
    }

    private fun loadLockscreenState() {
        musicLockscreen = SystemPropertiesHelper.getBoolean(MUSIC_LOCKSCREEN_KEY, false)
        musicLockscreenUnlock = SystemPropertiesHelper.getBoolean(MUSIC_LOCKSCREEN_UNLOCK_KEY, false)
        syncDepthWallpaperDependency()
        lockscreenDim = SystemPropertiesHelper.getBoolean(LOCKSCREEN_DIM_KEY, false)
    }

    private fun loadSystemState() {
        val forced = isFakeBlUnlockForcedOn()
        fakeBlUnlockForcedOn = forced
        fakeBlUnlock = if (forced) true else readFakeBlUnlockFromConfig()
        vbmetaUpdate = SystemPropertiesHelper.getBoolean(VBMETA_UPDATE_PROP_KEY, false)
        force6GhzHotspot = SystemPropertiesHelper.getBoolean(FORCE_6GHZ_HOTSPOT_PROPERTY, false)
        forceScreenshot = SystemPropertiesHelper.getBoolean(FORCE_SCREENSHOT_KEY, false)
        mistouchPrevention =
            Settings.Secure.getInt(contentResolver, MISTOUCH_PREVENTION_KEY, 1) == 1
        mistouchAutoSleep =
            Settings.Secure.getInt(contentResolver, MISTOUCH_AUTO_SLEEP_KEY, 1) == 1
        unlockedSmartMistouch =
            Settings.Secure.getInt(contentResolver, UNLOCKED_SMART_MISTOUCH_KEY, 0) == 1
        gmsEnabled = Settings.Secure.getInt(contentResolver, GMS_ENABLED_KEY, 0) == 1
        launchPromptControlLevel = normalizePromptControlLevel(
            Settings.Secure.getInt(
                contentResolver,
                AVIUM_LAUNCH_PROMPT_LEVEL_KEY,
                PROMPT_CONTROL_DEFAULT,
            ),
        )
        clipboardPromptControlLevel = normalizePromptControlLevel(
            Settings.Secure.getInt(
                contentResolver,
                AVIUM_CLIPBOARD_PROMPT_LEVEL_KEY,
                PROMPT_CONTROL_DEFAULT,
            ),
        )
        loadProfileImeState()
    }

    private fun normalizePromptControlLevel(raw: Int): Int = when (raw) {
        PROMPT_CONTROL_MINIMAL, PROMPT_CONTROL_STANDARD, PROMPT_CONTROL_FULL -> raw
        else -> PROMPT_CONTROL_DEFAULT
    }

    private fun updatePromptControlLevel(target: PromptControlTarget, level: Int) {
        val normalized = normalizePromptControlLevel(level)
        val key = when (target) {
            PromptControlTarget.LAUNCH -> AVIUM_LAUNCH_PROMPT_LEVEL_KEY
            PromptControlTarget.CLIPBOARD -> AVIUM_CLIPBOARD_PROMPT_LEVEL_KEY
        }
        val saved = Settings.Secure.putInt(contentResolver, key, normalized)
        if (saved) {
            when (target) {
                PromptControlTarget.LAUNCH -> launchPromptControlLevel = normalized
                PromptControlTarget.CLIPBOARD -> clipboardPromptControlLevel = normalized
            }
        }
    }

    private fun promptControlOptions(target: PromptControlTarget): List<PromptControlOption> =
        when (target) {
            PromptControlTarget.LAUNCH -> listOf(
                PromptControlOption(
                    level = PROMPT_CONTROL_MINIMAL,
                    labelRes = R.string.permission_prompt_level_minimal,
                    summaryRes = R.string.launch_prompt_level_minimal_summary,
                ),
                PromptControlOption(
                    level = PROMPT_CONTROL_STANDARD,
                    labelRes = R.string.permission_prompt_level_standard,
                    summaryRes = R.string.launch_prompt_level_standard_summary,
                ),
                PromptControlOption(
                    level = PROMPT_CONTROL_FULL,
                    labelRes = R.string.permission_prompt_level_full,
                    summaryRes = R.string.launch_prompt_level_full_summary,
                ),
            )
            PromptControlTarget.CLIPBOARD -> listOf(
                PromptControlOption(
                    level = PROMPT_CONTROL_MINIMAL,
                    labelRes = R.string.permission_prompt_level_minimal,
                    summaryRes = R.string.clipboard_prompt_level_minimal_summary,
                ),
                PromptControlOption(
                    level = PROMPT_CONTROL_STANDARD,
                    labelRes = R.string.permission_prompt_level_standard,
                    summaryRes = R.string.clipboard_prompt_level_standard_summary,
                ),
                PromptControlOption(
                    level = PROMPT_CONTROL_FULL,
                    labelRes = R.string.permission_prompt_level_full,
                    summaryRes = R.string.clipboard_prompt_level_full_summary,
                ),
            )
        }

    @Composable
    private fun promptControlItemSummary(target: PromptControlTarget, level: Int): String {
        val option = promptControlOptions(target).firstOrNull { it.level == level }
            ?: promptControlOptions(target).first { it.level == PROMPT_CONTROL_DEFAULT }
        return stringResource(
            R.string.permission_prompt_level_summary_format,
            stringResource(option.labelRes),
            stringResource(option.summaryRes),
        )
    }

    private fun loadProfileImeState() {
        val users = getSystemService(UserManager::class.java) ?: return
        profileImeItems = users.getProfiles(UserHandle.myUserId())
            .filter { it.isCloneProfile || it.isPrivateProfile }
            .map { profile ->
                ProfileImeState(
                    userId = profile.id,
                    titleRes = if (profile.isCloneProfile) {
                        R.string.profile_ime_clone
                    } else {
                        R.string.profile_ime_private
                    },
                    enabled = Settings.Secure.getIntForUser(
                        contentResolver,
                        AVIUM_USE_PARENT_IME_KEY,
                        0,
                        profile.id,
                    ) == 1,
                )
            }
    }

    private fun toggleProfileIme(userId: Int, enabled: Boolean) {
        val saved = Settings.Secure.putIntForUser(
            contentResolver,
            AVIUM_USE_PARENT_IME_KEY,
            if (enabled) 1 else 0,
            userId,
        )
        if (saved) {
            profileImeItems = profileImeItems.map { item ->
                if (item.userId == userId) item.copy(enabled = enabled) else item
            }
        }
    }

    private fun getLyricEnabled(): Boolean {
        val currentValue = SystemPropertiesHelper.getSecureString(
            contentResolver,
            STATUS_BAR_LYRIC_KEY,
            LYRIC_DISABLED_VALUE,
        )
        return currentValue == LYRIC_ENABLED_VALUE
    }

    private fun setLyricEnabled(enabled: Boolean) {
        val targetValue = if (enabled) LYRIC_ENABLED_VALUE else LYRIC_DISABLED_VALUE
        SystemPropertiesHelper.setSecureString(
            contentResolver,
            STATUS_BAR_LYRIC_KEY,
            targetValue,
        )
        statusBarLyric = enabled
    }

    private fun desktopMoreSettingsIntent(): Intent =
        Intent().setClassName(LAUNCHER_PACKAGE, LAUNCHER_SETTINGS_ACTIVITY)

    private fun customLockscreenConfig(): JSONObject {
        val raw = Settings.Secure.getString(contentResolver, CUSTOM_LOCKSCREEN_KEY)
        return try {
            if (raw.isNullOrEmpty()) JSONObject() else JSONObject(raw)
        } catch (e: JSONException) {
            Log.w(TAG, "Invalid custom lockscreen configuration", e)
            JSONObject()
        }
    }

    private fun isCustomLockscreenEnabled(): Boolean =
        customLockscreenConfig().optBoolean("enabled", false)

    private fun syncDepthWallpaperDependency() {
        val customEnabled = isCustomLockscreenEnabled()
        if (!customEnabled && SystemPropertiesHelper.getBoolean(DEPTH_WALLPAPER_KEY, false)) {
            SystemPropertiesHelper.set(DEPTH_WALLPAPER_KEY, DISABLED_VALUE)
            sendCustomLockscreenBroadcast()
        }
        customLockscreen = customEnabled
        depthWallpaper = customEnabled && SystemPropertiesHelper.getBoolean(DEPTH_WALLPAPER_KEY, false)
    }

    private fun toggleCustomLockscreen(enabled: Boolean) {
        val config = customLockscreenConfig().put("enabled", enabled)
        Settings.Secure.putString(contentResolver, CUSTOM_LOCKSCREEN_KEY, config.toString())
        syncDepthWallpaperDependency()
    }

    private fun toggleDepthWallpaper(enabled: Boolean) {
        if (enabled && !isCustomLockscreenEnabled()) {
            syncDepthWallpaperDependency()
            return
        }
        SystemPropertiesHelper.set(
            DEPTH_WALLPAPER_KEY,
            if (enabled) ENABLED_VALUE else DISABLED_VALUE,
        )
        sendCustomLockscreenBroadcast()
        depthWallpaper = isCustomLockscreenEnabled() &&
            SystemPropertiesHelper.getBoolean(DEPTH_WALLPAPER_KEY, false)
    }

    private fun sendCustomLockscreenBroadcast() {
        try {
            val intent = Intent("org.avium.systemui.lockscreen.SETTINGS_CHANGED").apply {
                // Explicit delivery is required on recent Android releases; the settings update
                // must reach SystemUI even when the receiver is registered dynamically.
                setPackage("com.android.systemui")
                flags = Intent.FLAG_RECEIVER_INCLUDE_BACKGROUND
            }
            sendBroadcast(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun launchCustomLockscreenApp() {
        try {
            val intent = Intent().apply {
                // Keep the editor on this task so applying/closing returns to settings.
                setClassName("org.avium.lockscreenedit", "org.avium.lockscreenedit.MainActivity")
            }
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun launchDepthWallpaperApp() {
        if (!isCustomLockscreenEnabled()) {
            syncDepthWallpaperDependency()
            return
        }
        try {
            val intent = Intent().apply {
                setClassName(
                    "org.avium.aviumdepthwallpaper",
                    "org.avium.aviumdepthwallpaper.MainActivity",
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun toggleFakeBlUnlock(enabled: Boolean) {
        if (fakeBlUnlockForcedOn && !enabled) {
            showFakeBlLockedDialog = true
            return
        }
        if (enabled != fakeBlUnlock) {
            showRebootDialog = true
        }
        val targetValue = if (enabled) "true" else "false"
        writeFakeBlUnlockToConfig(targetValue)
        fakeBlUnlock = enabled
    }

    private fun writeFakeBlUnlockToConfig(value: String) {
        ioWorker.execute {
            try {
                val file = File(AVIUM_INIT_CFG)
                val newLine = "set_fake_prop=$value"

                if (!file.exists()) {
                    file.parentFile?.mkdirs()
                    file.writeText(newLine)
                    return@execute
                }

                val content = file.readLines().toMutableList()
                if (content.isEmpty()) {
                    file.writeText(newLine)
                    return@execute
                }

                var replaced = false
                for (i in content.indices) {
                    if (content[i].startsWith("set_fake_prop=")) {
                        content[i] = newLine
                        replaced = true
                        break
                    }
                }
                if (!replaced) {
                    content.add(newLine)
                }
                file.writeText(content.joinToString("\n"))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun readFakeBlUnlockFromConfig(): Boolean {
        return try {
            val file = File(AVIUM_INIT_CFG)
            if (!file.exists()) {
                return false
            }
            val line = file.readLines().firstOrNull { it.startsWith("set_fake_prop=") } ?: return false
            val rawValue = line.substringAfter("set_fake_prop=").trim()
            rawValue.equals("true", true) || rawValue == "1"
        } catch (e: Exception) {
            false
        }
    }

    private fun isFakeBlUnlockForcedOn(): Boolean {
        val statusEnabled = SystemPropertiesHelper.getBoolean(FAKE_BL_UNLOCK_STATUS_KEY, false)
        if (!statusEnabled) {
            return false
        }
        return isFakeBlUnlockConfigEmpty()
    }

    private fun isFakeBlUnlockConfigEmpty(): Boolean {
        return try {
            val file = File(AVIUM_INIT_CFG)
            if (!file.exists()) {
                return true
            }
            file.readLines().all { it.isBlank() }
        } catch (e: Exception) {
            true
        }
    }

    private fun toggleForce6GhzHotspot(enabled: Boolean) {
        SystemPropertiesHelper.set(FORCE_6GHZ_HOTSPOT_PROPERTY, enabled.toString())
        val wifiManager = getSystemService(WifiManager::class.java)
        if (enabled) {
            wifiManager?.setOverrideCountryCode(FORCED_WIFI_COUNTRY_CODE)
        } else {
            wifiManager?.clearOverrideCountryCode()
        }
        force6GhzHotspot = enabled
    }

    @Composable
    private fun CategoryScreen(
        category: SettingsCategory,
        onBack: () -> Unit,
    ) {
        FeatureSettingsScaffold(
            title = stringResource(category.titleRes),
            showBackButton = true,
            onBack = onBack,
        ) { padding ->
            when (category) {
                SettingsCategory.STATUS_BAR -> StatusBarContent(padding)
                SettingsCategory.DESKTOP -> DesktopContent(padding)
                SettingsCategory.LOCKSCREEN -> LockscreenContent(padding)
                SettingsCategory.SYSTEM -> SystemContent(padding)
                SettingsCategory.PRIVACY_SECURITY -> Unit
            }
        }

        if (showFakeBlLockedDialog) {
            AlertDialog(
                onDismissRequest = { showFakeBlLockedDialog = false },
                title = { Text(stringResource(R.string.fake_bl_unlock_locked_title)) },
                text = { Text(stringResource(R.string.fake_bl_unlock_locked_message)) },
                confirmButton = {
                    TextButton(onClick = { showFakeBlLockedDialog = false }) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
            )
        }

        if (showRebootDialog) {
            AlertDialog(
                onDismissRequest = { showRebootDialog = false },
                text = { Text(stringResource(R.string.fake_bl_unlock_reboot_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRebootDialog = false
                            runCatching { startActivity(Intent(Intent.ACTION_REBOOT)) }
                        },
                    ) {
                        Text(stringResource(R.string.reboot_dialog_reboot_now))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRebootDialog = false }) {
                        Text(stringResource(R.string.reboot_dialog_reboot_later))
                    }
                },
            )
        }

        activePromptControlDialog?.let { target ->
            val currentLevel = when (target) {
                PromptControlTarget.LAUNCH -> launchPromptControlLevel
                PromptControlTarget.CLIPBOARD -> clipboardPromptControlLevel
            }
            val titleRes = when (target) {
                PromptControlTarget.LAUNCH -> R.string.launch_prompt_control_title
                PromptControlTarget.CLIPBOARD -> R.string.clipboard_prompt_control_title
            }
            val options = promptControlOptions(target)
            AlertDialog(
                onDismissRequest = { activePromptControlDialog = null },
                title = { Text(stringResource(titleRes)) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        options.forEach { option ->
                            val selected = currentLevel == option.level
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = selected,
                                        role = Role.RadioButton,
                                        onClick = {
                                            updatePromptControlLevel(target, option.level)
                                            activePromptControlDialog = null
                                        },
                                    )
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = null,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = stringResource(option.labelRes),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(option.summaryRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activePromptControlDialog = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }
    }

    @Composable
    private fun StatusBarContent(padding: PaddingValues) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        ) {
            item(key = "header_statusbar") {
                SettingsSectionHeader(
                    title = stringResource(R.string.statusbar_settings_title),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_statusbar") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.statusbar_colored_icons_title),
                        summary = stringResource(R.string.statusbar_colored_icons_summary),
                        checked = statusbarColoredIcons,
                        position = SettingsCardPosition.First,
                        onCheckedChange = { enabled ->
                            Settings.System.putInt(
                                contentResolver,
                                STATUSBAR_COLORED_ICONS_KEY,
                                if (enabled) 1 else 0,
                            )
                            statusbarColoredIcons = enabled
                        },
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.status_bar_notif_count_title),
                        summary = stringResource(R.string.status_bar_notif_count_summary),
                        checked = statusbarNotifCount,
                        position = SettingsCardPosition.Middle,
                        onCheckedChange = { enabled ->
                            Settings.System.putInt(
                                contentResolver,
                                STATUSBAR_NOTIF_COUNT_KEY,
                                if (enabled) 1 else 0,
                            )
                            statusbarNotifCount = enabled
                        },
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.privacy_indicator_show_system_apps_title),
                        summary = stringResource(R.string.privacy_indicator_show_system_apps_summary),
                        checked = privacyIndicatorShowSystemApps,
                        position = SettingsCardPosition.Middle,
                        onCheckedChange = { enabled ->
                            Settings.System.putInt(
                                contentResolver,
                                PRIVACY_INDICATOR_SHOW_SYSTEM_APPS_KEY,
                                if (enabled) 1 else 0,
                            )
                            privacyIndicatorShowSystemApps = enabled
                        },
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.status_bar_lyric_title),
                        summary = stringResource(R.string.status_bar_lyric_summary),
                        checked = statusBarLyric,
                        position = SettingsCardPosition.Middle,
                        onCheckedChange = { enabled -> setLyricEnabled(enabled) },
                    )
                    SettingsPreferenceItem(
                        title = stringResource(R.string.status_bar_icons_title),
                        summary = stringResource(R.string.status_bar_icons_summary),
                        position = SettingsCardPosition.Last,
                        showChevron = true,
                        onClick = {
                            startActivity(
                                Intent(this@CategoryActivity, StatusBarIconsActivity::class.java),
                            )
                        },
                    )
                }
            }

            item(key = "header_qs") {
                SettingsSectionHeader(
                    title = stringResource(R.string.quick_settings_title),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_qs") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.show_squiggle_animation_title),
                        summary = stringResource(R.string.show_squiggle_animation_summary),
                        checked = showMediaSquiggleAnimation,
                        position = SettingsCardPosition.Single,
                        onCheckedChange = { enabled ->
                            Settings.Secure.putInt(
                                contentResolver,
                                SHOW_MEDIA_SQUIGGLE_ANIMATION_KEY,
                                if (enabled) 1 else 0,
                            )
                            showMediaSquiggleAnimation = enabled
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun DesktopContent(padding: PaddingValues) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        ) {
            item(key = "group_desktop") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.launcher_blur_title),
                        summary = stringResource(R.string.launcher_blur_summary),
                        checked = launcherBlur,
                        position = SettingsCardPosition.First,
                        onCheckedChange = { enabled ->
                            SystemPropertiesHelper.set(LAUNCHER_BLUR_KEY, enabled.toString())
                            launcherBlur = enabled
                        },
                    )
                    SettingsPreferenceItem(
                        title = stringResource(R.string.desktop_more_settings),
                        enabled = canOpenDesktopMoreSettings,
                        showChevron = true,
                        position = SettingsCardPosition.Last,
                        onClick = {
                            runCatching { startActivity(desktopMoreSettingsIntent()) }
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun LockscreenContent(padding: PaddingValues) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "group_music_lockscreen") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.music_lockscreen_title),
                        summary = stringResource(R.string.music_lockscreen_summary),
                        checked = musicLockscreen,
                        position = SettingsCardPosition.First,
                        onCheckedChange = { enabled ->
                            val targetValue = if (enabled) ENABLED_VALUE else DISABLED_VALUE
                            SystemPropertiesHelper.set(MUSIC_LOCKSCREEN_KEY, targetValue)
                            musicLockscreen = enabled
                        },
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.music_lockscreen_unlock_title),
                        summary = stringResource(R.string.music_lockscreen_unlock_summary),
                        checked = musicLockscreenUnlock,
                        enabled = musicLockscreen,
                        position = SettingsCardPosition.Last,
                        onCheckedChange = { enabled ->
                            val targetValue = if (enabled) "true" else "false"
                            SystemPropertiesHelper.set(MUSIC_LOCKSCREEN_UNLOCK_KEY, targetValue)
                            musicLockscreenUnlock = enabled
                        },
                    )
                }
            }

            item(key = "group_custom_lockscreen") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.custom_lockscreen_title),
                        summary = stringResource(R.string.custom_lockscreen_switch_summary),
                        checked = customLockscreen,
                        position = SettingsCardPosition.First,
                        onCheckedChange = { enabled -> toggleCustomLockscreen(enabled) },
                    )
                    SettingsPreferenceItem(
                        title = stringResource(R.string.custom_lockscreen_settings_title),
                        summary = stringResource(R.string.custom_lockscreen_summary),
                        showChevron = true,
                        position = SettingsCardPosition.Middle,
                        onClick = { launchCustomLockscreenApp() },
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.depth_wallpaper_title),
                        summary = stringResource(R.string.depth_wallpaper_switch_summary),
                        checked = depthWallpaper,
                        enabled = customLockscreen,
                        position = SettingsCardPosition.Middle,
                        onCheckedChange = { enabled -> toggleDepthWallpaper(enabled) },
                    )
                    SettingsPreferenceItem(
                        title = stringResource(R.string.depth_wallpaper_settings_title),
                        summary = stringResource(R.string.depth_wallpaper_summary),
                        enabled = customLockscreen,
                        showChevron = true,
                        position = SettingsCardPosition.Last,
                        onClick = { launchDepthWallpaperApp() },
                    )
                }
            }

            item(key = "group_lockscreen_dim") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.lockscreen_dim_title),
                        summary = stringResource(R.string.lockscreen_dim_summary),
                        checked = lockscreenDim,
                        position = SettingsCardPosition.Single,
                        onCheckedChange = { enabled ->
                            SystemPropertiesHelper.set(LOCKSCREEN_DIM_KEY, enabled.toString())
                            lockscreenDim = enabled
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun SystemContent(padding: PaddingValues) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        ) {
            item(key = "header_spoof") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_spoof),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_spoof") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.fake_bl_unlock_title),
                        summary = stringResource(R.string.fake_bl_unlock_summary),
                        checked = fakeBlUnlock,
                        position = SettingsCardPosition.First,
                        onCheckedChange = { enabled -> toggleFakeBlUnlock(enabled) },
                    )
                    SettingsSwitchItem(
                        title = stringResource(R.string.vbmeta_update_title),
                        summary = stringResource(R.string.vbmeta_update_summary),
                        checked = vbmetaUpdate,
                        position = SettingsCardPosition.Last,
                        onCheckedChange = { enabled ->
                            SystemPropertiesHelper.set(VBMETA_UPDATE_PROP_KEY, enabled.toString())
                            vbmetaUpdate = enabled
                        },
                    )
                }
            }

            item(key = "header_network") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_network),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_network") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.force_6ghz_hotspot_title),
                        summary = stringResource(R.string.force_6ghz_hotspot_summary),
                        checked = force6GhzHotspot,
                        position = SettingsCardPosition.Single,
                        onCheckedChange = { enabled -> toggleForce6GhzHotspot(enabled) },
                    )
                }
            }

            item(key = "header_misc") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_misc),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_misc") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.force_screenshot_title),
                        summary = stringResource(R.string.force_screenshot_summary),
                        checked = forceScreenshot,
                        position = SettingsCardPosition.Single,
                        onCheckedChange = { enabled ->
                            val targetValue = if (enabled) ENABLED_VALUE else DISABLED_VALUE
                            SystemPropertiesHelper.set(FORCE_SCREENSHOT_KEY, targetValue)
                            forceScreenshot = enabled
                        },
                    )
                }
            }

            item(key = "header_mistouch") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_mistouch),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_mistouch") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.mistouch_prevention_title),
                        summary = stringResource(R.string.mistouch_prevention_summary),
                        checked = mistouchPrevention,
                        position = SettingsCardPosition.First,
                        onCheckedChange = { enabled ->
                            Settings.Secure.putInt(
                                contentResolver,
                                MISTOUCH_PREVENTION_KEY,
                                if (enabled) 1 else 0,
                            )
                            mistouchPrevention = enabled
                        },
                    )
                    if (mistouchPrevention) {
                        SettingsSwitchItem(
                            title = stringResource(R.string.mistouch_auto_sleep_title),
                            summary = stringResource(R.string.mistouch_auto_sleep_summary),
                            checked = mistouchAutoSleep,
                            position = SettingsCardPosition.Middle,
                            onCheckedChange = { enabled ->
                                Settings.Secure.putInt(
                                    contentResolver,
                                    MISTOUCH_AUTO_SLEEP_KEY,
                                    if (enabled) 1 else 0,
                                )
                                mistouchAutoSleep = enabled
                            },
                        )
                    }
                    SettingsSwitchItem(
                        title = stringResource(R.string.unlocked_smart_mistouch_title),
                        summary = stringResource(R.string.unlocked_smart_mistouch_summary),
                        checked = unlockedSmartMistouch,
                        position = SettingsCardPosition.Last,
                        onCheckedChange = { enabled ->
                            Settings.Secure.putInt(
                                contentResolver,
                                UNLOCKED_SMART_MISTOUCH_KEY,
                                if (enabled) 1 else 0,
                            )
                            unlockedSmartMistouch = enabled
                        },
                    )
                }
            }

            item(key = "header_gms") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_gms),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_gms") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsSwitchItem(
                        title = stringResource(R.string.gms_enabled_title),
                        summary = stringResource(R.string.gms_enabled_summary),
                        checked = gmsEnabled,
                        position = SettingsCardPosition.Single,
                        onCheckedChange = { enabled ->
                            Settings.Secure.putInt(
                                contentResolver,
                                GMS_ENABLED_KEY,
                                if (enabled) 1 else 0,
                            )
                            gmsEnabled = enabled
                        },
                    )
                }
            }

            item(key = "header_tee_soft_debug") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_tee_soft_debug),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_tee_soft_debug") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsPreferenceItem(
                        title = stringResource(R.string.tee_soft_debug_title),
                        summary = stringResource(R.string.tee_soft_debug_summary),
                        showChevron = true,
                        position = SettingsCardPosition.Single,
                        onClick = {
                            startActivity(TeeSoftDebugActivity.newIntent(this@CategoryActivity))
                        },
                    )
                }
            }

            item(key = "header_permission_prompt") {
                SettingsSectionHeader(
                    title = stringResource(R.string.system_group_permission_prompt),
                    modifier = animateSettingsItem(),
                )
            }
            item(key = "group_permission_prompt") {
                SettingsCardGroup(modifier = animateSettingsItem()) {
                    SettingsPreferenceItem(
                        title = stringResource(R.string.launch_prompt_control_title),
                        summary = promptControlItemSummary(
                            PromptControlTarget.LAUNCH,
                            launchPromptControlLevel,
                        ),
                        showChevron = true,
                        position = SettingsCardPosition.First,
                        onClick = { activePromptControlDialog = PromptControlTarget.LAUNCH },
                    )
                    SettingsPreferenceItem(
                        title = stringResource(R.string.clipboard_prompt_control_title),
                        summary = promptControlItemSummary(
                            PromptControlTarget.CLIPBOARD,
                            clipboardPromptControlLevel,
                        ),
                        showChevron = true,
                        position = SettingsCardPosition.Last,
                        onClick = { activePromptControlDialog = PromptControlTarget.CLIPBOARD },
                    )
                }
            }

            if (profileImeItems.isNotEmpty()) {
                item(key = "header_profile_ime") {
                    SettingsSectionHeader(
                        title = stringResource(R.string.profile_ime_category),
                        modifier = animateSettingsItem(),
                    )
                }
                item(key = "group_profile_ime") {
                    SettingsCardGroup(modifier = animateSettingsItem()) {
                        profileImeItems.forEachIndexed { index, profile ->
                            SettingsSwitchItem(
                                title = stringResource(profile.titleRes),
                                summary = stringResource(R.string.profile_ime_summary),
                                checked = profile.enabled,
                                position = cardPositionFor(index, profileImeItems.size),
                                onCheckedChange = { enabled ->
                                    toggleProfileIme(profile.userId, enabled)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "CategoryActivity"
        const val EXTRA_CATEGORY = "extra_category"

        private const val ENABLED_VALUE = "1"
        private const val DISABLED_VALUE = "0"

        // Status Bar
        private const val STATUS_BAR_LYRIC_KEY = "status_bar_show_lyric"
        private const val STATUSBAR_COLORED_ICONS_KEY = "statusbar_colored_icons"
        private const val SHOW_MEDIA_SQUIGGLE_ANIMATION_KEY = "show_media_squiggle_animation"
        private const val STATUSBAR_NOTIF_COUNT_KEY = "statusbar_notif_count"
        private const val PRIVACY_INDICATOR_SHOW_SYSTEM_APPS_KEY =
            "privacy_indicator_show_system_apps"
        private const val LYRIC_ENABLED_VALUE = "1"
        private const val LYRIC_DISABLED_VALUE = "0"

        // Desktop
        private const val LAUNCHER_BLUR_KEY = "persist.avium.launcherblur"
        private const val LAUNCHER_PACKAGE = "com.android.launcher3"
        private const val LAUNCHER_SETTINGS_ACTIVITY = "com.android.launcher3.settings.SettingsActivity"

        // Lockscreen
        private const val MUSIC_LOCKSCREEN_KEY = "persist.avium.lockscreen.music"
        private const val MUSIC_LOCKSCREEN_UNLOCK_KEY = "persist.avium.lockscreen.music.unlock"
        private const val CUSTOM_LOCKSCREEN_KEY = "avium_custom_lockscreen_config"
        private const val DEPTH_WALLPAPER_KEY = "persist.avium.depthwallpaper"
        private const val LOCKSCREEN_DIM_KEY = "persist.avium.lockscreendim"

        // System -> Spoofing
        private const val FAKE_BL_UNLOCK_STATUS_KEY = "ro.avium.status_fake_prop"
        private const val VBMETA_UPDATE_PROP_KEY = "persist.sys.vbmeta.update"
        private const val AVIUM_INIT_CFG = "/metadata/avium/avium_init.cfg"

        // System -> Network
        private const val FORCE_6GHZ_HOTSPOT_PROPERTY = "persist.avium.wifi.force_6ghz_hotspot"
        private const val FORCED_WIFI_COUNTRY_CODE = "US"

        // System -> Misc
        private const val FORCE_SCREENSHOT_KEY = "persist.avium.forcescreenshot"

        // System -> Mistouch Prevention
        private const val MISTOUCH_PREVENTION_KEY = "nt_mistouch_prevention_enable"
        private const val MISTOUCH_AUTO_SLEEP_KEY = "nt_mistouch_auto_sleep_enable"
        private const val UNLOCKED_SMART_MISTOUCH_KEY = "avium_unlocked_smart_mistouch"

        // System -> GMS
        private const val GMS_ENABLED_KEY = "gms_enabled"

        // System -> Permission Prompts
        private const val AVIUM_LAUNCH_PROMPT_LEVEL_KEY = "avium_permission_launch_prompt_level"
        private const val AVIUM_CLIPBOARD_PROMPT_LEVEL_KEY = "avium_permission_clipboard_prompt_level"
        private const val PROMPT_CONTROL_MINIMAL = 0
        private const val PROMPT_CONTROL_STANDARD = 1
        private const val PROMPT_CONTROL_FULL = 2
        private const val PROMPT_CONTROL_DEFAULT = PROMPT_CONTROL_STANDARD

        // System -> Profile IME
        private const val AVIUM_USE_PARENT_IME_KEY = "avium_use_parent_ime"

        fun newIntent(context: Context, category: SettingsCategory): Intent {
            return Intent(context, CategoryActivity::class.java)
                .putExtra(EXTRA_CATEGORY, category.name)
        }
    }
}
