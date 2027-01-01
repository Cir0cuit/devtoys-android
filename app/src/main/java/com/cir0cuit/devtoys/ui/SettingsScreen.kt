package com.cir0cuit.devtoys.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cir0cuit.devtoys.AppLanguage
import com.cir0cuit.devtoys.R
import com.cir0cuit.devtoys.core.designsystem.AccentPresets
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.ScreenInsets
import com.cir0cuit.devtoys.core.ui.SegmentedRow
import com.cir0cuit.devtoys.core.ui.englishStrings
import com.cir0cuit.devtoys.core.ui.findActivity
import com.cir0cuit.devtoys.core.ui.strings
import com.cir0cuit.devtoys.data.SettingsRepository
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import java.text.Collator
import kotlinx.coroutines.launch

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, url, Toast.LENGTH_LONG).show()
    }
}

/** Full-screen pages opened from the About section. */
private enum class AboutPage(@StringRes val title: Int) {
    LIBRARIES(R.string.settings_libraries),
    LICENSE(R.string.settings_license),
    PRIVACY(R.string.settings_privacy)
}

@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState()
) {
    val themeMode by settingsRepository.themeMode.collectAsState()
    val accentColor by settingsRepository.accentColor.collectAsState()
    val amoledMode by settingsRepository.amoledMode.collectAsState()
    val highContrast by settingsRepository.highContrast.collectAsState()
    val hideStatusBar by settingsRepository.hideStatusBar.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val isDarkTheme = when (themeMode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }

    var openPage by rememberSaveable { mutableStateOf<AboutPage?>(null) }
    openPage?.let { page ->
        FullScreenDialog(title = stringResource(page.title), onClose = { openPage = null }) {
            if (page == AboutPage.LIBRARIES) {
                LibrariesContainer(modifier = Modifier.fillMaxSize())
            } else {
                SelectionContainer(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = if (page == AboutPage.LICENSE) LegalTexts.LICENSE else remember(context) { LegalTexts.privacyPolicy(context.strings(), context.englishStrings()) },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().verticalScroll(scrollState)) {
        ScreenTitle(stringResource(R.string.tab_settings))

        SectionHeader(stringResource(R.string.settings_language))
        LanguageRow()

        SectionHeader(stringResource(R.string.settings_appearance))
        SettingLabel(stringResource(R.string.settings_theme))
        ThemeSelector(themeMode) { scope.launch { settingsRepository.setThemeMode(it) } }
        SettingLabel(stringResource(R.string.settings_accent))
        AccentSelector(accentColor) { scope.launch { settingsRepository.setAccentColor(it) } }
        SwitchRow(
            title = stringResource(R.string.settings_amoled),
            supporting = stringResource(if (isDarkTheme) R.string.settings_amoled_note else R.string.settings_amoled_unavailable),
            checked = amoledMode,
            enabled = isDarkTheme
        ) { scope.launch { settingsRepository.setAmoledMode(it) } }

        SectionHeader(stringResource(R.string.settings_display))
        SwitchRow(title = stringResource(R.string.settings_hide_status_bar), checked = hideStatusBar) {
            scope.launch { settingsRepository.setHideStatusBar(it) }
        }

        SectionHeader(stringResource(R.string.settings_accessibility))
        SwitchRow(
            title = stringResource(R.string.settings_high_contrast),
            supporting = stringResource(R.string.settings_high_contrast_note),
            checked = highContrast
        ) { scope.launch { settingsRepository.setHighContrast(it) } }

        SectionHeader(stringResource(R.string.settings_about))
        LinkRow(Icons.Outlined.BugReport, stringResource(R.string.settings_report)) {
            openUrl(context, LegalTexts.ISSUES_URL)
        }
        LinkRow(Icons.Outlined.Code, stringResource(R.string.settings_source)) { openUrl(context, LegalTexts.REPO_URL) }
        LinkRow(Icons.Outlined.Description, stringResource(AboutPage.LIBRARIES.title)) { openPage = AboutPage.LIBRARIES }
        LinkRow(Icons.Outlined.Gavel, stringResource(AboutPage.LICENSE.title)) { openPage = AboutPage.LICENSE }
        LinkRow(Icons.Outlined.Lock, stringResource(AboutPage.PRIVACY.title)) { openPage = AboutPage.PRIVACY }
        if (versionName != null) {
            Text(
                stringResource(R.string.settings_version, versionName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)
            )
        }
    }
}

/** The app's language; a tap opens the list of translations. */
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    // State, because Android does not create the activity again when the new choice is the language already shown.
    var chosen by remember(context) { mutableStateOf(AppLanguage.chosen(context)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val systemLabel = stringResource(R.string.settings_language_system)
    LinkRow(Icons.Outlined.Language, chosen?.let { AppLanguage.nameOf(it) } ?: systemLabel) { picking = true }
    if (!picking) return

    val options = remember(context) { AppLanguage.available(context).map { it to AppLanguage.nameOf(it) }.sortedWith(compareBy(Collator.getInstance()) { it.second }) }
    AlertDialog(
        onDismissRequest = { picking = false },
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            LazyColumn(state = rememberLazyListState(maxOf(0, options.indexOfFirst { it.first == chosen }))) {
                items(listOf(null to systemLabel) + options) { (tag, name) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = tag == chosen, role = Role.RadioButton) {
                                picking = false
                                if (tag != chosen) context.findActivity()?.let { chosen = tag; AppLanguage.choose(it, tag) }
                            }
                    ) {
                        RadioButton(selected = tag == chosen, onClick = null)
                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { picking = false }) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
    )
}

@Composable
private fun ThemeSelector(themeMode: Int, onSelect: (Int) -> Unit) {
    val labels = listOf(R.string.settings_theme_system, R.string.settings_theme_light, R.string.settings_theme_dark)
    SegmentedRow(labels.indices.toList(), themeMode, onSelect, Modifier.padding(horizontal = 16.dp)) { stringResource(labels[it]) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentSelector(selected: Int, onSelect: (Int) -> Unit) {
    val presetColors = AccentPresets.drop(1).map { it.second }
    val dynamicBrush = Brush.sweepGradient(presetColors + presetColors.first())
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AccentPresets.forEachIndexed { index, (nameId, color) ->
            val name = stringResource(nameId)
            val isSelected = index == selected
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .then(
                        if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        else Modifier
                    )
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(index) })
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center
            ) {
                val swatch = Modifier.size(36.dp).clip(CircleShape)
                Box(
                    modifier = if (color == Color.Unspecified) swatch.background(dynamicBrush) else swatch.background(color),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        // Contrast against the swatch itself, not the theme.
                        val checkTint = if (color != Color.Unspecified && color.luminance() > 0.5f) Color.Black else Color.White
                        Icon(Icons.Default.Check, contentDescription = null, tint = checkTint, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    supporting: String? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = if (supporting != null) { { Text(supporting) } } else null,
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
            headlineColor = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        ),
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange
        )
    )
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.background,
            leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenDialog(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    windowInsets = ScreenInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                    title = { FitText(title) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(UiR.string.common_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
                Box(Modifier.windowInsetsPadding(ScreenInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) { content() }
            }
        }
    }
}
