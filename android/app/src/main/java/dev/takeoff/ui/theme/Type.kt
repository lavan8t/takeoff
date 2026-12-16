package dev.takeoff.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.takeoff.TakeoffApplication

@OptIn(ExperimentalTextApi::class)
internal fun variableFont(
    weight: FontWeight,
    variationSettings: FontVariation.Settings,
): Font = Font(
    path = "fonts/google_sans_flex.ttf",
    assetManager = TakeoffApplication.appContext.assets,
    weight = weight,
    variationSettings = variationSettings,
)

@OptIn(ExperimentalTextApi::class)
internal fun monoVariableFont(
    weight: FontWeight,
    variationSettings: FontVariation.Settings,
): Font = Font(
    path = "fonts/noto_sans_mono.ttf",
    assetManager = TakeoffApplication.appContext.assets,
    weight = weight,
    variationSettings = variationSettings,
)

@OptIn(ExperimentalTextApi::class)
val GoogleSansFlexFont by lazy {
    FontFamily(
        variableFont(FontWeight.Normal, FontVariation.Settings(FontVariation.weight(400))),
        variableFont(FontWeight.Medium, FontVariation.Settings(FontVariation.weight(500))),
        variableFont(FontWeight.SemiBold, FontVariation.Settings(FontVariation.weight(600))),
        variableFont(FontWeight.Bold, FontVariation.Settings(FontVariation.weight(700))),
        variableFont(FontWeight.ExtraBold, FontVariation.Settings(FontVariation.weight(850))),
    )
}

@OptIn(ExperimentalTextApi::class)
val ExpressiveHeroNumberFont by lazy {
    FontFamily(
        variableFont(
            FontWeight.Black,
            FontVariation.Settings(FontVariation.weight(1000), FontVariation.width(140f)),
        ),
    )
}

@OptIn(ExperimentalTextApi::class)
val TakeoffButtonFont by lazy {
    FontFamily(
        variableFont(
            FontWeight.Bold,
            FontVariation.Settings(FontVariation.weight(800), FontVariation.width(115f)),
        ),
    )
}

@OptIn(ExperimentalTextApi::class)
val TakeoffMonospace by lazy {
    FontFamily(
        monoVariableFont(FontWeight.Normal, FontVariation.Settings(FontVariation.weight(400))),
        monoVariableFont(FontWeight.Medium, FontVariation.Settings(FontVariation.weight(500))),
    )
}

val TakeoffDefaultTypography by lazy {
    Typography(
        displayLarge = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = 38.sp,
            letterSpacing = (-0.5).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
        ),
        titleLarge = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = TakeoffButtonFont,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = GoogleSansFlexFont,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        ),
    )
}

@Immutable
data class TakeoffTextStyles(
    val micro: TextStyle = TextStyle(fontFamily = GoogleSansFlexFont, fontSize = 9.sp, lineHeight = 12.sp),
    val caption: TextStyle = TextStyle(fontFamily = GoogleSansFlexFont, fontSize = 10.sp, lineHeight = 14.sp),
    val compact: TextStyle = TextStyle(fontFamily = GoogleSansFlexFont, fontSize = 13.sp, lineHeight = 18.sp),
    val listTitle: TextStyle = TextStyle(fontFamily = GoogleSansFlexFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    val subtitle: TextStyle = TextStyle(fontFamily = GoogleSansFlexFont, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 24.sp),
    val displayXl: TextStyle = TextStyle(fontFamily = ExpressiveHeroNumberFont, fontWeight = FontWeight.Black, fontSize = 36.sp, lineHeight = 42.sp),
    val displayHero: TextStyle = TextStyle(fontFamily = ExpressiveHeroNumberFont, fontWeight = FontWeight.Black, fontSize = 48.sp, lineHeight = 52.sp),
    val mono: TextStyle = TextStyle(fontFamily = TakeoffMonospace, fontSize = 12.sp, lineHeight = 16.sp),
)

val LocalTakeoffTextStyles = staticCompositionLocalOf { TakeoffTextStyles() }
val LocalAppFontFamily = staticCompositionLocalOf { GoogleSansFlexFont }
