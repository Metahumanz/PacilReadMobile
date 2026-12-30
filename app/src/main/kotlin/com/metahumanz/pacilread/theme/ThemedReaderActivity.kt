package com.metahumanz.pacilread.theme

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.metahumanz.pacilread.ui.EdgeToEdgeHelper

abstract class ThemedReaderActivity : AppCompatActivity() {
    private var appliedThemeSignature: String = ""
    private var appliedThemeRes = 0

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeModeHelper.wrapForReader(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedThemeRes = ThemeModeHelper.resolveReaderThemeResId(this)
        setTheme(appliedThemeRes)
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
        val next = ThemeModeHelper.resolveReaderThemeResId(this)
        if (next != appliedThemeRes) {
            // Stacking night and day styles on the same theme can reuse the last
            // window's drawable colours. Give every new panel one clean theme key.
            setTheme(next)
            theme.setTo(resources.newTheme().apply { applyStyle(next, true) })
            appliedThemeRes = next
        }
        appliedThemeSignature = ThemeModeHelper.getReaderThemeSignature(this)
        EdgeToEdgeHelper.configure(this)
    }

    protected fun isDarkReaderUi(): Boolean =
        ThemeModeHelper.resolveReaderTokens(this).isDark
}
