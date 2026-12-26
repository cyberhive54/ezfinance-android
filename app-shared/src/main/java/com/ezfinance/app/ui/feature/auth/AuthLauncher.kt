package com.ezfinance.app.ui.feature.auth

import androidx.compose.runtime.staticCompositionLocalOf

/** Auth destinations used by shared settings/gear shortcuts; supplied by the Direct shell. */
enum class AuthScreen { SIGN_IN, SIGN_UP, FORGOT, RESET }

/** Launches the paid/auth overlay; no-op in EZfinance Open. */
val LocalAuthLauncher = staticCompositionLocalOf<(AuthScreen) -> Unit> { {} }
