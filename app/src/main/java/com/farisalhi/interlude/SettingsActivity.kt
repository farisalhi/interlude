package com.farisalhi.interlude

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings, behind the cog on Home and Lists: vibration, backups (Backup.kt), and about the app. */
class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lockPortraitOnPhones()
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            DictionaryTheme(insetStatusBar = android.os.Build.VERSION.SDK_INT < 33) {
                SettingsScreen(onBack = { onBackPressedDispatcher.onBackPressed() })
            }
        }
    }
}

@Composable
private fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val collections = rememberWordCollections()
    val haptics = rememberAppHaptics()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var vibration by remember { mutableStateOf(HapticsSetting.isOn(context)) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    suspend fun say(message: String) {
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(message)
    }
    // Export to a file the user names, or import one they pick, which merges into Lists.
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val saved = collections.savedWords
        val lists = collections.lists
        val review = collections.reviewRecords
        scope.launch {
            val written = withContext(Dispatchers.IO) { writeBackup(context, uri, saved, lists, review) }
            say(if (written) exportSummaryMessage(lists.size, saved.size) else "Couldn't save the backup")
        }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val backup = withContext(Dispatchers.IO) { readBackup(context, uri) }
            say(
                if (backup == null) "That file isn't an Interlude backup"
                else importSummaryMessage(collections.importBackup(backup))
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        var headlineHeight by remember { mutableIntStateOf(1) }
        val headlineGone = posterProgress(listState) { headlineHeight }
        DictionaryDetailScaffold(
            title = "Settings",
            onBack = onBack,
            listState = listState,
            collapsedTitleAlpha = { collapsedTitleAlpha(headlineGone()) }
        ) {
            // The same headline as Home and Lists, which open this page.
            item(key = "title") {
                PageHeadline("Settings", headlineGone, Modifier.onSizeChanged { headlineHeight = it.height.coerceAtLeast(1) })
            }
            section("Feedback") {
                item(key = "vibration") {
                    fun toggle() {
                        vibration = !vibration
                        HapticsSetting.set(context, vibration)
                        // Felt when turned on; silent, as it should be, when turned off.
                        haptics(Haptic.Tick)
                    }
                    SettingRow(
                        Icons.Rounded.Vibration, "Vibration", "Small taps and ticks as you use the app",
                        index = 0, count = 1,
                        onClick = ::toggle,
                        modifier = Modifier.semantics {
                            role = Role.Switch
                            toggleableState = ToggleableState(vibration)
                        },
                        // The whole row is the switch, so this one only shows its state.
                        trailing = { Switch(checked = vibration, onCheckedChange = null) }
                    )
                }
            }
            section("Backup") {
                item(key = "export") {
                    SettingRow(
                        Icons.Rounded.SaveAlt, "Export backup", "Save your lists, saved words and review progress to a file",
                        index = 0, count = 2, onClick = { exportBackup.launch(backupFileName()) }
                    )
                }
                item(key = "import") {
                    SettingRow(
                        Icons.Rounded.FileOpen, "Import backup", "Add lists and saved words from a backup file. Nothing is removed.",
                        index = 1, count = 2,
                        // Some file managers don't label .json files, so accept any file.
                        onClick = { importBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }
                    )
                }
            }
            section("About") {
                item(key = "licenses") {
                    SettingRow(
                        Icons.Rounded.Description, "Licenses and attribution", "Where the dictionary comes from",
                        index = 0, count = 2, onClick = { showLicenses = true }
                    )
                }
                item(key = "version") {
                    SettingRow(Icons.Rounded.Info, "Version", version, index = 1, count = 2)
                }
            }
            collapseRoom(listState) { headlineHeight }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp)) {
            RoundedSnackbar(it)
        }
    }
    if (showLicenses) LicenseBottomSheet(onDismiss = { showLicenses = false })
}

private fun LazyListScope.section(title: String, rows: LazyListScope.() -> Unit) {
    item(key = "section:$title") { SectionHeader(title, verticalPadding = 4.dp) }
    rows()
}

/** One setting: an icon, what it is and a line on what it does. Without [onClick], it only informs. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    description: String,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val shapes = ListItemDefaults.segmentedShapes(index = index, count = count)
    val colors = ListItemDefaults.segmentedColors(containerColor = DictionarySurfaces.card)
    val leading = @Composable { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
    val supporting = @Composable {
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val content = @Composable { Text(title, style = MaterialTheme.typography.titleMedium) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick, shapes = shapes, colors = colors, leadingContent = leading,
            trailingContent = trailing, supportingContent = supporting, content = content,
            modifier = modifier.fillMaxWidth()
        )
    } else {
        SegmentedListItem(
            shapes = shapes, colors = colors, leadingContent = leading,
            trailingContent = trailing, supportingContent = supporting, content = content,
            modifier = modifier.fillMaxWidth()
        )
    }
}
