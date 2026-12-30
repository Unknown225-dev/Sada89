package com.example.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import com.example.data.model.LanguageMode
import com.example.data.model.ThemeMode
import java.util.Locale

private val SadaDarkColorScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = Color.White,
    primaryContainer = CoralSoftContainer,
    onPrimaryContainer = CoralOnContainer,
    secondary = MintPlayback,
    onSecondary = Color(0xFF002119),
    secondaryContainer = MintContainer,
    onSecondaryContainer = Color(0xFFA2F2DC),
    tertiary = AmberPaused,
    onTertiary = Color(0xFF281900),
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = Color(0xFFFFDEA0),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2C3745),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = DangerRed,
    onError = Color(0xFF3E0000)
)

private val SadaLightColorScheme = lightColorScheme(
    primary = LightCoralPrimary,
    onPrimary = Color.White,
    primaryContainer = LightCoralContainer,
    onPrimaryContainer = LightCoralOnContainer,
    secondary = LightMintPlayback,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCBF2E7),
    onSecondaryContainer = Color(0xFF032119),
    tertiary = LightAmberPaused,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFECC4),
    onTertiaryContainer = Color(0xFF2C1B00),
    background = PaperBg,
    onBackground = PaperOnSurface,
    surface = PaperSurface,
    onSurface = PaperOnSurface,
    surfaceVariant = PaperSurfaceHigh,
    onSurfaceVariant = PaperOnSurfaceMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = Color(0xFFFAF9F6),
    surfaceContainer = PaperSurfaceHigh,
    surfaceContainerHigh = PaperSurfaceHighest,
    surfaceContainerHighest = Color(0xFFDBD7CE),
    outline = PaperOutline,
    outlineVariant = Color(0xFFE7E4DC),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

private val SadaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Immutable
data class SadaExtendedColors(
    val recordActive: Color,
    val recordPaused: Color,
    val playbackWave: Color,
    val subtleDivider: Color,
    val isDark: Boolean
)

val LocalSadaColors = staticCompositionLocalOf {
    SadaExtendedColors(
        recordActive = CoralPrimary,
        recordPaused = AmberPaused,
        playbackWave = MintPlayback,
        subtleDivider = ObsidianOutlineSubtle,
        isDark = true
    )
}

@Immutable
data class SadaLocaleInfo(
    val locale: Locale,
    val isArabic: Boolean,
    val localizedContext: Context,
    val activityContext: Context
)

val LocalSadaLocale = staticCompositionLocalOf<SadaLocaleInfo> {
    error("LocalSadaLocale not provided")
}

object SadaTheme {
    val extendedColors: SadaExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSadaColors.current

    val localeInfo: SadaLocaleInfo
        @Composable
        @ReadOnlyComposable
        get() = LocalSadaLocale.current
}

@Composable
fun SadaAppTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    languageMode: LanguageMode = LanguageMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    // Capture Activity-backed CompositionLocals BEFORE overriding LocalContext
    // so rememberLauncherForActivityResult, BackHandler, Lifecycle, etc. still resolve.
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModelStoreOwner = LocalViewModelStoreOwner.current
    val savedStateRegistryOwner = LocalSavedStateRegistryOwner.current

    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(baseContext) else dynamicLightColorScheme(baseContext)
        }
        isDark -> SadaDarkColorScheme
        else -> SadaLightColorScheme
    }

    val resolvedLocale = remember(languageMode, baseConfig) {
        when (languageMode) {
            LanguageMode.ARABIC -> Locale.Builder().setLanguage("ar").build()
            LanguageMode.ENGLISH -> Locale.ENGLISH
            LanguageMode.SYSTEM -> {
                val sysLocale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    baseConfig.locales[0]
                } else {
                    @Suppress("DEPRECATION")
                    baseConfig.locale
                }
                sysLocale ?: Locale.ENGLISH
            }
        }
    }

    val isArabic = resolvedLocale.language.equals("ar", ignoreCase = true)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val localizedContext = remember(baseContext, resolvedLocale) {
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(resolvedLocale)
        config.setLayoutDirection(resolvedLocale)
        baseContext.createConfigurationContext(config)
    }

    val localizedConfig = remember(localizedContext) {
        localizedContext.resources.configuration
    }

    val extended = remember(isDark) {
        SadaExtendedColors(
            recordActive = if (isDark) CoralPrimary else LightCoralPrimary,
            recordPaused = if (isDark) AmberPaused else LightAmberPaused,
            playbackWave = if (isDark) MintPlayback else LightMintPlayback,
            subtleDivider = if (isDark) ObsidianOutlineSubtle else Color(0xFFE5E1D9),
            isDark = isDark
        )
    }

    val typography = remember(isArabic) { buildSadaTypography(isArabic) }
    val localeInfo = remember(resolvedLocale, isArabic, localizedContext, baseContext) {
        SadaLocaleInfo(resolvedLocale, isArabic, localizedContext, baseContext)
    }

    val providedValues = buildList<ProvidedValue<*>> {
        add(LocalLayoutDirection provides layoutDirection)
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedConfig)
        add(LocalSadaColors provides extended)
        add(LocalSadaLocale provides localeInfo)
        add(LocalLifecycleOwner provides lifecycleOwner)
        add(LocalSavedStateRegistryOwner provides savedStateRegistryOwner)
        activityResultRegistryOwner?.let { add(LocalActivityResultRegistryOwner provides it) }
        onBackPressedDispatcherOwner?.let { add(LocalOnBackPressedDispatcherOwner provides it) }
        viewModelStoreOwner?.let { add(LocalViewModelStoreOwner provides it) }
    }.toTypedArray()

    CompositionLocalProvider(*providedValues) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = SadaShapes,
            content = content
        )
    }
}
