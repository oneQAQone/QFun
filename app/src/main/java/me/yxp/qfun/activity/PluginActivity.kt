package me.yxp.qfun.activity

import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import me.yxp.qfun.ui.feature.plugin.PluginScreen
import me.yxp.qfun.ui.feature.plugin.PluginViewModel
import me.yxp.qfun.utils.net.HttpUtils

@Suppress("DEPRECATION")
class PluginActivity : BaseComposeActivity() {

    private val viewModel by lazy { ViewModelProvider(this)[PluginViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setQFunContent {
            PluginScreen(
                viewModel = viewModel,
                themeMode = themeMode,
                onThemeModeSelect = ::applyThemeMode,
                backgroundMode = backgroundMode,
                customBgPreview = customBgBitmap,
                onBackgroundModeSelect = ::applyBackgroundMode,
                onPickCustomBackground = ::startPickCustomBackground,
                styleConfig = styleConfig,
                onStyleConfigChange = ::applyStyleConfig,
                onBackClick = ::finish,
                onPickIcon = ::openPickIcon,
                onOpenDocs = ::openDocs
            )
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        val uri = data.data ?: return

        if (requestCode == REQUEST_CODE_PICK_ICON) {
            viewModel.handleIconSelection(this, uri)
        }
    }

    private fun openPickIcon() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, REQUEST_CODE_PICK_ICON)
    }

    private fun openDocs() = runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, "${HttpUtils.HOST}/doc.php".toUri()))
    }

    companion object {
        const val REQUEST_CODE_PICK_ICON = 1004
    }
}
