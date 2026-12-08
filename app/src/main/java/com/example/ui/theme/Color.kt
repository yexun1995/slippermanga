package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.data.model.ThemePreset

data class ThemePaletteTokens(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val background: Color,
    val surface: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color
)

fun tokensForPreset(
    preset: ThemePreset,
    darkTheme: Boolean,
    oledPureBlack: Boolean
): ThemePaletteTokens {
    val base = when (preset) {
        ThemePreset.INDIGO_NIGHT -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFF93A5FF),
                onPrimary = Color(0xFF0E1B4A),
                primaryContainer = Color(0xFF283566),
                onPrimaryContainer = Color(0xFFDDE1FF),
                secondary = Color(0xFF7FD0E8),
                onSecondary = Color(0xFF002631),
                secondaryContainer = Color(0xFF1C3341),
                onSecondaryContainer = Color(0xFFCBEFFF),
                tertiary = Color(0xFFA7B8FF),
                onTertiary = Color(0xFF12204F),
                tertiaryContainer = Color(0xFF2B3863),
                onTertiaryContainer = Color(0xFFE0E6FF),
                background = Color(0xFF11131C),
                surface = Color(0xFF161925),
                surfaceContainerLowest = Color(0xFF0C0E15),
                surfaceContainerLow = Color(0xFF151824),
                surfaceContainer = Color(0xFF1C202E),
                surfaceContainerHigh = Color(0xFF252A3C),
                surfaceContainerHighest = Color(0xFF30364B),
                onSurface = Color(0xFFECEEF8),
                onSurfaceVariant = Color(0xFFA3AAC2),
                outline = Color(0xFF3A4157),
                outlineVariant = Color(0xFF272C3D)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF3F51B5),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDDE1FF),
                onPrimaryContainer = Color(0xFF0D1B5B),
                secondary = Color(0xFF006782),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFBEEAF7),
                onSecondaryContainer = Color(0xFF001F29),
                tertiary = Color(0xFF535FA6),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFE1E4FF),
                onTertiaryContainer = Color(0xFF121C59),
                background = Color(0xFFF7F8FC),
                surface = Color(0xFFFDFDFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF3F4FA),
                surfaceContainer = Color(0xFFECEEF6),
                surfaceContainerHigh = Color(0xFFE3E6F1),
                surfaceContainerHighest = Color(0xFFD9DDEA),
                onSurface = Color(0xFF171923),
                onSurfaceVariant = Color(0xFF5A6074),
                outline = Color(0xFFBDC3D6),
                outlineVariant = Color(0xFFDCE0EC)
            )
        }

        ThemePreset.TIDAL_WAVE -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFF5CD5FB),
                onPrimary = Color(0xFF003544),
                primaryContainer = Color(0xFF004D62),
                onPrimaryContainer = Color(0xFFB8EAFF),
                secondary = Color(0xFF81D8D0),
                onSecondary = Color(0xFF003734),
                secondaryContainer = Color(0xFF134845),
                onSecondaryContainer = Color(0xFFBCEFEA),
                tertiary = Color(0xFF9AC5FF),
                onTertiary = Color(0xFF002E5C),
                tertiaryContainer = Color(0xFF144272),
                onTertiaryContainer = Color(0xFFD2E5FF),
                background = Color(0xFF0D141A),
                surface = Color(0xFF121B22),
                surfaceContainerLowest = Color(0xFF090F14),
                surfaceContainerLow = Color(0xFF111A21),
                surfaceContainer = Color(0xFF18222B),
                surfaceContainerHigh = Color(0xFF202C37),
                surfaceContainerHighest = Color(0xFF293744),
                onSurface = Color(0xFFE6F0F5),
                onSurfaceVariant = Color(0xFF96ACB8),
                outline = Color(0xFF354654),
                outlineVariant = Color(0xFF22303B)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF006782),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFB8EAFF),
                onPrimaryContainer = Color(0xFF001F29),
                secondary = Color(0xFF006A63),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFB7F1EA),
                onSecondaryContainer = Color(0xFF00201D),
                tertiary = Color(0xFF295EA6),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFD6E3FF),
                onTertiaryContainer = Color(0xFF001B3E),
                background = Color(0xFFF5F9FC),
                surface = Color(0xFFFCFEFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF0F5F9),
                surfaceContainer = Color(0xFFE7EFF5),
                surfaceContainerHigh = Color(0xFFDCE6EE),
                surfaceContainerHighest = Color(0xFFD1DDE7),
                onSurface = Color(0xFF131D24),
                onSurfaceVariant = Color(0xFF4F626E),
                outline = Color(0xFFB3C3CE),
                outlineVariant = Color(0xFFD6E1E9)
            )
        }

        ThemePreset.TAKO -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFFF3B375),
                onPrimary = Color(0xFF462A00),
                primaryContainer = Color(0xFF5D3E15),
                onPrimaryContainer = Color(0xFFFFDCBA),
                secondary = Color(0xFFCBBBF0),
                onSecondary = Color(0xFF31244E),
                secondaryContainer = Color(0xFF433663),
                onSecondaryContainer = Color(0xFFEBE0FF),
                tertiary = Color(0xFF8CD3CB),
                onTertiary = Color(0xFF003733),
                tertiaryContainer = Color(0xFF144A46),
                onTertiaryContainer = Color(0xFFBDF2EC),
                background = Color(0xFF181520),
                surface = Color(0xFF1F1B29),
                surfaceContainerLowest = Color(0xFF110F18),
                surfaceContainerLow = Color(0xFF1D1926),
                surfaceContainer = Color(0xFF252030),
                surfaceContainerHigh = Color(0xFF2F293D),
                surfaceContainerHighest = Color(0xFF39324A),
                onSurface = Color(0xFFF2ECF8),
                onSurfaceVariant = Color(0xFFB6AEC7),
                outline = Color(0xFF49405C),
                outlineVariant = Color(0xFF312B40)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF66577E),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFECDCFF),
                onPrimaryContainer = Color(0xFF221437),
                secondary = Color(0xFF9C5E1A),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFDDBD),
                onSecondaryContainer = Color(0xFF331B00),
                tertiary = Color(0xFF266B64),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFB8F0E8),
                onTertiaryContainer = Color(0xFF00201D),
                background = Color(0xFFFAF8FC),
                surface = Color(0xFFFFFEFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF5F1FA),
                surfaceContainer = Color(0xFFEDE8F5),
                surfaceContainerHigh = Color(0xFFE3DCED),
                surfaceContainerHighest = Color(0xFFD9D1E5),
                onSurface = Color(0xFF1C1924),
                onSurfaceVariant = Color(0xFF605A70),
                outline = Color(0xFFC4BCD3),
                outlineVariant = Color(0xFFE0DAEB)
            )
        }

        ThemePreset.MIDNIGHT_DUSK -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFFEE89C5),
                onPrimary = Color(0xFF4A0A35),
                primaryContainer = Color(0xFF641D4C),
                onPrimaryContainer = Color(0xFFFFD8EC),
                secondary = Color(0xFF9EB4FF),
                onSecondary = Color(0xFF122359),
                secondaryContainer = Color(0xFF293A70),
                onSecondaryContainer = Color(0xFFDCE3FF),
                tertiary = Color(0xFF8BD8DF),
                onTertiary = Color(0xFF00363B),
                tertiaryContainer = Color(0xFF154A50),
                onTertiaryContainer = Color(0xFFBEF3F8),
                background = Color(0xFF141118),
                surface = Color(0xFF1B1721),
                surfaceContainerLowest = Color(0xFF0E0B12),
                surfaceContainerLow = Color(0xFF19151F),
                surfaceContainer = Color(0xFF211C29),
                surfaceContainerHigh = Color(0xFF2B2534),
                surfaceContainerHighest = Color(0xFF352F40),
                onSurface = Color(0xFFF3ECF5),
                onSurfaceVariant = Color(0xFFB5A9BE),
                outline = Color(0xFF493E52),
                outlineVariant = Color(0xFF302837)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF9F2D76),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFD8EC),
                onPrimaryContainer = Color(0xFF3D002A),
                secondary = Color(0xFF465A9F),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFDCE2FF),
                onSecondaryContainer = Color(0xFF0A1B54),
                tertiary = Color(0xFF006972),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFB6F0F6),
                onTertiaryContainer = Color(0xFF001F23),
                background = Color(0xFFFCF8FB),
                surface = Color(0xFFFFFEFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF7F1F6),
                surfaceContainer = Color(0xFFF0E8EE),
                surfaceContainerHigh = Color(0xFFE7DCE5),
                surfaceContainerHighest = Color(0xFFDDD0DB),
                onSurface = Color(0xFF1F1921),
                onSurfaceVariant = Color(0xFF66586A),
                outline = Color(0xFFCABBC9),
                outlineVariant = Color(0xFFE4D8E3)
            )
        }

        ThemePreset.GREEN_APPLE -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFF7ADB9E),
                onPrimary = Color(0xFF00391D),
                primaryContainer = Color(0xFF0E512E),
                onPrimaryContainer = Color(0xFFA8F5C3),
                secondary = Color(0xFF81D2D8),
                onSecondary = Color(0xFF00363A),
                secondaryContainer = Color(0xFF164A4E),
                onSecondaryContainer = Color(0xFFB6EEF2),
                tertiary = Color(0xFFA7D48C),
                onTertiary = Color(0xFF163806),
                tertiaryContainer = Color(0xFF2B4E19),
                onTertiaryContainer = Color(0xFFC8F1AE),
                background = Color(0xFF0F1612),
                surface = Color(0xFF141E18),
                surfaceContainerLowest = Color(0xFF0A100D),
                surfaceContainerLow = Color(0xFF131C17),
                surfaceContainer = Color(0xFF1A251F),
                surfaceContainerHigh = Color(0xFF223028),
                surfaceContainerHighest = Color(0xFF2B3B32),
                onSurface = Color(0xFFE7F2EC),
                onSurfaceVariant = Color(0xFF99B0A2),
                outline = Color(0xFF374C40),
                outlineVariant = Color(0xFF233329)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF187C44),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFB3F3C8),
                onPrimaryContainer = Color(0xFF00210E),
                secondary = Color(0xFF0E6870),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFB6EFF4),
                onSecondaryContainer = Color(0xFF001F23),
                tertiary = Color(0xFF476926),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFC8F0A5),
                onTertiaryContainer = Color(0xFF102000),
                background = Color(0xFFF6FAF7),
                surface = Color(0xFFFCFFFD),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF0F6F2),
                surfaceContainer = Color(0xFFE7EFEA),
                surfaceContainerHigh = Color(0xFFDCE7E0),
                surfaceContainerHighest = Color(0xFFD1DFD6),
                onSurface = Color(0xFF151E19),
                onSurfaceVariant = Color(0xFF516358),
                outline = Color(0xFFB6C8BC),
                outlineVariant = Color(0xFFD7E4DC)
            )
        }

        ThemePreset.LAVENDER -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF361E69),
                primaryContainer = Color(0xFF4D3682),
                onPrimaryContainer = Color(0xFFEADDFF),
                secondary = Color(0xFFA0C9FF),
                onSecondary = Color(0xFF08305E),
                secondaryContainer = Color(0xFF234778),
                onSecondaryContainer = Color(0xFFD3E4FF),
                tertiary = Color(0xFFF0B7D6),
                onTertiary = Color(0xFF4B1E3B),
                tertiaryContainer = Color(0xFF643352),
                onTertiaryContainer = Color(0xFFFFD8EC),
                background = Color(0xFF14111D),
                surface = Color(0xFF1B1726),
                surfaceContainerLowest = Color(0xFF0E0C15),
                surfaceContainerLow = Color(0xFF191524),
                surfaceContainer = Color(0xFF211C2E),
                surfaceContainerHigh = Color(0xFF2B253B),
                surfaceContainerHighest = Color(0xFF352F48),
                onSurface = Color(0xFFEFEBF8),
                onSurfaceVariant = Color(0xFFB1A8C5),
                outline = Color(0xFF463E5B),
                outlineVariant = Color(0xFF2F283F)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF6B4BA8),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFEADDFF),
                onPrimaryContainer = Color(0xFF230956),
                secondary = Color(0xFF2D5D9B),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFD4E3FF),
                onSecondaryContainer = Color(0xFF001B3D),
                tertiary = Color(0xFF8C4A70),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFD8EB),
                onTertiaryContainer = Color(0xFF390827),
                background = Color(0xFFF9F7FC),
                surface = Color(0xFFFFFEFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF3F0FA),
                surfaceContainer = Color(0xFFECE7F6),
                surfaceContainerHigh = Color(0xFFE2DBEF),
                surfaceContainerHighest = Color(0xFFD8CFE8),
                onSurface = Color(0xFF1B1824),
                onSurfaceVariant = Color(0xFF5D5670),
                outline = Color(0xFFC2BAD4),
                outlineVariant = Color(0xFFDFD8EB)
            )
        }

        ThemePreset.MONOCHROME -> if (darkTheme) {
            ThemePaletteTokens(
                primary = Color(0xFFDDE1EB),
                onPrimary = Color(0xFF14161A),
                primaryContainer = Color(0xFF30343D),
                onPrimaryContainer = Color(0xFFF3F5FA),
                secondary = Color(0xFFB4BAC8),
                onSecondary = Color(0xFF17191E),
                secondaryContainer = Color(0xFF282B33),
                onSecondaryContainer = Color(0xFFE2E6F0),
                tertiary = Color(0xFF9EA5B5),
                onTertiary = Color(0xFF14161A),
                tertiaryContainer = Color(0xFF252830),
                onTertiaryContainer = Color(0xFFDCE0EA),
                background = Color(0xFF101114),
                surface = Color(0xFF16181D),
                surfaceContainerLowest = Color(0xFF0B0C0E),
                surfaceContainerLow = Color(0xFF14161A),
                surfaceContainer = Color(0xFF1D2026),
                surfaceContainerHigh = Color(0xFF262A32),
                surfaceContainerHighest = Color(0xFF313640),
                onSurface = Color(0xFFF2F3F7),
                onSurfaceVariant = Color(0xFFA2A7B3),
                outline = Color(0xFF3E434E),
                outlineVariant = Color(0xFF282C34)
            )
        } else {
            ThemePaletteTokens(
                primary = Color(0xFF242730),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE1E4EC),
                onPrimaryContainer = Color(0xFF111318),
                secondary = Color(0xFF4E5463),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE6E9F0),
                onSecondaryContainer = Color(0xFF181B22),
                tertiary = Color(0xFF606675),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFEAECF2),
                onTertiaryContainer = Color(0xFF1D2028),
                background = Color(0xFFF8F8FA),
                surface = Color(0xFFFFFFFF),
                surfaceContainerLowest = Color(0xFFFFFFFF),
                surfaceContainerLow = Color(0xFFF3F4F6),
                surfaceContainer = Color(0xFFECEEF1),
                surfaceContainerHigh = Color(0xFFE2E4E9),
                surfaceContainerHighest = Color(0xFFD8DBE2),
                onSurface = Color(0xFF14161B),
                onSurfaceVariant = Color(0xFF5B606E),
                outline = Color(0xFFC0C4CE),
                outlineVariant = Color(0xFFDEE0E7)
            )
        }
    }

    return if (darkTheme && oledPureBlack) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF09090D),
            surfaceContainer = Color(0xFF111117),
            surfaceContainerHigh = Color(0xFF1A1A22),
            surfaceContainerHighest = Color(0xFF23232D),
            outlineVariant = Color(0xFF22222C)
        )
    } else {
        base
    }
}

