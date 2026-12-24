package com.glyph3a.aod.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glyph3a.aod.glyph.Phone3aGlyphLayout
import com.glyph3a.aod.ui.theme.NothingBlack
import com.glyph3a.aod.ui.theme.NothingMuted
import com.glyph3a.aod.ui.theme.NothingRed
import com.glyph3a.aod.ui.theme.NothingWhite
import kotlinx.coroutines.delay

@Composable
fun SplashOverlay(
    visible: Boolean,
    developerName: String,
    onFinished: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        for (tick in 1..20) {
            step = tick
            delay(58L)
        }
        delay(220L)
        onFinished()
    }

    val intensities = remember(step) {
        val litRatio = (step / 18f).coerceIn(0f, 1f)
        List(Phone3aGlyphLayout.TOTAL_LEDS) { idx ->
            val threshold = idx / Phone3aGlyphLayout.TOTAL_LEDS.toFloat()
            if (litRatio >= threshold) 1f else 0.08f
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(260))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NothingBlack)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onFinished() }
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Phone3aGlyphVisualizer(
                    intensities = intensities,
                    size = 190.dp
                )
                Spacer(modifier = Modifier.height(26.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(NothingRed)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "GLYPHPULSE 3A",
                        color = NothingWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.4.sp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "NOTHING PHONE (3A) • GLYPH & AMOLED AOD",
                    color = NothingMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.4.sp,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "DEVELOPED BY",
                    color = NothingMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.8.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = developerName.uppercase(),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.2.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
