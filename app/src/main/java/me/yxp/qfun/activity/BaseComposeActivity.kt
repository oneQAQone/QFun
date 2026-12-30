package me.yxp.qfun.activity

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.yxp.qfun.ui.designsystem.glass.LocalQFunBackdropConfig
import me.yxp.qfun.ui.designsystem.glass.QFunBackdropConfig
import me.yxp.qfun.ui.designsystem.glass.QFunBackdropStyle
import me.yxp.qfun.ui.designsystem.theme.QFunTheme
import me.yxp.qfun.ui.designsystem.theme.UiStyleConfig
import me.yxp.qfun.utils.qq.HostInfo
import me.yxp.qfun.utils.qq.Toasts
import me.yxp.qfun.utils.ui.BackgroundHelper
import me.yxp.qfun.utils.ui.ThemeHelper
import me.yxp.qfun.utils.ui.UiPreferences

/**
 * Unified Compose Activity base for both standalone QFun screens and QQ-parasitic Activities.
 * Guarantees consistent Edge-to-Edge bars, stable Density (shielded from host overrides),
 * theme & backdrop synchronization, custom background picking, and system bar icon contrast.
 */
@Suppress("DEPRECATION")
abstract class BaseComposeActivity : ComponentActivity() {

    protected var themeMode by mutableIntStateOf(ThemeHelper.MODE_AUTO)
    protected var isDarkTheme by mutableStateOf(false)
    protected var backgroundMode by mutableIntStateOf(BackgroundHelper.MODE_WALLPAPER)
    protected var styleConfig by mutableStateOf(UiStyleConfig.Default)
    protected var customBgBitmap by mutableStateOf<ImageBitmap?>(null)
    protected var customBgVersion by mutableIntStateOf(0)
    private var isSavingCustomBackground = false
    private var pendingStylePersistJob: Job? = null
    private var pendingStyleToPersist: UiStyleConfig? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.applyTheme(this)
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setupTransparentSystemBars()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        syncThemeState()
        syncBackgroundState()
        syncStyleConfig()
    }

    protected fun setQFunContent(content: @Composable () -> Unit) {
        setContent {
            val appMetrics = applicationContext.resources.displayMetrics
            val stableDensity = Density(
                density = appMetrics.density,
                fontScale = appMetrics.scaledDensity / appMetrics.density
            )
            val backdropStyle = when (backgroundMode) {
                BackgroundHelper.MODE_AURORA -> QFunBackdropStyle.AURORA
                BackgroundHelper.MODE_CUSTOM -> QFunBackdropStyle.CUSTOM
                else -> QFunBackdropStyle.WALLPAPER
            }
            val backdropConfig = QFunBackdropConfig(
                style = backdropStyle,
                customImage = customBgBitmap,
                version = customBgVersion
            )
            CompositionLocalProvider(
                LocalDensity provides stableDensity,
                LocalQFunBackdropConfig provides backdropConfig
            ) {
                QFunTheme(darkTheme = isDarkTheme, styleConfig = styleConfig) {
                    content()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkAndUpdateTheme()
        syncBackgroundState()
        if (pendingStyleToPersist == null) {
            syncStyleConfig()
        }
    }

    override fun onPause() {
        flushPendingStyleConfig()
        super.onPause()
    }

    override fun onDestroy() {
        flushPendingStyleConfig()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && Build.VERSION.SDK_INT < 30) {
            (lifecycle as LifecycleRegistry).handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (hasFocus) {
            checkAndUpdateTheme()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_PICK_BACKGROUND) {
            val uri = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (resultCode == RESULT_OK && uri != null) {
                // Synchronously open FD before temporary URI read permission expires.
                val pfd = runCatching { contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
                handleCustomBackgroundSelected(pfd, uri)
            } else if (backgroundMode == BackgroundHelper.MODE_CUSTOM && !BackgroundHelper.hasCustomBackground(this)) {
                backgroundMode = BackgroundHelper.MODE_WALLPAPER
            }
        }
    }

    private fun syncThemeState() {
        themeMode = ThemeHelper.getThemeMode(this)
        isDarkTheme = ThemeHelper.isNightMode(this)
        updateSystemBarAppearance()
    }

    private fun syncBackgroundState() {
        if (isSavingCustomBackground) return
        backgroundMode = BackgroundHelper.getBackgroundMode(this)
        val cached = BackgroundHelper.getCachedCustomBitmap(this)
        if (cached != null && !cached.isRecycled) {
            customBgBitmap = cached.asImageBitmap()
            return
        }
        if (BackgroundHelper.hasCustomBackground(this)) {
            lifecycleScope.launch(Dispatchers.IO) {
                val loaded = BackgroundHelper.loadCustomBackgroundBitmap(this@BaseComposeActivity)
                withContext(Dispatchers.Main) {
                    customBgBitmap = loaded?.asImageBitmap()
                    customBgVersion += 1
                }
            }
        } else {
            customBgBitmap = null
        }
    }

    private fun syncStyleConfig() {
        styleConfig = UiPreferences.loadStyleConfig(this)
    }

    private fun checkAndUpdateTheme() {
        if (themeMode == ThemeHelper.MODE_AUTO) {
            val newNightMode = ThemeHelper.isNightMode(this)
            if (isDarkTheme != newNightMode) {
                isDarkTheme = newNightMode
                updateSystemBarAppearance()
            }
        }
    }

    private fun setupTransparentSystemBars() {
        window.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
            clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isNavigationBarContrastEnforced = false
            }
        }
    }

    protected fun applyThemeMode(mode: Int) {
        if (themeMode == mode) return
        themeMode = mode
        ThemeHelper.setThemeMode(mode, this)
        isDarkTheme = ThemeHelper.isNightMode(this)
        ThemeHelper.applyTheme(this)
        updateSystemBarAppearance()
    }

    protected fun applyBackgroundMode(mode: Int) {
        if (mode == BackgroundHelper.MODE_CUSTOM && !BackgroundHelper.hasCustomBackground(this)) {
            startPickCustomBackground()
            return
        }
        backgroundMode = mode
        BackgroundHelper.setBackgroundMode(mode, this)
    }

    protected fun applyStyleConfig(config: UiStyleConfig) {
        val normalized = config.normalized()
        if (styleConfig == normalized) return
        styleConfig = normalized
        pendingStyleToPersist = normalized
        pendingStylePersistJob?.cancel()
        pendingStylePersistJob = lifecycleScope.launch {
            delay(STYLE_PERSIST_DEBOUNCE_MS)
            flushPendingStyleConfig()
        }
    }

    private fun flushPendingStyleConfig() {
        pendingStylePersistJob?.cancel()
        pendingStylePersistJob = null
        val pending = pendingStyleToPersist ?: return
        pendingStyleToPersist = null
        UiPreferences.saveStyleConfig(pending, this)
    }

    protected fun startPickCustomBackground() {
        val candidates = listOf(
            Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
        for (intent in candidates) {
            val launched = runCatching {
                startActivityForResult(intent, REQUEST_CODE_PICK_BACKGROUND)
            }.isSuccess
            if (launched) return
        }
        showFeedback(isSuccess = false, message = "无法打开图片选择器")
    }

    private fun handleCustomBackgroundSelected(pfd: ParcelFileDescriptor?, uri: Uri) {
        isSavingCustomBackground = true
        lifecycleScope.launch(Dispatchers.IO) {
            val result = BackgroundHelper.saveCustomBackgroundFromFd(this@BaseComposeActivity, pfd, uri)
            withContext(Dispatchers.Main) {
                isSavingCustomBackground = false
                result.fold(
                    onSuccess = { bitmap ->
                        customBgBitmap = bitmap.asImageBitmap()
                        customBgVersion += 1
                        backgroundMode = BackgroundHelper.MODE_CUSTOM
                        showFeedback(isSuccess = true, message = "背景图已更新")
                    },
                    onFailure = { error ->
                        showFeedback(
                            isSuccess = false,
                            message = "背景图设置失败: ${error.message ?: "无法读取图片"}"
                        )
                    }
                )
            }
        }
    }

    private fun showFeedback(isSuccess: Boolean, message: String) {
        if (HostInfo.isInHostProcess) {
            Toasts.qqToast(if (isSuccess) 2 else 1, message)
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSystemBarAppearance() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isDarkTheme
        controller.isAppearanceLightNavigationBars = !isDarkTheme
    }

    companion object {
        private const val REQUEST_CODE_PICK_BACKGROUND = 1099
        private const val STYLE_PERSIST_DEBOUNCE_MS = 220L
    }
}
