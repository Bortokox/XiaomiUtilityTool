package io.github.bortokox.xiaomiutilitytool.util

import androidx.annotation.StringRes
import io.github.bortokox.xiaomiutilitytool.App

/**
 * Localized string from anywhere (UI, ViewModel, repositories). Uses the application
 * context, which follows the app's language (system or per-app language).
 */
fun str(@StringRes id: Int, vararg args: Any): String =
    if (args.isEmpty()) App.instance.getString(id) else App.instance.getString(id, *args)
