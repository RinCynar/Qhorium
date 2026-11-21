package rj.qmce.lite.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme

/**
 * Pure monochrome black-white-gray color schemes.
 * Aligns with the launcher icon and the home notification-bell visual.
 */
val QmceDarkColorScheme = ColorScheme(
    primary = Color(0xFFDDE2EA),
    primaryDim = Color(0xFFC4C7CF),
    primaryContainer = Color(0xFF2C2D30),
    onPrimary = Color(0xFF1A1C1E),
    onPrimaryContainer = Color(0xFFE2E2E6),
    secondary = Color(0xFFC7C7CC),
    secondaryDim = Color(0xFFAFAFAF),
    secondaryContainer = Color(0xFF323236),
    onSecondary = Color(0xFF1C1C1E),
    onSecondaryContainer = Color(0xFFE5E5EA),
    tertiary = Color(0xFFD1D1D6),
    tertiaryDim = Color(0xFFB5B5BA),
    tertiaryContainer = Color(0xFF28282B),
    onTertiary = Color(0xFF1C1C1E),
    onTertiaryContainer = Color(0xFFE5E5EA),
    surfaceContainerLow = Color(0xFF1A1C1E),
    surfaceContainer = Color(0xFF212124),
    surfaceContainerHigh = Color(0xFF2B2B2F),
    onSurface = Color(0xFFE6E1E5),
    onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099),
    outlineVariant = Color(0xFF44474F),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE6E1E5),
    error = Color(0xFFFFB4AB),
    errorDim = Color(0xFFFF897D),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
)

val QmceLightColorScheme = ColorScheme(
    primary = Color(0xFF1A1C1E),
    primaryDim = Color(0xFF303034),
    primaryContainer = Color(0xFFE2E2E6),
    onPrimary = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFF1A1C1E),
    secondary = Color(0xFF48484A),
    secondaryDim = Color(0xFF636366),
    secondaryContainer = Color(0xFFE5E5EA),
    onSecondary = Color(0xFFFFFFFF),
    onSecondaryContainer = Color(0xFF1C1C1E),
    tertiary = Color(0xFF5C5C60),
    tertiaryDim = Color(0xFF76767A),
    tertiaryContainer = Color(0xFFEBEBF0),
    onTertiary = Color(0xFFFFFFFF),
    onTertiaryContainer = Color(0xFF1C1C1E),
    surfaceContainerLow = Color(0xFFF2F2F7),
    surfaceContainer = Color(0xFFE5E5EA),
    surfaceContainerHigh = Color(0xFFD1D1D6),
    onSurface = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF48484A),
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFFC7C7CC),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1C1C1E),
    error = Color(0xFFBA1A1A),
    errorDim = Color(0xFFDE3730),
    errorContainer = Color(0xFFFFDAD6),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410002),
)

val QmceColorScheme = QmceDarkColorScheme
