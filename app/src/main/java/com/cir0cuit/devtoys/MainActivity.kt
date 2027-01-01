package com.cir0cuit.devtoys

import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.net.Uri
import android.os.Bundle
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cir0cuit.devtoys.tools.base.SharedContent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import com.cir0cuit.devtoys.core.designsystem.DevToysTheme
import com.cir0cuit.devtoys.core.ui.ProvideClipboard
import com.cir0cuit.devtoys.core.ui.clearLongTexts
import com.cir0cuit.devtoys.core.ui.deleteLeftovers
import com.cir0cuit.devtoys.data.SettingsRepository
import com.cir0cuit.devtoys.tools.base.ToolRegistry
import com.cir0cuit.devtoys.ui.MainScreen
import com.cir0cuit.devtoys.ui.SVG_TYPE
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.lifecycleScope

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var toolRegistry: ToolRegistry
    @Inject lateinit var settingsRepository: SettingsRepository

    // Content that is not handed to a tool or dismissed yet; after recreation it is read from the intent again.
    private var shared by mutableStateOf<SharedContent?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppLanguage.override(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && settingsRepository.hideStatusBar.value) {
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedContent(intent)?.let {
            setIntent(intent)
            shared = it
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // A screen the system only put away still needs its texts when it comes back, so it keeps counting.
        if (isFinishing || isChangingConfigurations) liveScreens--
        if (isFinishing && liveScreens == 0) clearLongTexts()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(SHARE_DONE_KEY, shared == null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        AppLanguage.handOver(this)
        if (savedInstanceState?.getBoolean(SHARE_DONE_KEY) != true) shared = sharedContent(intent)
        if (savedInstanceState == null) lifecycleScope.launch(Dispatchers.IO) { deleteLeftovers(applicationContext) }
        liveScreens++
        // Edge to edge on every version, as Android 15 enforces it, so the insets and the keyboard behave the same everywhere.
        WindowCompat.setDecorFitsSystemWindows(window, false)

        splashScreen.setKeepOnScreenCondition {
            !settingsRepository.isLoaded.value
        }
        
        setContent {
            val themeMode by settingsRepository.themeMode.collectAsState()
            val accentColor by settingsRepository.accentColor.collectAsState()
            val amoledMode by settingsRepository.amoledMode.collectAsState()
            val highContrast by settingsRepository.highContrast.collectAsState()
            val hideStatusBar by settingsRepository.hideStatusBar.collectAsState()
            
            androidx.compose.runtime.LaunchedEffect(hideStatusBar) {
                val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
                if (hideStatusBar) {
                    windowInsetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    windowInsetsController.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                } else {
                    windowInsetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                    windowInsetsController.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                }
            }
            
            val isDarkTheme = when (themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            
            DevToysTheme(darkTheme = isDarkTheme, accent = accentColor, amoled = amoledMode, highContrast = highContrast) {
                val barColor = MaterialTheme.colorScheme.background.toArgb()
                androidx.compose.runtime.LaunchedEffect(isDarkTheme, barColor) {
                    window.statusBarColor = barColor
                    window.navigationBarColor = barColor
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDarkTheme
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }
                ProvideClipboard {
                    MainScreen(
                        toolRegistry = toolRegistry,
                        settingsRepository = settingsRepository,
                        initialToolId = intent.getStringExtra("tool"),
                        shared = shared,
                        onShareDone = { shared = null }
                    )
                }
            }
        }
    }
}

/** Screens of this process whose state is still needed. A file opened from another app gets its own. */
private var liveScreens = 0

private const val SHARE_DONE_KEY = "share_done"

private fun Context.sharedContent(intent: Intent): SharedContent? {
    val stream = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        else -> return null
    }
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
    // Some apps send plain text both as EXTRA_TEXT and as a file; the text is what the user meant.
    if (stream != null && !(text != null && intent.type == "text/plain")) {
        // A type such as image/* says less than what the provider knows about the file.
        val known = contentResolver.getType(stream)
        val sent = intent.type
        val type = if (sent == null || '*' in sent && known?.substringBefore('/') == sent.substringBefore('/')) known else sent
        if (type?.startsWith("image/") == true && type != SVG_TYPE) return SharedContent.Image(stream)
        return SharedContent.File(stream, displayName(stream, type), type)
    }
    return text?.let { SharedContent.Text(it) }
}

/** The file's display name; when the provider has none, a name built from the MIME type so the extension still routes it. */
private fun Context.displayName(uri: Uri, type: String?): String =
    runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { '.' in it }
        ?: "file." + (type?.let { typeExtensions[it] ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "bin")

/** Types from the manifest that MimeTypeMap does not know on every Android version. */
private val typeExtensions = mapOf(
    "application/gzip" to "gz", "application/x-gzip" to "gz",
    "application/yaml" to "yaml", "application/x-yaml" to "yaml", "application/sql" to "sql",
    "application/x-pem-file" to "pem", "application/x-x509-ca-cert" to "crt", "application/pkix-cert" to "cer",
    "application/x-pkcs7-certificates" to "p7b", "application/pkcs7-mime" to "p7b"
)
