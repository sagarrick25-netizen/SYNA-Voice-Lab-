package com.syna.voicelab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.syna.voicelab.ui.SynaApp
import com.syna.voicelab.ui.theme.SynaTheme
import com.syna.voicelab.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 13, 20)
        window.navigationBarColor = android.graphics.Color.rgb(8, 13, 20)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = 0
        val viewModel = ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(application))[MainViewModel::class.java]
        setContent { SynaTheme { SynaApp(viewModel) } }
    }
}
