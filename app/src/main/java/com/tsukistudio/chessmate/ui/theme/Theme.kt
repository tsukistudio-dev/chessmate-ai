package com.tsukistudio.chessmate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ChessColors {
    val Background = Color(0xFF0B0F0D)
    val Surface = Color(0xFF141A17)
    val SurfaceAlt = Color(0xFF1C2420)
    val Emerald = Color(0xFF34D399)
    val EmeraldDim = Color(0xFF1F7A5A)
    val TextPrimary = Color(0xFFE8F0EB)
    val TextSecondary = Color(0xFF9AB0A6)
    val Warning = Color(0xFFF0B429)
    val Danger = Color(0xFFE5484D)
    val LightSquare = Color(0xFFC3CFB4)
    val DarkSquare = Color(0xFF5F7F5C)
    val WhitePiece = Color(0xFFF8FAF6)
    val BlackPiece = Color(0xFF101413)
    val Highlight = Color(0x6634D399)
    val Target = Color(0x5534D399)
}

private val DarkScheme = darkColorScheme(
    primary = ChessColors.Emerald,
    onPrimary = Color(0xFF04140D),
    primaryContainer = ChessColors.EmeraldDim,
    onPrimaryContainer = ChessColors.TextPrimary,
    secondary = ChessColors.EmeraldDim,
    onSecondary = ChessColors.TextPrimary,
    background = ChessColors.Background,
    onBackground = ChessColors.TextPrimary,
    surface = ChessColors.Surface,
    onSurface = ChessColors.TextPrimary,
    surfaceVariant = ChessColors.SurfaceAlt,
    onSurfaceVariant = ChessColors.TextSecondary,
    error = ChessColors.Danger,
    outline = Color(0xFF2C3A33)
)

private val AppTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.5.sp, lineHeight = 19.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun ChessMateTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, typography = AppTypography, content = content)
}
