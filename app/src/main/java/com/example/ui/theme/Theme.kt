package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StauntonDarkColorScheme = darkColorScheme(
    primary = BrassGold,
    onPrimary = BrassGoldDeep,
    primaryContainer = BrassGoldContainer,
    onPrimaryContainer = BrassGoldLight,
    secondary = TournamentSage,
    onSecondary = TournamentSageDeep,
    secondaryContainer = TournamentSageContainer,
    onSecondaryContainer = TournamentSageLight,
    tertiary = WarmAmber,
    onTertiary = BrassGoldDeep,
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = BrassGoldLight,
    background = ObsidianGround,
    onBackground = AlabasterInk,
    surface = ObsidianSurface,
    onSurface = AlabasterInk,
    surfaceVariant = ObsidianSurfaceContainerHigh,
    onSurfaceVariant = AlabasterMuted,
    surfaceContainerLowest = ObsidianGround,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = ObsidianSurfaceContainerHighest,
    outline = StoneOutline,
    outlineVariant = StoneOutlineVariant,
    error = CrimsonError,
    onError = CrimsonErrorDark,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = CrimsonErrorLight
)

private val StauntonLightColorScheme = lightColorScheme(
    primary = ClubGreen,
    onPrimary = ClubGreenOn,
    primaryContainer = ClubGreenContainer,
    onPrimaryContainer = ClubGreenOnContainer,
    secondary = BronzeAccent,
    onSecondary = BronzeAccentOn,
    secondaryContainer = BronzeAccentContainer,
    onSecondaryContainer = BronzeAccentOnContainer,
    tertiary = SlateTeal,
    onTertiary = ClubGreenOn,
    tertiaryContainer = SlateTealContainer,
    onTertiaryContainer = SlateTealOnContainer,
    background = ParchmentGround,
    onBackground = EspressoInk,
    surface = ParchmentSurface,
    onSurface = EspressoInk,
    surfaceVariant = ParchmentSurfaceHigh,
    onSurfaceVariant = EspressoMuted,
    surfaceContainerLowest = ParchmentSurface,
    surfaceContainerLow = ParchmentSurfaceLow,
    surfaceContainer = ParchmentSurfaceContainer,
    surfaceContainerHigh = ParchmentSurfaceHigh,
    surfaceContainerHighest = ParchmentSurfaceHighest,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant,
    error = LightError,
    onError = ClubGreenOn,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightErrorOnContainer
)

val StauntonShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class AppAppearance(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromName(raw: String?): AppAppearance =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

@Composable
fun StauntonTheme(
    appearance: AppAppearance = AppAppearance.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (appearance) {
        AppAppearance.DARK -> true
        AppAppearance.LIGHT -> false
        AppAppearance.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) StauntonDarkColorScheme else StauntonLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StauntonTypography,
        shapes = StauntonShapes,
        content = content
    )
}
