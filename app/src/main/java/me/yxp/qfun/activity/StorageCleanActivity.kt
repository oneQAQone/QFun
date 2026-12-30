package me.yxp.qfun.activity

import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import me.yxp.qfun.ui.feature.storage.StorageCleanScreen
import me.yxp.qfun.ui.feature.storage.StorageCleanViewModel

class StorageCleanActivity : BaseComposeActivity() {

    private val viewModel by lazy { ViewModelProvider(this)[StorageCleanViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setQFunContent {
            StorageCleanScreen(
                viewModel = viewModel,
                onBackClick = ::finish
            )
        }
    }
}
