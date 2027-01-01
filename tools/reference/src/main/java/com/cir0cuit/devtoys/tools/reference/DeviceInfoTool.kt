package com.cir0cuit.devtoys.tools.reference

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.webkit.WebSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.ui.FitText
import com.cir0cuit.devtoys.core.ui.R as UiR
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.shareText
import com.cir0cuit.devtoys.core.ui.systemLocales
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal typealias InfoSection = Pair<String, List<Pair<String, String>>>

internal fun densityBucket(dpi: Int): String = when {
    dpi <= 120 -> "ldpi"
    dpi <= 160 -> "mdpi"
    dpi <= 213 -> "tvdpi"
    dpi <= 240 -> "hdpi"
    dpi <= 320 -> "xhdpi"
    dpi <= 480 -> "xxhdpi"
    else -> "xxxhdpi"
}

/** 1536 -> "1.5 KiB"; binary units, one decimal. */
internal fun formatBinarySize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    var v = bytes.toDouble()
    var unit = 0
    while (v >= 1024 && unit < 5) { v /= 1024; unit++ }
    return String.format(Locale.ROOT, "%.1f %s", v, listOf("B", "KiB", "MiB", "GiB", "TiB", "PiB")[unit])
}

internal fun infoMarkdown(sections: List<InfoSection>): String = sections.joinToString("\n\n") { (title, rows) ->
    "### $title\n" + rows.joinToString("\n") { (k, v) -> "- **$k**: $v" }
}

private fun wholeNumber(value: Float) = "%.0f".format(Locale.ROOT, value)

private fun collectDeviceInfo(context: Context, strings: Strings, screenWidthDp: Int, screenHeightDp: Int, fontScale: Float): List<InfoSection> {
    val device = buildList {
        add(strings.get(R.string.device_manufacturer) to Build.MANUFACTURER)
        add(strings.get(R.string.device_model) to Build.MODEL)
        add(strings.get(R.string.device_brand) to Build.BRAND)
        add(strings.get(R.string.device_codename) to Build.DEVICE)
        add(strings.get(R.string.device_product) to Build.PRODUCT)
        add(strings.get(R.string.device_hardware) to Build.HARDWARE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(strings.get(R.string.device_soc) to "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}")
        add(strings.get(R.string.device_abis) to Build.SUPPORTED_ABIS.joinToString(", "))
    }
    val os = listOf(
        strings.get(R.string.device_android_version) to Build.VERSION.RELEASE,
        strings.get(R.string.device_api_level) to Build.VERSION.SDK_INT.toString(),
        strings.get(R.string.device_security_patch) to Build.VERSION.SECURITY_PATCH,
        strings.get(R.string.device_build) to Build.DISPLAY,
        strings.get(R.string.device_fingerprint) to Build.FINGERPRINT,
        strings.get(R.string.device_kernel) to (System.getProperty("os.version") ?: strings.get(R.string.device_unknown))
    )

    val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    val metrics = DisplayMetrics().also {
        @Suppress("DEPRECATION")
        display.getRealMetrics(it)
    }
    val dpi = metrics.densityDpi
    val maxHz = display.supportedModes.maxOf { it.refreshRate }
    val screen = listOf(
        strings.get(R.string.device_resolution) to "${metrics.widthPixels} × ${metrics.heightPixels} px",
        strings.get(R.string.device_app_window) to "$screenWidthDp × $screenHeightDp dp",
        strings.get(R.string.device_density) to "$dpi dpi (${densityBucket(dpi)}), ${metrics.density}x",
        strings.get(R.string.device_refresh_rate) to strings.get(R.string.device_refresh_rate_value, wholeNumber(display.refreshRate), wholeNumber(maxHz)),
        strings.get(R.string.device_font_scale) to "${fontScale}x"
    )

    val memInfo = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    val memory = listOf(
        strings.get(R.string.device_ram_total) to formatBinarySize(memInfo.totalMem),
        strings.get(R.string.device_ram_available) to formatBinarySize(memInfo.availMem),
        strings.get(R.string.device_heap_limit) to formatBinarySize(Runtime.getRuntime().maxMemory())
    )

    val locales = context.systemLocales()
    val zone = ZoneId.systemDefault()
    val locale = listOf(
        strings.get(R.string.device_locale) to locales[0].toLanguageTag(),
        strings.get(R.string.device_languages) to locales.toLanguageTags().replace(",", ", "),
        strings.get(R.string.device_time_zone) to "${zone.id} (UTC${zone.rules.getOffset(Instant.now()).id.replace("Z", "+00:00")})"
    )
    return listOf(
        strings.get(R.string.device_section_device) to device,
        "Android" to os,
        strings.get(R.string.device_section_screen) to screen,
        strings.get(R.string.device_section_memory) to memory,
        strings.get(R.string.device_section_locale) to locale
    )
}

class DeviceInfoTool : Tool {
    override val descriptor = ToolDescriptor(
        "device-info",
        R.string.device_title,
        R.string.device_description,
        Icons.Default.PhoneAndroid,
        ToolCategory.NETWORK_SYSTEM,
        R.string.device_keywords
    )

    @Composable
    override fun Content(modifier: Modifier) {
        val context = LocalContext.current
        val strings = rememberStrings()
        val config = LocalConfiguration.current
        val clipboard = LocalClipboardManager.current
        val base = remember(config, strings) { collectDeviceInfo(context, strings, config.screenWidthDp, config.screenHeightDp, config.fontScale) }
        // Loading the WebView provider can take a few hundred ms, so keep it off the main thread.
        val userAgent by produceState(uiText(R.string.device_loading)) {
            value = withContext(Dispatchers.Default) {
                runCatching<UiText> { UiText.Plain(WebSettings.getDefaultUserAgent(context)) }.getOrDefault(uiText(R.string.device_not_available))
            }
        }
        val sections = base + ("WebView" to listOf(strings.get(R.string.device_user_agent) to userAgent.get(strings)))

        ToolScaffold(stringResource(descriptor.title), modifier = modifier) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { clipboard.setText(AnnotatedString(infoMarkdown(sections))) },
                    modifier = Modifier.weight(1f)
                ) { FitText(stringResource(R.string.device_copy_markdown)) }
                OutlinedButton(onClick = { shareText(context, infoMarkdown(sections)) }, modifier = Modifier.weight(1f)) {
                    FitText(stringResource(UiR.string.common_share))
                }
            }
            sections.forEach { (title, rows) ->
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                )
                LabeledValueSlab(rows)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
