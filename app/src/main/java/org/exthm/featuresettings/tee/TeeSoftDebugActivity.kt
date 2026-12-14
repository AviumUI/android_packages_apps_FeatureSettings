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

package org.exthm.featuresettings.tee

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.exthm.featuresettings.R
import org.exthm.featuresettings.ui.compose.DrawableImage
import org.exthm.featuresettings.ui.compose.FeatureSettingsScaffold
import org.exthm.featuresettings.ui.compose.FeatureSettingsTheme
import org.exthm.featuresettings.ui.compose.SettingsCardGroup
import org.exthm.featuresettings.ui.compose.SettingsCardPosition
import org.exthm.featuresettings.ui.compose.SettingsCheckboxItem
import org.exthm.featuresettings.ui.compose.SettingsLoadingIndicator
import org.exthm.featuresettings.ui.compose.SettingsMainSwitchCard
import org.exthm.featuresettings.ui.compose.SettingsPreferenceItem
import org.exthm.featuresettings.ui.compose.SettingsSearchBar
import org.exthm.featuresettings.ui.compose.SettingsSectionHeader
import org.exthm.featuresettings.ui.compose.SettingsSegmentOption
import org.exthm.featuresettings.ui.compose.SettingsSegmentedItem
import org.exthm.featuresettings.ui.compose.SettingsSwitchItem
import org.exthm.featuresettings.ui.compose.animateSettingsItem
import org.exthm.featuresettings.ui.compose.cardPositionFor
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class TeeSoftDebugActivity : ComponentActivity() {

    private data class ConfigSnapshot(
        val enabled: Boolean,
        val mode: String,
        val keyboxPath: String,
        val showSystemApps: Boolean,
        val targetPackages: Set<String>,
    )

    private data class AppEntry(
        val packageName: String,
        val appName: String,
        val icon: Drawable?,
    )

    private val ioWorker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var appPickerGeneration = 0
    private var targetAppsGeneration = 0
    private var destroyed = false

    private var teeEnabled by mutableStateOf(false)
    private var teeMode by mutableStateOf(MODE_PATCH)
    private var teeKeyboxPath by mutableStateOf("")
    private var teeShowSystemApps by mutableStateOf(false)
    private var teeTargetPackages by mutableStateOf<Set<String>>(emptySet())
    private var targetAppEntries by mutableStateOf<List<AppEntry>>(emptyList())

    private var pendingRemovePackage by mutableStateOf<String?>(null)
    private var showAppSelection by mutableStateOf(false)
    private var appSearchQuery by mutableStateOf("")
    private var loadingSelectableApps by mutableStateOf(false)
    private var selectableApps by mutableStateOf<List<AppEntry>>(emptyList())

    private val documentPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK || result.data == null) {
                return@registerForActivityResult
            }
            val uri = result.data?.data ?: return@registerForActivityResult
            onKeyboxSelected(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        title = getString(R.string.tee_soft_debug_title)

        loadConfigFromStore()
        refreshTargetAppEntries()
        appSearchQuery = savedInstanceState?.getString(STATE_APP_SEARCH_QUERY).orEmpty()
        if (savedInstanceState?.getBoolean(STATE_SHOW_APP_SELECTION, false) == true) {
            openAppSelection(resetSearch = false)
        }

        setContent {
            FeatureSettingsTheme {
                TeeSoftDebugRoot()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_SHOW_APP_SELECTION, showAppSelection)
        outState.putString(STATE_APP_SEARCH_QUERY, appSearchQuery)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (!showAppSelection) {
            ioWorker.execute {
                val snapshot = readConfigSnapshot()
                val entries = resolveTargetAppEntries(snapshot.targetPackages)
                mainHandler.post {
                    if (destroyed || showAppSelection) return@post
                    teeEnabled = snapshot.enabled
                    teeMode = snapshot.mode
                    teeKeyboxPath = snapshot.keyboxPath
                    teeShowSystemApps = snapshot.showSystemApps
                    teeTargetPackages = snapshot.targetPackages
                    targetAppEntries = entries
                }
            }
        }
    }

    override fun onDestroy() {
        destroyed = true
        ioWorker.shutdown()
        super.onDestroy()
    }

    private fun currentSnapshot(): ConfigSnapshot = ConfigSnapshot(
        enabled = teeEnabled,
        mode = teeMode,
        keyboxPath = teeKeyboxPath,
        showSystemApps = teeShowSystemApps,
        targetPackages = teeTargetPackages,
    )

    private fun readConfigSnapshot(): ConfigSnapshot {
        var enabled = false
        var mode = MODE_PATCH
        var keyboxPath = ""
        var showSystemApps = false
        val targetPackages = linkedSetOf<String>()

        val configFile = File(STORE_DIR, CONFIG_FILE)
        if (configFile.exists()) {
            try {
                for (line in configFile.readText().lines()) {
                    val sep = line.indexOf('=')
                    if (sep <= 0) continue
                    val key = line.substring(0, sep).trim()
                    val value = line.substring(sep + 1).trim()
                    when (key) {
                        "enabled" -> enabled = value == "1" || value.equals("true", ignoreCase = true)
                        "mode" -> mode = normalizeMode(value)
                        "keybox_path" -> keyboxPath = value
                        "show_system_apps" -> {
                            showSystemApps = value == "1" || value.equals("true", ignoreCase = true)
                        }
                        "target_packages" -> {
                            if (value.isNotEmpty()) {
                                targetPackages.addAll(
                                    value.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        return ConfigSnapshot(
            enabled = enabled,
            mode = mode,
            keyboxPath = keyboxPath,
            showSystemApps = showSystemApps,
            targetPackages = targetPackages,
        )
    }

    private fun loadConfigFromStore() {
        val snapshot = readConfigSnapshot()
        teeEnabled = snapshot.enabled
        teeMode = snapshot.mode
        teeKeyboxPath = snapshot.keyboxPath
        teeShowSystemApps = snapshot.showSystemApps
        teeTargetPackages = snapshot.targetPackages
    }

    private fun persistConfigToStore(snapshot: ConfigSnapshot = currentSnapshot()) {
        ioWorker.execute {
            try {
                val dir = File(STORE_DIR)
                if (!dir.exists()) {
                    dir.mkdirs()
                    dir.setReadable(true, false)
                    dir.setWritable(true, true)
                    dir.setExecutable(true, false)
                }
                val lines = listOf(
                    "enabled=${if (snapshot.enabled) "true" else "false"}",
                    "mode=${snapshot.mode}",
                    "keybox_path=${snapshot.keyboxPath}",
                    "show_system_apps=${if (snapshot.showSystemApps) "true" else "false"}",
                    "target_packages=${snapshot.targetPackages.joinToString(",")}",
                )
                val configFile = File(STORE_DIR, CONFIG_FILE)
                configFile.writeText(lines.joinToString("\n"))
                configFile.setReadable(true, false)
                configFile.setWritable(true, true)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun normalizeMode(mode: String): String {
        return when (mode) {
            MODE_PATCH, MODE_AUTO, MODE_GENERATE -> mode
            else -> MODE_PATCH
        }
    }

    private fun launchDocumentPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/xml"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/xml", "application/xml"))
        }
        documentPickerLauncher.launch(intent)
    }

    private fun onKeyboxSelected(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        try {
            val content = contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: ""

            if (content.isEmpty()) {
                Toast.makeText(
                    this,
                    R.string.tee_soft_debug_keybox_pick_failed,
                    Toast.LENGTH_LONG,
                ).show()
                return
            }

            val targetDir = File(STORE_DIR)
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                Toast.makeText(
                    this,
                    R.string.tee_soft_debug_keybox_pick_failed,
                    Toast.LENGTH_LONG,
                ).show()
                return
            }
            targetDir.setReadable(true, false)
            targetDir.setWritable(true, true)
            targetDir.setExecutable(true, false)

            val target = File(targetDir, KEYBOX_FILE)
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
            target.setReadable(true, false)
            target.setWritable(true, true)

            teeKeyboxPath = target.absolutePath
            persistConfigToStore()
            Toast.makeText(
                this,
                getString(R.string.tee_soft_debug_keybox_pick_success, teeKeyboxPath),
                Toast.LENGTH_LONG,
            ).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(
                this,
                R.string.tee_soft_debug_keybox_pick_failed,
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun resolveTargetAppEntries(packages: Set<String>): List<AppEntry> {
        val pm = packageManager
        return packages.sortedBy { it.lowercase() }.map { pkg ->
            try {
                val info = pm.getApplicationInfo(pkg, 0)
                AppEntry(
                    packageName = pkg,
                    appName = info.loadLabel(pm).toString(),
                    icon = info.loadIcon(pm),
                )
            } catch (_: Exception) {
                AppEntry(
                    packageName = pkg,
                    appName = pkg,
                    icon = null,
                )
            }
        }
    }

    private fun refreshTargetAppEntries() {
        val packages = teeTargetPackages
        val generation = ++targetAppsGeneration
        ioWorker.execute {
            val entries = resolveTargetAppEntries(packages)
            mainHandler.post {
                if (!destroyed && targetAppsGeneration == generation) {
                    targetAppEntries = entries
                }
            }
        }
    }

    private fun openAppSelection(resetSearch: Boolean = true) {
        if (resetSearch) {
            appSearchQuery = ""
        }
        showAppSelection = true
        loadSelectableApps()
    }

    private fun closeAppSelection() {
        showAppSelection = false
        appSearchQuery = ""
        refreshTargetAppEntries()
    }

    private fun loadSelectableApps() {
        val includeSystem = teeShowSystemApps
        val generation = ++appPickerGeneration
        loadingSelectableApps = true
        val pm = packageManager

        ioWorker.execute {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val apps = pm.queryIntentActivities(mainIntent, 0)
                .mapNotNull { it.activityInfo?.applicationInfo }
                .distinctBy { it.packageName }
                .filter { app ->
                    if (includeSystem) true
                    else (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                }
                .map { app ->
                    AppEntry(
                        packageName = app.packageName,
                        appName = app.loadLabel(pm).toString(),
                        icon = app.loadIcon(pm),
                    )
                }
                .sortedBy { it.appName.lowercase() }

            mainHandler.post {
                if (!destroyed && appPickerGeneration == generation) {
                    selectableApps = apps
                    loadingSelectableApps = false
                }
            }
        }
    }

    private fun toggleTargetPackage(packageName: String, selected: Boolean) {
        val updated = if (selected) {
            teeTargetPackages + packageName
        } else {
            teeTargetPackages - packageName
        }
        if (updated == teeTargetPackages) return
        teeTargetPackages = updated
        persistConfigToStore()
    }

    private fun removeTargetPackage(packageName: String) {
        teeTargetPackages = teeTargetPackages - packageName
        persistConfigToStore()
        refreshTargetAppEntries()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun TeeSoftDebugRoot() {
        BackHandler(enabled = showAppSelection) {
            closeAppSelection()
        }

        val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = showAppSelection,
            transitionSpec = { fadeIn(fastEffects) togetherWith fadeOut(fastEffects) },
            label = "teeScreenTransition",
        ) { inAppPicker ->
            if (inAppPicker) {
                TeeAppSelectionScreen(onBack = { closeAppSelection() })
            } else {
                TeeMainSettingsScreen(onBack = { finish() })
            }
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun TeeMainSettingsScreen(onBack: () -> Unit) {
        val keyboxSummary = if (teeKeyboxPath.isEmpty()) {
            stringResource(R.string.tee_soft_debug_keybox_path_summary)
        } else {
            teeKeyboxPath
        }
        val mainSwitchSummary = if (teeEnabled && teeTargetPackages.isNotEmpty()) {
            pluralStringResource(
                R.plurals.tee_soft_debug_enabled_with_apps,
                teeTargetPackages.size,
                teeTargetPackages.size,
            )
        } else {
            stringResource(R.string.tee_soft_debug_summary)
        }
        val modeOptions = listOf(
            SettingsSegmentOption(
                value = MODE_PATCH,
                label = stringResource(R.string.tee_soft_debug_mode_patch),
            ),
            SettingsSegmentOption(
                value = MODE_AUTO,
                label = stringResource(R.string.tee_soft_debug_mode_auto),
            ),
            SettingsSegmentOption(
                value = MODE_GENERATE,
                label = stringResource(R.string.tee_soft_debug_mode_generate),
            ),
        )

        FeatureSettingsScaffold(
            title = stringResource(R.string.tee_soft_debug_title),
            showBackButton = true,
            onBack = onBack,
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            ) {
                item(key = "tee_master_switch") {
                    SettingsMainSwitchCard(
                        title = stringResource(R.string.tee_soft_debug_enable_title),
                        summary = mainSwitchSummary,
                        checked = teeEnabled,
                        onCheckedChange = { enabled ->
                            teeEnabled = enabled
                            persistConfigToStore()
                        },
                        modifier = animateSettingsItem(),
                    )
                }

                item(key = "tee_master_spacer") {
                    Spacer(modifier = Modifier.height(14.dp))
                }

                item(key = "tee_main_controls") {
                    SettingsCardGroup(modifier = animateSettingsItem()) {
                        SettingsSegmentedItem(
                            title = stringResource(R.string.tee_soft_debug_mode_title),
                            options = modeOptions,
                            selectedValue = teeMode,
                            enabled = teeEnabled,
                            position = SettingsCardPosition.First,
                            onSelect = { mode ->
                                teeMode = normalizeMode(mode)
                                persistConfigToStore()
                            },
                        )
                        SettingsPreferenceItem(
                            title = stringResource(R.string.tee_soft_debug_keybox_path_title),
                            summary = keyboxSummary,
                            enabled = teeEnabled,
                            showChevron = true,
                            position = SettingsCardPosition.Last,
                            onClick = { launchDocumentPicker() },
                        )
                    }
                }

                item(key = "tee_apps_header") {
                    SettingsSectionHeader(
                        title = stringResource(R.string.tee_soft_debug_applications_title),
                        modifier = animateSettingsItem(),
                    )
                }

                item(key = "tee_apps_controls") {
                    SettingsCardGroup(modifier = animateSettingsItem()) {
                        SettingsSwitchItem(
                            title = stringResource(R.string.tee_soft_debug_show_system_apps_title),
                            summary = stringResource(R.string.tee_soft_debug_show_system_apps_summary),
                            checked = teeShowSystemApps,
                            enabled = teeEnabled,
                            position = SettingsCardPosition.First,
                            onCheckedChange = { showSystem ->
                                teeShowSystemApps = showSystem
                                persistConfigToStore()
                            },
                        )
                        SettingsPreferenceItem(
                            title = stringResource(R.string.tee_soft_debug_add_app),
                            enabled = teeEnabled,
                            showChevron = true,
                            position = SettingsCardPosition.Last,
                            onClick = { openAppSelection() },
                        )
                    }
                }

                item(key = "tee_apps_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (targetAppEntries.isEmpty()) {
                    item(key = "tee_apps_empty") {
                        SettingsCardGroup(modifier = animateSettingsItem()) {
                            SettingsPreferenceItem(
                                title = stringResource(R.string.tee_soft_debug_applications_empty),
                                enabled = false,
                                position = SettingsCardPosition.Single,
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = targetAppEntries,
                        key = { _, app -> "target_app:${app.packageName}" },
                    ) { index, app ->
                        Box(
                            modifier = animateSettingsItem(
                                Modifier
                                    .padding(horizontal = 16.dp)
                                    .padding(bottom = if (index < targetAppEntries.lastIndex) 2.dp else 0.dp),
                            ),
                        ) {
                            SettingsPreferenceItem(
                                title = app.appName,
                                summary = app.packageName,
                                enabled = teeEnabled,
                                position = cardPositionFor(index, targetAppEntries.size),
                                icon = app.icon?.let { drawable ->
                                    {
                                        DrawableImage(
                                            drawable = drawable,
                                            contentDescription = app.appName,
                                            size = 36.dp,
                                        )
                                    }
                                },
                                trailing = {
                                    IconButton(
                                        onClick = { pendingRemovePackage = app.packageName },
                                        enabled = teeEnabled,
                                        colors = IconButtonDefaults.iconButtonColors(
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                                onClick = { pendingRemovePackage = app.packageName },
                            )
                        }
                    }
                }
            }
        }

        pendingRemovePackage?.let { pkg ->
            AlertDialog(
                onDismissRequest = { pendingRemovePackage = null },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                    )
                },
                text = {
                    Text(stringResource(R.string.tee_soft_debug_remove_app_message, pkg))
                },
                confirmButton = {
                    FilledTonalButton(
                        onClick = {
                            pendingRemovePackage = null
                            removeTargetPackage(pkg)
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRemovePackage = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }
    }

    @Composable
    private fun TeeAppSelectionScreen(onBack: () -> Unit) {
        val filteredApps = remember(selectableApps, appSearchQuery) {
            val trimmed = appSearchQuery.trim()
            if (trimmed.isEmpty()) {
                selectableApps
            } else {
                selectableApps.filter { app ->
                    app.appName.contains(trimmed, ignoreCase = true) ||
                        app.packageName.contains(trimmed, ignoreCase = true)
                }
            }
        }

        FeatureSettingsScaffold(
            title = stringResource(R.string.tee_soft_debug_choose_app),
            showBackButton = true,
            onBack = onBack,
            actions = {
                if (teeTargetPackages.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Text(
                            text = teeTargetPackages.size.toString(),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                SettingsSearchBar(
                    query = appSearchQuery,
                    onQueryChange = { appSearchQuery = it },
                    placeholder = stringResource(R.string.tee_soft_debug_search_apps_hint),
                    modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                )

                if (loadingSelectableApps) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        SettingsLoadingIndicator()
                    }
                } else if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 8.dp),
                    ) {
                        SettingsCardGroup {
                            SettingsPreferenceItem(
                                title = stringResource(R.string.tee_soft_debug_search_apps_empty),
                                enabled = false,
                                position = SettingsCardPosition.Single,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
                    ) {
                        itemsIndexed(
                            items = filteredApps,
                            key = { _, app -> "picker_app:${app.packageName}" },
                        ) { index, app ->
                            val checked = app.packageName in teeTargetPackages
                            Box(
                                modifier = animateSettingsItem(
                                    Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = if (index < filteredApps.lastIndex) 2.dp else 0.dp),
                                ),
                            ) {
                                SettingsCheckboxItem(
                                    title = app.appName,
                                    summary = app.packageName,
                                    checked = checked,
                                    position = cardPositionFor(index, filteredApps.size),
                                    icon = app.icon?.let { drawable ->
                                        {
                                            DrawableImage(
                                                drawable = drawable,
                                                contentDescription = app.appName,
                                                size = 36.dp,
                                            )
                                        }
                                    },
                                    onCheckedChange = { isChecked ->
                                        toggleTargetPackage(app.packageName, isChecked)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val STATE_SHOW_APP_SELECTION = "show_app_selection"
        private const val STATE_APP_SEARCH_QUERY = "app_search_query"

        const val STORE_DIR = "/data/system/avium/tee_soft_debug"
        const val CONFIG_FILE = "config.conf"
        const val KEYBOX_FILE = "keybox.xml"

        const val MODE_PATCH = "patch"
        const val MODE_AUTO = "auto"
        const val MODE_GENERATE = "generate"

        fun newIntent(context: Context): Intent {
            return Intent(context, TeeSoftDebugActivity::class.java)
        }
    }
}
