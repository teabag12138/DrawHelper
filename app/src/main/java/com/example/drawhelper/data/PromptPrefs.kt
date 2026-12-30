package com.example.drawhelper.data

import android.content.Context
import com.example.drawhelper.R

/**
 * 使用 SharedPreferences 在本地保存和读取“默认预设提示词”
 */
object PromptPrefs {
    private const val PREF_NAME = "draw_helper_prefs"
    private const val KEY_DEFAULT_PROMPT = "key_default_prompt"

    fun getDefaultPrompt(context: Context): String {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val fallback = context.getString(R.string.default_prompt_text)
        return sp.getString(KEY_DEFAULT_PROMPT, fallback) ?: fallback
    }

    fun saveDefaultPrompt(context: Context, prompt: String) {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_DEFAULT_PROMPT, prompt.trim()).apply()
    }
}
