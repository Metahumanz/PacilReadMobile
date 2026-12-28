package com.metahumanz.pacilread.theme

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.metahumanz.pacilread.ui.EdgeToEdgeHelper

abstract class ThemedReaderActivity : AppCompatActivity() {
    private var appliedThemeSignature: String = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeModeHelper.wrapForReader(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeModeHelper.resolveReaderThemeResId(this))
        appliedThemeSignature = ThemeModeHelper.getReaderThemeSignature(this)
        super.onCreate(savedInstanceState)
        EdgeToEdgeHelper.configure(this)
    }

    override fun onResume() {
        super.onResume()
        val desiredSignature = ThemeModeHelper.getReaderThemeSignature(this)
        if (desiredSignature != appliedThemeSignature) recreate()
    }

    protected fun applyResolvedReaderThemeWithoutRecreate() {
        setTheme(ThemeModeHelper.resolveReaderThemeResId(this))
        appliedThemeSignature = ThemeModeHelper.getReaderThemeSignature(this)
        EdgeToEdgeHelper.configure(this)
    }

    protected fun isDarkReaderUi(): Boolean =
        ThemeModeHelper.resolveReaderTokens(this).isDark
}
