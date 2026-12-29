package com.gbz.pocketscan.ui.components

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

fun Modifier.statusBarsPaddingCompat(): Modifier = statusBarsPadding()
fun Modifier.graphicsScale(scale: Float): Modifier = graphicsLayer { scaleX = scale; scaleY = scale }
