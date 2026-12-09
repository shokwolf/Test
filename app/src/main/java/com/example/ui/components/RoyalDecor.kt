package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MetalType
import com.example.ui.theme.CalcAccentPalette
import com.example.ui.theme.LocalCalcPalette

/**
 * French Royal Versailles Damask Lattice Backdrop:
 * Combines sapphire radial spotlights with a refined French fleur-de-lis & diamond trellis motif.
 */
fun Modifier.royalLatticeBackground(palette: CalcAccentPalette): Modifier = this.drawBehind {
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(palette.accent.copy(alpha = 0.25f), Color.Transparent),
      center = Offset(size.width * 0.5f, 0f),
      radius = size.width * 0.96f,
    ),
  )
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(palette.accentHighlight.copy(alpha = 0.12f), Color.Transparent),
      center = Offset(size.width * 0.14f, size.height * 0.24f),
      radius = size.width * 0.62f,
    ),
  )
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(palette.border.copy(alpha = 0.64f), Color.Transparent),
      center = Offset(size.width * 0.92f, size.height * 0.92f),
      radius = size.width * 0.88f,
    ),
  )

  val cell = 96.dp.toPx()
  val strokePx = 0.8.dp.toPx()
  val latticeColor = palette.accent.copy(alpha = 0.06f)
  val crestColor = palette.accentHighlight.copy(alpha = 0.075f)
  val pearlColor = palette.accentHighlight.copy(alpha = 0.09f)

  val cols = (size.width / cell).toInt() + 2
  val rows = (size.height / cell).toInt() + 2
  val trellis = Path()
  val fleur = Path()

  for (r in 0..rows) {
    for (c in 0..cols) {
      val cx = c * cell + if (r % 2 == 1) cell * 0.5f else 0f
      val cy = r * cell * 0.85f
      if (cx < -cell || cx > size.width + cell || cy < -cell || cy > size.height + cell) continue

      // French quatrefoil / lozenge trellis medallion
      val rx = cell * 0.36f
      val ry = cell * 0.30f
      trellis.reset()
      trellis.moveTo(cx, cy - ry)
      trellis.cubicTo(cx + rx * 0.42f, cy - ry * 0.42f, cx + rx * 0.42f, cy - ry * 0.42f, cx + rx, cy)
      trellis.cubicTo(cx + rx * 0.42f, cy + ry * 0.42f, cx + rx * 0.42f, cy + ry * 0.42f, cx, cy + ry)
      trellis.cubicTo(cx - rx * 0.42f, cy + ry * 0.42f, cx - rx * 0.42f, cy + ry * 0.42f, cx - rx, cy)
      trellis.cubicTo(cx - rx * 0.42f, cy - ry * 0.42f, cx - rx * 0.42f, cy - ry * 0.42f, cx, cy - ry)
      trellis.close()
      drawPath(path = trellis, color = latticeColor, style = Stroke(width = strokePx))

      // Subtle central Fleur-de-lis silhouette
      drawFleurDeLis(
        path = fleur,
        center = Offset(cx, cy),
        scale = cell * 0.135f,
        strokeColor = crestColor,
        strokeWidth = strokePx,
      )
      drawCircle(color = pearlColor, radius = 1.4.dp.toPx(), center = Offset(cx, cy + cell * 0.055f))
    }
  }
}

private fun DrawScope.drawFleurDeLis(
  path: Path,
  center: Offset,
  scale: Float,
  strokeColor: Color,
  strokeWidth: Float,
  fillColor: Color? = null,
) {
  path.reset()
  // Center lance petal
  path.moveTo(center.x, center.y - scale * 1.15f)
  path.cubicTo(
    center.x + scale * 0.34f, center.y - scale * 0.55f,
    center.x + scale * 0.24f, center.y - scale * 0.08f,
    center.x + scale * 0.08f, center.y + scale * 0.28f,
  )
  path.lineTo(center.x - scale * 0.08f, center.y + scale * 0.28f)
  path.cubicTo(
    center.x - scale * 0.24f, center.y - scale * 0.08f,
    center.x - scale * 0.34f, center.y - scale * 0.55f,
    center.x, center.y - scale * 1.15f,
  )
  path.close()
  if (fillColor != null) {
    drawPath(path = path, color = fillColor)
  }
  drawPath(path = path, color = strokeColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))

  // Left scrolled wing petal
  path.reset()
  path.moveTo(center.x - scale * 0.08f, center.y + scale * 0.22f)
  path.cubicTo(
    center.x - scale * 0.92f, center.y + scale * 0.06f,
    center.x - scale * 0.96f, center.y - scale * 0.56f,
    center.x - scale * 0.42f, center.y - scale * 0.48f,
  )
  path.cubicTo(
    center.x - scale * 0.16f, center.y - scale * 0.42f,
    center.x - scale * 0.36f, center.y - scale * 0.02f,
    center.x - scale * 0.56f, center.y + scale * 0.06f,
  )
  drawPath(path = path, color = strokeColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))

  // Right scrolled wing petal
  path.reset()
  path.moveTo(center.x + scale * 0.08f, center.y + scale * 0.22f)
  path.cubicTo(
    center.x + scale * 0.92f, center.y + scale * 0.06f,
    center.x + scale * 0.96f, center.y - scale * 0.56f,
    center.x + scale * 0.42f, center.y - scale * 0.48f,
  )
  path.cubicTo(
    center.x + scale * 0.16f, center.y - scale * 0.42f,
    center.x + scale * 0.36f, center.y - scale * 0.02f,
    center.x + scale * 0.56f, center.y + scale * 0.06f,
  )
  drawPath(path = path, color = strokeColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))

  // Royal Collar Bar
  drawLine(
    color = strokeColor,
    start = Offset(center.x - scale * 0.48f, center.y + scale * 0.30f),
    end = Offset(center.x + scale * 0.48f, center.y + scale * 0.30f),
    strokeWidth = strokeWidth,
    cap = StrokeCap.Round,
  )
}

/**
 * Luxury French Royal Baroque Card Frame (Louis XIV style):
 * - Gilded double-filleted recessed molding border
 * - Top & bottom luminous specular metallic rims
 * - Four symmetrical Baroque S-curve acanthus scroll corner cartouches + pearl studs
 * - Centered French Fleur-de-lis crest clasp on emphasized frames
 */
fun Modifier.royalCardFrame(
  palette: CalcAccentPalette,
  emphasized: Boolean = false,
): Modifier = this.drawWithContent {
  drawContent()

  val inset = 5.5.dp.toPx()
  val innerRadius = 12.dp.toPx()
  val filigreeAlpha = if (emphasized) 0.72f else 0.44f
  val scrollColor = palette.accentHighlight.copy(alpha = filigreeAlpha)
  val rimColor = palette.accent.copy(alpha = if (emphasized) 0.50f else 0.28f)
  val strokePx = (if (emphasized) 1.45.dp else 1.05.dp).toPx()

  // Recessed inner French double-filleted molding border
  if (size.width > inset * 4f && size.height > inset * 4f) {
    drawRoundRect(
      color = rimColor,
      topLeft = Offset(inset, inset),
      size = Size(size.width - inset * 2f, size.height - inset * 2f),
      cornerRadius = CornerRadius(innerRadius, innerRadius),
      style = Stroke(width = 0.85.dp.toPx()),
    )
  }

  // Luminous top cornice reflection & bottom gilt gleam
  drawRect(
    brush = Brush.horizontalGradient(
      colors = listOf(
        Color.Transparent,
        palette.accentHighlight.copy(alpha = if (emphasized) 0.42f else 0.22f),
        Color.Transparent,
      ),
    ),
    topLeft = Offset(size.width * 0.08f, 0f),
    size = Size(size.width * 0.84f, 1.6.dp.toPx()),
  )
  drawRect(
    brush = Brush.horizontalGradient(
      colors = listOf(
        Color.Transparent,
        palette.accent.copy(alpha = if (emphasized) 0.26f else 0.14f),
        Color.Transparent,
      ),
    ),
    topLeft = Offset(size.width * 0.14f, size.height - 1.4.dp.toPx()),
    size = Size(size.width * 0.72f, 1.4.dp.toPx()),
  )

  // French Baroque Scrolled Corner Cartouches
  val reach = (if (emphasized) 24.dp else 18.dp).toPx()
  val corners = listOf(
    Pair(Offset(inset, inset), Offset(1f, 1f)),
    Pair(Offset(size.width - inset, inset), Offset(-1f, 1f)),
    Pair(Offset(inset, size.height - inset), Offset(1f, -1f)),
    Pair(Offset(size.width - inset, size.height - inset), Offset(-1f, -1f)),
  )

  val cornerPath = Path()
  corners.forEach { (origin, dir) ->
    val dx = dir.x
    val dy = dir.y

    // Primary L-mold with graceful Baroque curve & curled finial
    cornerPath.reset()
    cornerPath.moveTo(origin.x, origin.y + dy * reach)
    cornerPath.cubicTo(
      origin.x + dx * (reach * 0.12f), origin.y + dy * (reach * 0.56f),
      origin.x + dx * (reach * 0.02f), origin.y + dy * (reach * 0.14f),
      origin.x + dx * (reach * 0.18f), origin.y + dy * (reach * 0.18f),
    )
    cornerPath.cubicTo(
      origin.x + dx * (reach * 0.14f), origin.y + dy * (reach * 0.02f),
      origin.x + dx * (reach * 0.56f), origin.y + dy * (reach * 0.12f),
      origin.x + dx * reach, origin.y,
    )
    drawPath(
      path = cornerPath,
      color = scrollColor,
      style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    // Secondary S-scroll inner volute curl along both axes
    cornerPath.reset()
    cornerPath.moveTo(origin.x + dx * (reach * 0.14f), origin.y + dy * (reach * 0.62f))
    cornerPath.cubicTo(
      origin.x + dx * (reach * 0.46f), origin.y + dy * (reach * 0.56f),
      origin.x + dx * (reach * 0.34f), origin.y + dy * (reach * 0.24f),
      origin.x + dx * (reach * 0.62f), origin.y + dy * (reach * 0.14f),
    )
    drawPath(
      path = cornerPath,
      color = palette.accent.copy(alpha = filigreeAlpha * 0.85f),
      style = Stroke(width = strokePx * 0.78f, cap = StrokeCap.Round),
    )

    // Corner royal fleur-de-lis spear & jewel finial bead
    val jewelCenter = Offset(origin.x + dx * (reach * 0.28f), origin.y + dy * (reach * 0.28f))
    drawCircle(
      color = palette.accentHighlight.copy(alpha = filigreeAlpha),
      radius = (if (emphasized) 2.2.dp else 1.7.dp).toPx(),
      center = jewelCenter,
    )
    drawCircle(
      color = palette.accent.copy(alpha = filigreeAlpha * 0.9f),
      radius = 1.1.dp.toPx(),
      center = Offset(origin.x + dx * reach, origin.y + dy * 2.dp.toPx()),
    )
    drawCircle(
      color = palette.accent.copy(alpha = filigreeAlpha * 0.9f),
      radius = 1.1.dp.toPx(),
      center = Offset(origin.x + dx * 2.dp.toPx(), origin.y + dy * reach),
    )
  }

  // Top Central French Royal Crown / Fleur-de-lis Cartouche Clasp on emphasized cards
  if (emphasized && size.width > 120.dp.toPx()) {
    val cx = size.width * 0.5f
    val claspY = inset + 2.dp.toPx()
    val crestScale = 5.6.dp.toPx()
    val crestPath = Path()
    drawFleurDeLis(
      path = crestPath,
      center = Offset(cx, claspY + crestScale * 0.35f),
      scale = crestScale,
      strokeColor = palette.accentHighlight.copy(alpha = 0.72f),
      strokeWidth = 1.05.dp.toPx(),
      fillColor = palette.accent.copy(alpha = 0.32f),
    )
  }
}

@Composable
fun RoyalRosetteDivider(
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      modifier = Modifier
        .weight(1f)
        .height(1.dp)
        .background(
          Brush.horizontalGradient(
            listOf(Color.Transparent, palette.accent.copy(alpha = 0.65f)),
          ),
        ),
    )
    Canvas(modifier = Modifier.size(width = 48.dp, height = 18.dp)) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      val strokePx = 1.15.dp.toPx()
      val wingColor = palette.accent.copy(alpha = 0.8f)

      // Flanking French Baroque S-scroll wings
      val wings = Path().apply {
        moveTo(cx - 7.dp.toPx(), cy)
        cubicTo(cx - 12.dp.toPx(), cy - 5.dp.toPx(), cx - 17.dp.toPx(), cy + 4.dp.toPx(), cx - 22.dp.toPx(), cy - 1.dp.toPx())
        moveTo(cx + 7.dp.toPx(), cy)
        cubicTo(cx + 12.dp.toPx(), cy - 5.dp.toPx(), cx + 17.dp.toPx(), cy + 4.dp.toPx(), cx + 22.dp.toPx(), cy - 1.dp.toPx())
      }
      drawPath(path = wings, color = wingColor, style = Stroke(width = strokePx, cap = StrokeCap.Round))

      // Central French Royal Fleur-de-lis Emblem
      val fleurPath = Path()
      drawFleurDeLis(
        path = fleurPath,
        center = Offset(cx, cy + 1.dp.toPx()),
        scale = 6.dp.toPx(),
        strokeColor = palette.accentHighlight.copy(alpha = 0.95f),
        strokeWidth = 1.2.dp.toPx(),
        fillColor = palette.accent.copy(alpha = 0.45f),
      )
    }
    Box(
      modifier = Modifier
        .weight(1f)
        .height(1.dp)
        .background(
          Brush.horizontalGradient(
            listOf(palette.accent.copy(alpha = 0.65f), Color.Transparent),
          ),
        ),
    )
  }
}

@Composable
fun MetalIdentityBanner(
  metal: MetalType,
  modifier: Modifier = Modifier,
) {
  val palette = LocalCalcPalette.current
  val title = if (metal == MetalType.GOLD) {
    "قسم الذهب والسبائك (XAU)"
  } else {
    "قسم الفضة الخالصة والإسترلينية (XAG)"
  }
  val details = if (metal == MetalType.GOLD) {
    "عيارات 24 • 22 • 21 • 18 • 9 والمثقال العراقي"
  } else {
    "نقاوة 999.9 • 999 • 925 • 900 • 800 والسبائك"
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(15.dp))
      .background(
        Brush.horizontalGradient(
          listOf(palette.accentTint, palette.elevated.copy(alpha = 0.94f), palette.accentTint),
        ),
      )
      .border(1.3.dp, palette.accent.copy(alpha = 0.72f), RoundedCornerShape(15.dp))
      .royalCardFrame(palette, emphasized = true)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      color = palette.accentHighlight,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = details,
      style = MaterialTheme.typography.labelSmall,
      color = palette.textMuted,
    )
  }
}
