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
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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

/** Named density-independent spacing. Styles may change shapes, not touch size. */
object MojiSpace {
    val page = DesignTokens.HORIZONTAL_MARGIN_DP.dp
    val card = DesignTokens.CARD_INSET_DP.dp
    val group = DesignTokens.GROUP_DP.dp
    val item = DesignTokens.ITEM_DP.dp
    val tight = DesignTokens.TIGHT_DP.dp
    val touch = DesignTokens.TOUCH_DP.dp
}

@Immutable
class MojiType internal constructor(style: Int, theme: Int) {
    internal val titleWeight = FontWeight(DesignTokens.titleWeight(style, theme))
    internal val sectionWeight = FontWeight(DesignTokens.sectionWeight(style, theme))
    val pageTitle = TextStyle(fontSize = DesignTokens.PAGE_TITLE_SP.sp, lineHeight = 38.sp,
        fontWeight = titleWeight, fontFamily = if (style == DesignTokens.IVORY) FontFamily.Serif else FontFamily.SansSerif)
    val sectionTitle = TextStyle(fontSize = DesignTokens.SECTION_TITLE_SP.sp, lineHeight = 24.sp, fontWeight = sectionWeight)
    val rowTitle = TextStyle(fontSize = DesignTokens.ROW_TITLE_SP.sp, lineHeight = 22.sp, fontWeight = sectionWeight)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val caption = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val metric = TextStyle(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = titleWeight, fontFeatureSettings = "tnum")
}

private data class MojiDesign(val appearance: MojiAppearance, val colors: MojiColors, val type: MojiType)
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
    val space = MojiSpace
    val type: MojiType @Composable get() = LocalMojiDesign.current.type
    val titleWeight: FontWeight @Composable get() = type.titleWeight
    val sectionWeight: FontWeight @Composable get() = type.sectionWeight
    val subtleSelection: Color @Composable get() = colors.tint
    val tertiary: Color @Composable get() = if (onyx) Color(DesignTokens.tertiary(if (isDark) 0 else 1)) else colors.muted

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
        fun token(role: Int) = Color(DesignTokens.palette(safeStyle, safeTheme, role))
        MojiDesign(
            MojiAppearance(safeStyle, safeTheme),
            MojiColors(
                background = token(DesignTokens.PAGE), surface = token(DesignTokens.SHEET),
                raised = token(DesignTokens.KEY), foreground = token(DesignTokens.INK),
                muted = token(DesignTokens.MUTED), accent = token(DesignTokens.ACCENT),
                action = token(DesignTokens.ACTION), onAction = token(DesignTokens.ON_ACTION),
                line = Color(DesignTokens.lineFor(safeStyle, safeTheme)),
                tint = Color(DesignTokens.tint(safeStyle, safeTheme)),
                success = Color(DesignTokens.success(safeStyle, safeTheme)),
                warning = Color(DesignTokens.warning(safeStyle, safeTheme)),
                danger = Color(DesignTokens.danger(safeStyle, safeTheme)),
            ),
            MojiType(safeStyle, safeTheme),
        )
    }
    val c = design.colors
    // Material also uses primary as text on surfaces. Branded solid actions explicitly
    // use action/onAction; generic Material text buttons must use the readable accent.
    val scheme = remember(design) {
        val base = if (safeTheme == 0) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = c.accent, onPrimary = c.background,
            primaryContainer = c.tint, onPrimaryContainer = c.foreground,
            secondary = c.accent, onSecondary = c.background,
            secondaryContainer = c.tint, onSecondaryContainer = c.foreground,
            tertiary = c.accent, onTertiary = c.background,
            tertiaryContainer = c.tint, onTertiaryContainer = c.foreground,
            background = c.background, onBackground = c.foreground,
            surface = c.surface, onSurface = c.foreground,
            surfaceVariant = c.raised, onSurfaceVariant = c.muted,
            surfaceContainerLowest = c.background, surfaceContainerLow = c.surface,
            surfaceContainer = c.surface, surfaceContainerHigh = c.raised,
            surfaceContainerHighest = c.raised, surfaceDim = if (safeTheme == 0) c.background else c.raised,
            surfaceBright = if (safeTheme == 0) c.raised else c.surface, surfaceTint = Color.Transparent,
            outline = c.muted, outlineVariant = c.line,
            inverseSurface = c.foreground, inverseOnSurface = c.background, inversePrimary = c.background,
            error = c.danger, onError = c.background, errorContainer = c.raised, onErrorContainer = c.danger,
            scrim = Color.Black,
        )
    }
    val typography = remember(design) {
        val type = design.type
        Typography(headlineLarge = type.pageTitle, titleLarge = type.sectionTitle,
            titleMedium = type.rowTitle, bodyMedium = type.body, bodySmall = type.caption,
            labelLarge = type.body.copy(fontWeight = FontWeight.SemiBold), labelMedium = type.caption)
    }
    fun shape(radius: Int): RoundedCornerShape = RoundedCornerShape(
        Ui.cornerRadius(safeStyle, radius).dp
    )
    val shapes = remember(safeStyle) { Shapes(
        extraSmall = shape(4), small = shape(8), medium = shape(12),
        large = shape(16), extraLarge = shape(28),
    ) }
    CompositionLocalProvider(LocalMojiDesign provides design) {
        if (safeStyle == 2 || safeStyle >= DesignTokens.ONYX) CompositionLocalProvider(LocalIndication provides ApplePressIndication, LocalRippleConfiguration provides null) {
            MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography, content = content)
        } else MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography, content = content)
    }
}
