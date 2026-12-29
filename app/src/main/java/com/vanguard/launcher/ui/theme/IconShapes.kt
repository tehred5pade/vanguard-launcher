package com.vanguard.launcher.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import com.vanguard.launcher.data.model.IconShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

object IconShapes {

    private val SquircleShape: Shape = GenericShape { size, _ ->
        val cx = size.width / 2f
        val cy = size.height / 2f
        val rx = size.width / 2f
        val ry = size.height / 2f
        val n = 4.2
        val steps = 64
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val ct = cos(theta)
            val st = sin(theta)
            val x = cx + (rx * sign(ct) * abs(ct).pow(2.0 / n)).toFloat()
            val y = cy + (ry * sign(st) * abs(st).pow(2.0 / n)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private val TeardropShape: Shape = RoundedCornerShape(
        topStartPercent = 50,
        topEndPercent = 50,
        bottomStartPercent = 50,
        bottomEndPercent = 14
    )

    private val PebbleShape: Shape = RoundedCornerShape(
        topStartPercent = 44,
        topEndPercent = 36,
        bottomStartPercent = 36,
        bottomEndPercent = 48
    )

    private val RoundedSquareShape: Shape = RoundedCornerShape(percent = 24)

    fun toComposeShape(shape: IconShape): Shape = when (shape) {
        IconShape.SYSTEM -> CircleShape
        IconShape.CIRCLE -> CircleShape
        IconShape.SQUIRCLE -> SquircleShape
        IconShape.ROUNDED_SQUARE -> RoundedSquareShape
        IconShape.TEARDROP -> TeardropShape
        IconShape.PEBBLE -> PebbleShape
    }
}
