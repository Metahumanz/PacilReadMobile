package com.metahumanz.pacilread.theme

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import com.metahumanz.pacilread.ui.EdgeToEdgeHelper

abstract class ThemedActivity : AppCompatActivity() {
    private var appliedThemeSignature: String = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeModeHelper.wrapForApp(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(ThemeModeHelper.resolveAppThemeResId(this))
        appliedThemeSignature = ThemeModeHelper.getAppThemeSignature(this)
        super.onCreate(savedInstanceState)
        EdgeToEdgeHelper.configure(this)
    }

    override fun setContentView(layoutResID: Int) {
        super.setContentView(layoutResID)
        EdgeToEdgeHelper.applySystemBarPaddingToContentRoot(this)
        applyDynamicThemeToWindow()
    }

    override fun setContentView(view: View?) {
        super.setContentView(view)
        EdgeToEdgeHelper.applySystemBarPaddingToContentRoot(this)
        applyDynamicThemeToWindow()
    }

    override fun setContentView(view: View?, params: ViewGroup.LayoutParams?) {
        super.setContentView(view, params)
        EdgeToEdgeHelper.applySystemBarPaddingToContentRoot(this)
        applyDynamicThemeToWindow()
    }

    override fun onResume() {
        super.onResume()
        val desiredSignature = ThemeModeHelper.getAppThemeSignature(this)
        if (desiredSignature != appliedThemeSignature) recreate()
    }

    protected fun applyDynamicThemeToWindow(tokens: AppThemeTokens = ThemeModeHelper.resolveAppTokens(this)) {
        appliedThemeSignature = tokens.signature
        AppThemeStylist.applyToActivity(this, tokens)
        EdgeToEdgeHelper.configure(this)
    }

    protected fun isDarkAppTheme(): Boolean = ThemeModeHelper.resolveAppTokens(this).isDark
}
