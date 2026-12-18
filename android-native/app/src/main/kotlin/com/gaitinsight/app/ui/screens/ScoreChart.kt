package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaitinsight.app.data.SessionRecord
import com.gaitinsight.app.ui.color

/** Form score over time (0 to 100), each point coloured by that day's readiness. */
@Composable
fun ScoreChart(records: List<SessionRecord>, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val description = "Form score trend: " + records.joinToString { "${it.summary.formScore}" }
    Canvas(modifier.semantics { contentDescription = description }) {
        val pad = 8.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        for (level in listOf(0, 50, 100)) {
            val y = pad + h * (1 - level / 100f)
            drawLine(grid, Offset(pad, y), Offset(pad + w, y), strokeWidth = 1.dp.toPx())
        }
        if (records.isEmpty()) return@Canvas
        val step = if (records.size > 1) w / (records.size - 1) else 0f
        val points = records.mapIndexed { i, r ->
            Offset(pad + i * step, pad + h * (1 - r.summary.formScore / 100f))
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
        points.zip(records).forEach { (p, r) -> drawCircle(r.readiness.color(), radius = 5.dp.toPx(), center = p) }
    }
}
