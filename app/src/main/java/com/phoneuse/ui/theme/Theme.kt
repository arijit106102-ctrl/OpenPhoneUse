package com.phoneuse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.phoneuse.app.ThemeMode

/** Design tokens for the light and dark themes. */
@Immutable
data class PuColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val line: Color,
    val lineSoft: Color,
    val inputBorder: Color,
    val text: Color,
    val textSub: Color,
    /** Secondary body text (step lines, card bodies). */
    val text2: Color,
    val bubble: Color,
    /** The user's own words in the conversation. */
    val userBubble: Color,
    val onUserBubble: Color,
    /** What the agent says, on [bg]. */
    val agentBubble: Color,
    /** Fill of primary buttons, send/stop and switches: the text colour. */
    val primary: Color,
    val onPrimary: Color,
    /**
     * Highlights (selected states, links, the agent's orb). The app is black and white: these are the text colour,
     * the neutral grey fill and the input line, never a hue.
     */
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerBorder: Color,
    val money: Color,
    val moneySoft: Color,
    val moneyBorder: Color,
    val secure: Color,
    val secureSoft: Color,
    val secureBorder: Color,
    val success: Color,
    val successSoft: Color,
    /** Sunken boxes inside cards (file lists, quoted content). */
    val sunken: Color,
    val chip: Color,
    val segmentBg: Color,
    val segmentOn: Color,
    val switchOff: Color,
    val radioOff: Color,
    val scrim: Color,
    val glow: Color,
    val agentDot: Color,
    val liveBg: Color,
    val liveBorder: Color,
    val liveText: Color,
    /** Memory: used-memory chips, the "기억했어요" line. */
    val memory: Color,
    val memorySoft: Color,
    val memoryText: Color,
    /** Background of a memory the app is not sure about ("맞나요?"). */
    val guessBg: Color,
    /** The soft light behind the agent on the home and voice screens: cool above, warm below. */
    val skyTop: Color,
    val skyMid: Color,
    /** AURA ambient glow pair (cyan + indigo) used for active borders, focus highlights, and orb accents. */
    val glowCyan: Color,
    val glowIndigo: Color,
)

val LightPu = PuColors(
    dark = false,
    bg = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    line = Color(0xFFE2E8F0),
    lineSoft = Color(0xFFEDF2F7),
    inputBorder = Color(0xFFCBD5E1),
    text = Color(0xFF0F172A),
    textSub = Color(0xFF64748B),
    text2 = Color(0xFF334155),
    bubble = Color(0xFFF1F5F9),
    userBubble = Color(0xFF4F46E5),
    onUserBubble = Color(0xFFFFFFFF),
    agentBubble = Color(0xFFFFFFFF),
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF0891B2),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF0E7490),
    accentSoft = Color(0xFFECFEFF),
    accentBorder = Color(0xFFA5F3FC),
    danger = Color(0xFFD6292F),
    dangerSoft = Color(0xFFFDECEC),
    dangerBorder = Color(0xFFF6CDCE),
    money = Color(0xFF0B7350),
    moneySoft = Color(0xFFE2F4EC),
    moneyBorder = Color(0xFFBFE4D3),
    secure = Color(0xFF4338CA),
    secureSoft = Color(0xFFEEF2FF),
    secureBorder = Color(0xFFC7D2FE),
    success = Color(0xFF0B8457),
    successSoft = Color(0xFFE2F4EC),
    sunken = Color(0xFFF1F5F9),
    chip = Color(0xFFEEF2FF),
    segmentBg = Color(0xFFE2E8F0),
    segmentOn = Color(0xFFFFFFFF),
    switchOff = Color(0xFFCBD5E1),
    radioOff = Color(0xFF94A3B8),
    scrim = Color(0x700B1120),
    glow = Color(0xFF06B6D4),
    agentDot = Color(0xFF06B6D4),
    liveBg = Color(0xFFECFEFF),
    liveBorder = Color(0xFF67E8F9),
    liveText = Color(0xFF0E7490),
    memory = Color(0xFFA34617),
    memorySoft = Color(0xFFFFF1E7),
    memoryText = Color(0xFF4A3428),
    guessBg = Color(0xFFFFF6E3),
    skyTop = Color(0xFFECFEFF),
    skyMid = Color(0xFFEEF2FF),
    glowCyan = Color(0xFF06B6D4),
    glowIndigo = Color(0xFF4F46E5),
)

val DarkPu = PuColors(
    dark = true,
    bg = Color(0xFF000000),
    surface = Color(0xFF000000),
    line = Color(0xFF1A1A22),
    lineSoft = Color(0xFF121218),
    inputBorder = Color(0xFF272730),
    text = Color(0xFFF4F4F6),
    textSub = Color(0xFF94A3B8),
    text2 = Color(0xFFCBD5E1),
    bubble = Color(0xFF0E0E12),
    userBubble = Color(0xFF4F46E5),
    onUserBubble = Color(0xFFFFFFFF),
    agentBubble = Color(0xFF0A0A0E),
    primary = Color(0xFF6366F1),
    onPrimary = Color(0xFFFFFFFF),
    accent = Color(0xFF22D3EE),
    onAccent = Color(0xFF06202A),
    accentText = Color(0xFF22D3EE),
    accentSoft = Color(0xFF0A1F29),
    accentBorder = Color(0xFF164E63),
    danger = Color(0xFFFF8A86),
    dangerSoft = Color(0xFF2E1214),
    dangerBorder = Color(0xFF5E2A2D),
    money = Color(0xFF5FD3A5),
    moneySoft = Color(0xFF0B241E),
    moneyBorder = Color(0xFF1F4F42),
    secure = Color(0xFFA5B4FC),
    secureSoft = Color(0xFF161336),
    secureBorder = Color(0xFF3730A3),
    success = Color(0xFF4FD1A0),
    successSoft = Color(0xFF0B241E),
    sunken = Color(0xFF07070A),
    chip = Color(0xFF111116),
    segmentBg = Color(0xFF0C0C10),
    segmentOn = Color(0xFF1E1E28),
    switchOff = Color(0xFF2B2B36),
    radioOff = Color(0xFF64748B),
    scrim = Color(0xCC000000),
    glow = Color(0xFF22D3EE),
    agentDot = Color(0xFF22D3EE),
    liveBg = Color(0xFF0A1F29),
    liveBorder = Color(0xFF155E75),
    liveText = Color(0xFF67E8F9),
    memory = Color(0xFFFFB58A),
    memorySoft = Color(0xFF261811),
    memoryText = Color(0xFFF3DDD0),
    guessBg = Color(0xFF211C0E),
    skyTop = Color(0xFF000000),
    skyMid = Color(0xFF000000),
    glowCyan = Color(0xFF22D3EE),
    glowIndigo = Color(0xFF818CF8),
)

/** Live accent preset shared across in-app Compose UI and Accessibility overlays. */
object AccentRuntime {
    private val _flow = kotlinx.coroutines.flow.MutableStateFlow(com.phoneuse.app.AccentPreset.CYAN_INDIGO)
    val flow: kotlinx.coroutines.flow.StateFlow<com.phoneuse.app.AccentPreset> = _flow

    var current: com.phoneuse.app.AccentPreset
        get() = _flow.value
        set(value) { _flow.value = value }
}

/** Live preference for rendering with the device's default system font family. */
object AppearanceRuntime {
    private val _useSystemFont = kotlinx.coroutines.flow.MutableStateFlow(false)
    val useSystemFontFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = _useSystemFont
    var useSystemFont: Boolean
        get() = _useSystemFont.value
        set(value) { _useSystemFont.value = value }

    private val _liquidGlassDock = kotlinx.coroutines.flow.MutableStateFlow(true)
    val liquidGlassDockFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = _liquidGlassDock
    var liquidGlassDock: Boolean
        get() = _liquidGlassDock.value
        set(value) { _liquidGlassDock.value = value }
}

/** Glow gradient stops for the overlay border and floating Buddy ring. */
fun com.phoneuse.app.AccentPreset.glowGradient(): List<Color> = when (this) {
    com.phoneuse.app.AccentPreset.CYAN_INDIGO -> listOf(
        Color(0xFF22D3EE), Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFF818CF8), Color(0xFF22D3EE),
    )
    com.phoneuse.app.AccentPreset.EMERALD_TEAL -> listOf(
        Color(0xFF10B981), Color(0xFF34D399), Color(0xFF14B8A6), Color(0xFF2DD4BF), Color(0xFF10B981),
    )
    com.phoneuse.app.AccentPreset.CRIMSON_AMBER -> listOf(
        Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFF59E0B), Color(0xFFFBBF24), Color(0xFFEF4444),
    )
    com.phoneuse.app.AccentPreset.VIOLET_MAGENTA -> listOf(
        Color(0xFF8B5CF6), Color(0xFFA78BFA), Color(0xFFEC4899), Color(0xFFF472B6), Color(0xFF8B5CF6),
    )
}

/** Soft inner ring color matching [AccentPreset]. */
fun com.phoneuse.app.AccentPreset.glowSoft(): Color = when (this) {
    com.phoneuse.app.AccentPreset.CYAN_INDIGO -> Color(0xFF38BDF8)
    com.phoneuse.app.AccentPreset.EMERALD_TEAL -> Color(0xFF14B8A6)
    com.phoneuse.app.AccentPreset.CRIMSON_AMBER -> Color(0xFFF59E0B)
    com.phoneuse.app.AccentPreset.VIOLET_MAGENTA -> Color(0xFFC026D3)
}

/** Applies [preset] accents onto a light or AMOLED-dark [PuColors] palette. */
fun PuColors.withAccent(preset: com.phoneuse.app.AccentPreset): PuColors = when (preset) {
    com.phoneuse.app.AccentPreset.CYAN_INDIGO -> this
    com.phoneuse.app.AccentPreset.EMERALD_TEAL -> if (dark) copy(
        userBubble = Color(0xFF059669),
        primary = Color(0xFF10B981),
        accent = Color(0xFF2DD4BF),
        onAccent = Color(0xFF042F2E),
        accentText = Color(0xFF2DD4BF),
        accentSoft = Color(0xFF042F2E),
        accentBorder = Color(0xFF0F766E),
        glow = Color(0xFF10B981),
        agentDot = Color(0xFF2DD4BF),
        liveBg = Color(0xFF042F2E),
        liveBorder = Color(0xFF0D9488),
        liveText = Color(0xFF5EEAD4),
        glowCyan = Color(0xFF2DD4BF),
        glowIndigo = Color(0xFF10B981),
    ) else copy(
        userBubble = Color(0xFF059669),
        primary = Color(0xFF059669),
        accent = Color(0xFF0D9488),
        accentText = Color(0xFF0F766E),
        accentSoft = Color(0xFFECFDF5),
        accentBorder = Color(0xFF99F6E4),
        glow = Color(0xFF10B981),
        agentDot = Color(0xFF10B981),
        liveBg = Color(0xFFF0FDFA),
        liveBorder = Color(0xFF5EEAD4),
        liveText = Color(0xFF0F766E),
        skyTop = Color(0xFFECFDF5),
        skyMid = Color(0xFFF0FDFA),
        glowCyan = Color(0xFF14B8A6),
        glowIndigo = Color(0xFF059669),
    )
    com.phoneuse.app.AccentPreset.CRIMSON_AMBER -> if (dark) copy(
        userBubble = Color(0xFFDC2626),
        primary = Color(0xFFEF4444),
        accent = Color(0xFFFBBF24),
        onAccent = Color(0xFF2B1800),
        accentText = Color(0xFFFBBF24),
        accentSoft = Color(0xFF291803),
        accentBorder = Color(0xFF92400E),
        glow = Color(0xFFF59E0B),
        agentDot = Color(0xFFFBBF24),
        liveBg = Color(0xFF29140A),
        liveBorder = Color(0xFFB45309),
        liveText = Color(0xFFFCD34D),
        glowCyan = Color(0xFFFBBF24),
        glowIndigo = Color(0xFFEF4444),
    ) else copy(
        userBubble = Color(0xFFDC2626),
        primary = Color(0xFFDC2626),
        accent = Color(0xFFD97706),
        accentText = Color(0xFFB45309),
        accentSoft = Color(0xFFFFFBEB),
        accentBorder = Color(0xFFFCD34D),
        glow = Color(0xFFF59E0B),
        agentDot = Color(0xFFEF4444),
        liveBg = Color(0xFFFFF7ED),
        liveBorder = Color(0xFFFDBA74),
        liveText = Color(0xFFB45309),
        skyTop = Color(0xFFFFFBEB),
        skyMid = Color(0xFFFEF2F2),
        glowCyan = Color(0xFFF59E0B),
        glowIndigo = Color(0xFFDC2626),
    )
    com.phoneuse.app.AccentPreset.VIOLET_MAGENTA -> if (dark) copy(
        userBubble = Color(0xFF7C3AED),
        primary = Color(0xFF8B5CF6),
        accent = Color(0xFFF472B6),
        onAccent = Color(0xFF2E0219),
        accentText = Color(0xFFF472B6),
        accentSoft = Color(0xFF261133),
        accentBorder = Color(0xFF9D174D),
        glow = Color(0xFFEC4899),
        agentDot = Color(0xFFF472B6),
        liveBg = Color(0xFF241033),
        liveBorder = Color(0xFFBE185D),
        liveText = Color(0xFFF9A8D4),
        glowCyan = Color(0xFFF472B6),
        glowIndigo = Color(0xFF8B5CF6),
    ) else copy(
        userBubble = Color(0xFF7C3AED),
        primary = Color(0xFF7C3AED),
        accent = Color(0xFFDB2777),
        accentText = Color(0xFF9D174D),
        accentSoft = Color(0xFFFDF2F8),
        accentBorder = Color(0xFFFBCFE8),
        glow = Color(0xFF8B5CF6),
        agentDot = Color(0xFFEC4899),
        liveBg = Color(0xFFF5F3FF),
        liveBorder = Color(0xFFC4B5FD),
        liveText = Color(0xFF6D28D9),
        skyTop = Color(0xFFF5F3FF),
        skyMid = Color(0xFFFDF2F8),
        glowCyan = Color(0xFFEC4899),
        glowIndigo = Color(0xFF7C3AED),
    )
}

val LocalPu = staticCompositionLocalOf { LightPu }

/** Shorthand for the current palette. */
val pu: PuColors
    @Composable get() = LocalPu.current

/** The phone's own sans-serif: it has the Hangul and Arabic of the device and shows at once, offline too. */
val PuSans: FontFamily = FontFamily.SansSerif

/** Code, file paths and sign-in codes. */
val PuMono: FontFamily = FontFamily.Monospace

/** Times, distances and counts: the text face with figures of one width. */
val MonoStyle = TextStyle(fontFamily = PuSans, fontFeatureSettings = "tnum")

private val BaseText = TextStyle(fontFamily = PuSans, fontSize = 15.sp, lineHeight = 23.sp, letterSpacing = (-0.1).sp)

private val PuTypography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = PuSans),
        displayMedium = t.displayMedium.copy(fontFamily = PuSans),
        displaySmall = t.displaySmall.copy(fontFamily = PuSans),
        headlineLarge = t.headlineLarge.copy(fontFamily = PuSans),
        headlineMedium = t.headlineMedium.copy(fontFamily = PuSans),
        headlineSmall = t.headlineSmall.copy(fontFamily = PuSans),
        titleLarge = t.titleLarge.copy(fontFamily = PuSans),
        titleMedium = t.titleMedium.copy(fontFamily = PuSans),
        titleSmall = t.titleSmall.copy(fontFamily = PuSans),
        bodyLarge = BaseText,
        bodyMedium = BaseText,
        bodySmall = t.bodySmall.copy(fontFamily = PuSans),
        labelLarge = t.labelLarge.copy(fontFamily = PuSans),
        labelMedium = t.labelMedium.copy(fontFamily = PuSans),
        labelSmall = t.labelSmall.copy(fontFamily = PuSans),
    )
}

@Composable
fun isDark(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** [fontScale]: Settings "글자 크기", on top of the system font size. */
@Composable
fun PhoneUseTheme(
    dark: Boolean,
    fontScale: Float = 1f,
    useSystemFont: Boolean = AppearanceRuntime.useSystemFontFlow.collectAsState().value,
    content: @Composable () -> Unit,
) {
    val accent by AccentRuntime.flow.collectAsState()
    val c = (if (dark) DarkPu else LightPu).withAccent(accent)
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, onSurfaceVariant = c.textSub, outline = c.inputBorder,
            outlineVariant = c.line, error = c.danger, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface, scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text, onSurfaceVariant = c.textSub, outline = c.inputBorder,
            outlineVariant = c.line, error = c.danger, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface, scrim = Color.Black,
        )
    }
    val typography = if (useSystemFont) Typography() else PuTypography
    val selection = TextSelectionColors(handleColor = c.accent, backgroundColor = c.accent.copy(alpha = 0.22f))
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(
            LocalPu provides c,
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selection,
        ) {
            if (fontScale == 1f) {
                content()
            } else {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * fontScale), content = content)
            }
        }
    }
}
