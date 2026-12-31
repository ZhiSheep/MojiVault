package app.moji.vault

import android.content.SharedPreferences
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Typography

/** The existing UI remains the source of truth for persisted appearance values. */
@Immutable
data class MojiAppearance(val style: Int, val theme: Int)

@Immutable
data class MojiColors(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val foreground: Color,
    val muted: Color,
    val accent: Color,
    val action: Color,
    val onAction: Color,
    val line: Color,
    val tint: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
)

private data class MojiDesign(val appearance: MojiAppearance, val colors: MojiColors)
private val LocalMojiDesign = staticCompositionLocalOf<MojiDesign> {
    error("MojiTheme must wrap this component")
}

/** Observe the same preferences as legacy screens; no secret or user content is saved here. */
@Composable
fun rememberMojiAppearance(): MojiAppearance {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("appearance", 0) }
    var current by remember(context) { mutableStateOf(MojiAppearance(Ui.style(context), Ui.theme(context))) }
    DisposableEffect(prefs, context) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "style" || key == "theme" || key == null) {
                current = MojiAppearance(Ui.style(context), Ui.theme(context))
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        // Close the gap between reading the value and registering the listener.
        current = MojiAppearance(Ui.style(context), Ui.theme(context))
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return current
}

/** Semantic tokens and shape policy shared by Compose screens. */
object MojiTheme {
    val colors: MojiColors @Composable get() = LocalMojiDesign.current.colors
    val style: Int @Composable get() = LocalMojiDesign.current.appearance.style
    val isDark: Boolean @Composable get() = LocalMojiDesign.current.appearance.theme == 0
    val onyx: Boolean @Composable get() = style == DesignTokens.ONYX
    val ivory: Boolean @Composable get() = style == DesignTokens.IVORY
    val coral: Boolean @Composable get() = style == DesignTokens.CORAL
    val designed: Boolean @Composable get() = style >= DesignTokens.ONYX
    val referenceIcons: Boolean @Composable get() = style == 2 || designed
    val workspaceDark: Boolean @Composable get() = style == 3 && isDark
    val titleColor: Color @Composable get() = Color(Ui.titleFor(style, if (isDark) 0 else 1))
    val numberColor: Color @Composable get() = Color(Ui.numberFor(style, if (isDark) 0 else 1))
    val titleWeight: FontWeight @Composable get() = if (onyx) FontWeight.ExtraBold else if (ivory || workspaceDark) FontWeight.SemiBold else FontWeight.Bold
    val sectionWeight: FontWeight @Composable get() = if (onyx) FontWeight.Bold else if (workspaceDark) FontWeight.Medium else FontWeight.SemiBold
    val subtleSelection: Color @Composable get() = if (onyx) Color(DesignTokens.lift(if (isDark) 0 else 1)) else lerp(colors.raised, colors.foreground, .14f)
    val tertiary: Color @Composable get() = if (onyx && isDark) Color(DesignTokens.tertiary(0)) else colors.muted

    /** Mirrors Ui.shape so both rendering paths share the same corner scale. */
    @Composable fun corner(base: Int): Dp =
        Ui.cornerRadius(style, base).dp
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MojiTheme(style: Int, theme: Int, content: @Composable () -> Unit) {
    val safeStyle = style.takeIf { it in Ui.STYLES.indices } ?: DesignTokens.ONYX
    val safeTheme = if (theme == 1 || theme == 3) 1 else 0
    val design = remember(safeStyle, safeTheme) {
        fun token(role: Int) = Ui.palette(safeStyle, safeTheme, role)
        val surface = token(1)
        val foreground = token(3)
        val action = token(6)
        MojiDesign(
            MojiAppearance(safeStyle, safeTheme),
            MojiColors(
                background = Color(token(0)), surface = Color(surface), raised = Color(token(2)),
                foreground = Color(foreground), muted = Color(token(4)), accent = Color(token(5)),
                action = Color(action), onAction = Color(token(7)),
                line = Color(Ui.lineFor(safeStyle, safeTheme)), tint = Color(if (safeStyle == DesignTokens.ONYX) DesignTokens.lift(safeTheme) else Ui.mix(surface, action, .23f)),
                success = if (safeStyle == DesignTokens.ONYX || safeStyle == DesignTokens.IVORY) Color(foreground)
                    else if (safeStyle == DesignTokens.CORAL) Color(if (safeTheme == 0) DesignTokens.CORAL_MINT else 0xff198457.toInt())
                    else Color(if (safeStyle == 3) { if (safeTheme == 0) 0xff52c889 else 0xff237449 } else if (safeTheme == 0) 0xff30d158 else 0xff248a3d),
                warning = if (safeStyle == DesignTokens.ONYX || safeStyle == DesignTokens.IVORY) Color(foreground) else Color(if (safeTheme == 0) 0xffff9f0a else 0xffff9500),
                danger = if (safeStyle == DesignTokens.ONYX || safeStyle == DesignTokens.IVORY) Color(foreground) else Color(if (safeTheme == 0) 0xffff453a else 0xffff3b30),
            ),
        )
    }
    val c = design.colors
    // Material controls use the action/onAction pair, keeping their labels readable.
    val scheme = remember(design) {
        val base = if (safeTheme == 0) darkColorScheme() else lightColorScheme()
        fun contrast(fill: Color) = if (fill.luminance() > .179f) Color.Black else Color.White
        base.copy(
            primary = c.action, onPrimary = c.onAction, background = c.background,
            primaryContainer = c.tint, onPrimaryContainer = c.foreground,
            secondary = c.accent, onSecondary = contrast(c.accent),
            secondaryContainer = c.tint, onSecondaryContainer = c.foreground,
            tertiary = c.accent, onTertiary = contrast(c.accent),
            tertiaryContainer = c.tint, onTertiaryContainer = c.foreground,
            onBackground = c.foreground, surface = c.surface, onSurface = c.foreground,
            surfaceVariant = c.raised, onSurfaceVariant = c.muted, outline = c.line,
            errorContainer = lerp(c.surface, c.danger, .12f), onErrorContainer = c.foreground,
            onError = contrast(c.danger),
            surfaceContainerLowest = c.background, surfaceContainerLow = c.surface,
            surfaceContainer = c.surface, surfaceContainerHigh = c.raised,
            surfaceContainerHighest = c.raised, surfaceTint = Color.Transparent,
            outlineVariant = c.line, inverseSurface = c.foreground, inverseOnSurface = c.background,
            inversePrimary = c.background, error = c.danger)
    }
    fun shape(radius: Int): RoundedCornerShape = RoundedCornerShape(
        Ui.cornerRadius(safeStyle, radius).dp
    )
    val shapes = remember(safeStyle) { Shapes(
        extraSmall = shape(4), small = shape(8), medium = shape(12),
        large = shape(16), extraLarge = shape(28),
    ) }
    CompositionLocalProvider(LocalMojiDesign provides design) {
        val title = MojiTheme.titleWeight
        val section = MojiTheme.sectionWeight
        val typography = remember(title, section) {
            val base = Typography()
            base.copy(
                titleLarge = base.titleLarge.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = title),
                titleMedium = base.titleMedium.copy(fontSize = DesignTokens.SECTION_TITLE_SP.sp,
                    lineHeight = 24.sp, fontWeight = section),
                bodyLarge = base.bodyLarge.copy(fontSize = DesignTokens.ROW_TITLE_SP.sp, lineHeight = 24.sp),
                labelLarge = base.labelLarge.copy(fontWeight = section, letterSpacing = 0.sp)
            )
        }
        if (safeStyle == 2 || safeStyle >= DesignTokens.ONYX) CompositionLocalProvider(LocalIndication provides ApplePressIndication, LocalRippleConfiguration provides null) {
            MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography, content = content)
        } else MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography, content = content)
    }
}
