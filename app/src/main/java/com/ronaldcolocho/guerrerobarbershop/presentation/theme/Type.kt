@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.ronaldcolocho.guerrerobarbershop.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ronaldcolocho.guerrerobarbershop.R

val Fraunces = FontFamily(
    Font(R.font.fraunces, FontWeight.Normal),
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_italic, FontWeight.Normal, FontStyle.Italic)
)

private val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
)

val BrandWordmark = TextStyle(fontFamily = Fraunces, fontSize = 22.sp, letterSpacing = 0.32.em)
val BrandSubtitle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 10.sp, letterSpacing = 0.34.em)
val HeroTitle = TextStyle(fontFamily = Fraunces, fontSize = 38.sp, lineHeight = 1.12.em)
val SectionLabel = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.2.em)
val PriceStyle = TextStyle(fontFamily = Fraunces, fontSize = 22.sp)
val TabLabel = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.04.em)

private val defaults = Typography()
val Typography = Typography(
    displayLarge = defaults.displayLarge.copy(fontFamily = Fraunces),
    displayMedium = defaults.displayMedium.copy(fontFamily = Fraunces),
    displaySmall = HeroTitle.copy(lineHeight = 42.56.sp),
    headlineLarge = TextStyle(fontFamily = Fraunces, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = defaults.headlineMedium.copy(fontFamily = Fraunces),
    headlineSmall = defaults.headlineSmall.copy(fontFamily = Fraunces),
    titleLarge = TextStyle(fontFamily = Fraunces, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = defaults.titleMedium.copy(fontFamily = Inter),
    titleSmall = defaults.titleSmall.copy(fontFamily = Inter),
    bodyLarge = defaults.bodyLarge.copy(fontFamily = Inter),
    bodyMedium = defaults.bodyMedium.copy(fontFamily = Inter),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.5.sp),
    labelLarge = defaults.labelLarge.copy(fontFamily = Inter, letterSpacing = 0.56.sp),
    labelMedium = defaults.labelMedium.copy(fontFamily = Inter),
    labelSmall = TabLabel.copy(letterSpacing = 0.44.sp)
)
