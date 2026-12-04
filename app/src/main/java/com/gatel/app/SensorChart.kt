package com.gatel.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gatel.app.models.SensorSnapshot
import com.gatel.app.models.SensorSnapshot.Type

object SensorChart {
    class Feed {
        internal var points by mutableStateOf(emptyList<SensorSnapshot>())
        internal var range by mutableStateOf(0f)
        fun update(samples: List<SensorSnapshot>, maximumRange: Float) {
            points = samples.toList()
            range = maximumRange
        }
    }

    @JvmStatic
    fun create(context: Context, type: Type, feed: Feed): ComposeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        val surface = Color(context.getColor(R.color.surface))
        val grid = Color(context.getColor(R.color.line))
        val trace = Color(context.getColor(R.color.ink))
        setContent {
            val samples = feed.points.filter { it.usable() }
            if (samples.isEmpty()) {
                Text("Belum ada sampel untuk grafik", color = trace,
                    modifier = Modifier.fillMaxSize().background(surface).padding(16.dp))
            } else {
                val range = feed.range
                val values = samples.map {
                    if (type == Type.PROXIMITY && range > 0f) {
                        if (it.scalar() < range) 1.0 else 0.0
                    } else it.scalar()
                }
                val low = if (type == Type.PROXIMITY) 0.0 else values.min()
                val high = if (type == Type.PROXIMITY) 1.0 else values.max()
                val span = (samples.last().elapsedNanos() - samples.first().elapsedNanos()).coerceAtLeast(1)
                Canvas(Modifier.fillMaxSize().background(surface,RoundedCornerShape(16.dp)).padding(16.dp)
                    .semantics { contentDescription = "Grafik riwayat ${samples.last().source()}, ${samples.size} sampel" }) {
                    for (i in 1..3) {
                        val y = size.height * i / 4
                        drawLine(grid,Offset(0f,y),Offset(size.width,y),1.dp.toPx())
                    }
                    var previous: Offset? = null
                    for ((index, sample) in samples.withIndex()) {
                        val width = if (samples.size == 1) size.width / 2 else
                            size.width * ((sample.elapsedNanos()-samples.first().elapsedNanos()).toDouble()/span).toFloat()
                        val height = if (high == low) size.height / 2 else
                            size.height * (0.9f - 0.8f * ((values[index]-low)/(high-low)).toFloat())
                        val next = Offset(width,height)
                        val before = previous
                        if (before!=null && sample.segment()==samples[index-1].segment() &&
                            sample.elapsedNanos()-samples[index-1].elapsedNanos()<5_000_000_000L) {
                            if (type == Type.PROXIMITY) {
                                val elbow = Offset(next.x,before.y)
                                drawLine(trace,before,elbow,2.dp.toPx())
                                drawLine(trace,elbow,next,2.dp.toPx())
                            } else drawLine(trace,before,next,2.dp.toPx())
                        } else drawCircle(trace,3.dp.toPx(),next)
                        previous = next
                    }
                }
            }
        }
    }
}