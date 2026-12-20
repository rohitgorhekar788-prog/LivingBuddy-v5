package com.livingbuddy.launcher

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Everything the world contains, drawn in one pass on a transparent full-screen canvas. */
fun DrawScope.drawWorld(wd: BuddyWorld, drawBodies: Boolean = true) {
    // time-travel rings + tint
    if (wd.timeFxT > 0f) {
        val p = 1f - wd.timeFxT / 2.2f
        drawRect(Color(0xFF3949AB).copy(alpha = 0.12f * sin(p * PI.toFloat())), Offset.Zero, size)
        for (i in 0..2) {
            val ph = (p + i * 0.18f) % 1f
            drawCircle(Color(0xFF80DEEA).copy(alpha = 1f - ph), ph * wd.basePx * 2.5f, wd.timeFxPos, style = Stroke(wd.basePx * 0.04f))
        }
    }
    // magic pencil drawings
    for (d in wd.drawings) {
        val a = min(1f, d.ttl)
        for (i in 1 until d.revealed) drawLine(d.color.copy(alpha = a), d.pts[i - 1], d.pts[i], wd.basePx * 0.04f, StrokeCap.Round)
    }
    for (b in wd.sims) b.doorAt?.let { drawDoor(it, b.doorKind, b.sizePx(wd.basePx), b.phase) }
    for (b in wd.sims.sortedBy { it.y }) {
        val hideRect = if (b.act == Act.Hide) b.iconTarget?.let { wd.plats[it] } else null
        val fingerPt = if (b.act == Act.Reach) wd.finger else null
        if (!wd.unityActive && (drawBodies || b.isClone)) {
            if (hideRect != null) {
                // hiding behind an icon: everything inside the icon rectangle is cut away, so he is "behind" it
                clipRect(hideRect.left, hideRect.top, hideRect.right, hideRect.bottom + wd.basePx * 0.25f, ClipOp.Difference) {
                    drawBuddy(b, wd.basePx, fingerPt)
                }
            } else drawBuddy(b, wd.basePx, fingerPt)
        } else if (!wd.unityActive) drawBuddyExtras(b, wd.basePx)
        val icon = wd.carried[b.profile.id]?.let { wd.iconImages[it] }
        if (icon != null) {
            val sz = b.sizePx(wd.basePx)
            val isz = (sz * 0.42f).toInt().coerceAtLeast(8)
            drawImage(
                icon,
                dstOffset = IntOffset((b.x + b.facing * sz * 0.34f - isz / 2f).toInt(), (b.y - sz * 0.5f - isz / 2f).toInt()),
                dstSize = IntSize(isz, isz),
            )
        }
    }
    for (bm in wd.beams) {
        drawLine(bm.color.copy(alpha = min(1f, bm.ttl * 3f)), bm.a, bm.b, wd.basePx * 0.08f, StrokeCap.Round)
    }
    for (p in wd.projectiles) drawRocket(p, wd.basePx)
    for (p in wd.particles) {
        val a = (p.life / p.maxLife).coerceIn(0f, 1f)
        when (p.kind) {
            1 -> drawCircle(p.color.copy(alpha = a * 0.8f), p.size, Offset(p.x, p.y), style = Stroke(2.5f))
            2 -> drawRect(p.color.copy(alpha = a), Offset(p.x - p.size, p.y - p.size * 0.4f), Size(p.size * 2f, p.size * 0.8f))
            else -> drawCircle(p.color.copy(alpha = a), p.size, Offset(p.x, p.y))
        }
    }
    for ((id, bub) in wd.bubbles) {
        val b = wd.find(id) ?: continue
        drawBubble(b, bub, wd)
    }
}

private fun DrawScope.drawDoor(pos: Offset, kind: Int, s: Float, ph: Float) {
    if (kind == 0) {
        val l = pos.x - s * .24f
        val t = pos.y - s * .98f
        val w = s * .48f
        val h = s * .98f
        drawRoundRect(Color(0xFF3E2723), Offset(l - s * .03f, t - s * .03f), Size(w + s * .06f, h + s * .03f), CornerRadius(s * .04f, s * .04f))
        val wood = Brush.horizontalGradient(listOf(Color(0xFFFF8A80), Color(0xFFFF5252), Color(0xFFD32F2F)), l, l + w)
        drawRoundRect(wood, Offset(l, t), Size(w, h), CornerRadius(s * .03f, s * .03f))
        drawRoundRect(Color.Black.copy(alpha = .18f), Offset(l + w * .12f, t + h * .08f), Size(w * .76f, h * .38f), CornerRadius(s * .02f, s * .02f), style = Stroke(s * .008f))
        drawRoundRect(Color.Black.copy(alpha = .18f), Offset(l + w * .12f, t + h * .54f), Size(w * .76f, h * .38f), CornerRadius(s * .02f, s * .02f), style = Stroke(s * .008f))
        val knob = Offset(l + w * .82f, pos.y - h * .45f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFB300)), knob, s * .035f), s * .03f, knob)
        drawOval(Color(0xFFFFEE58).copy(alpha = .25f), Offset(l, pos.y - s * .02f), Size(w, s * .05f))
    } else {
        val pulse = 0.85f + 0.15f * sin(ph * 8f)
        val c = Offset(pos.x, pos.y - s * .49f)
        val glow = Brush.radialGradient(listOf(Color(0xFF29B6F6).copy(alpha = .0f), Color(0xFF29B6F6).copy(alpha = .55f), Color(0xFF29B6F6).copy(alpha = 0f)), c, s * .5f)
        drawCircle(glow, s * .55f * pulse, c)
        drawOval(Color(0xFF0D47A1).copy(alpha = .9f), Offset(c.x - s * .2f * pulse, c.y - s * .46f), Size(s * .4f * pulse, s * .92f))
        drawOval(Color(0xFF29B6F6), Offset(c.x - s * .2f * pulse, c.y - s * .46f), Size(s * .4f * pulse, s * .92f), style = Stroke(s * .05f))
        drawOval(Color(0xFFFF9800).copy(alpha = .85f), Offset(c.x - s * .13f * pulse, c.y - s * .36f), Size(s * .26f * pulse, s * .72f), style = Stroke(s * .03f))
    }
}

private fun DrawScope.drawRocket(p: Projectile, base: Float) {
    val ang = atan2(p.to.y - p.from.y, p.to.x - p.from.x) * 180f / PI.toFloat()
    val s = base * 0.34f
    withTransform({ rotate(ang, pivot = p.pos) }) {
        val x = p.pos.x
        val y = p.pos.y
        drawOval(
            Brush.radialGradient(listOf(Color(0xFFFFF176), Color(0xFFFF9800), Color.Transparent), Offset(x - s * .6f, y), s * .35f),
            Offset(x - s * .95f, y - s * .18f), Size(s * .5f, s * .36f),
        )
        val fin1 = Path().apply { moveTo(x - s * .5f, y - s * .17f); lineTo(x - s * .72f, y - s * .42f); lineTo(x - s * .28f, y - s * .17f); close() }
        val fin2 = Path().apply { moveTo(x - s * .5f, y + s * .17f); lineTo(x - s * .72f, y + s * .42f); lineTo(x - s * .28f, y + s * .17f); close() }
        drawPath(fin1, Color(0xFF424242))
        drawPath(fin2, Color(0xFF424242))
        val bodyBr = Brush.verticalGradient(listOf(Color(0xFFFF8A80), Color(0xFFE53935), Color(0xFF8E0000)), y - s * .17f, y + s * .17f)
        drawRoundRect(bodyBr, Offset(x - s / 2, y - s * .17f), Size(s, s * .34f), CornerRadius(s * .17f, s * .17f))
        val nose = Path().apply {
            moveTo(x + s / 2 - s * .02f, y - s * .17f)
            quadraticBezierTo(x + s * .85f, y - s * .08f, x + s * .92f, y)
            quadraticBezierTo(x + s * .85f, y + s * .08f, x + s / 2 - s * .02f, y + s * .17f)
            close()
        }
        drawPath(nose, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFB300)), y - s * .17f, y + s * .17f))
        drawCircle(Color(0xFFB3E5FC), s * .07f, Offset(x + s * .15f, y))
        drawLine(Color.White.copy(alpha = .35f), Offset(x - s * .4f, y - s * .09f), Offset(x + s * .4f, y - s * .09f), s * .03f)
    }
}

private fun DrawScope.drawBubble(b: BuddySim, bub: Bubble, wd: BuddyWorld) {
    val sz = b.sizePx(wd.basePx)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        textSize = 13.dp.toPx()
    }
    val maxW = size.width * 0.6f
    val lines = ArrayList<String>()
    var cur = ""
    for (word in bub.text.split(" ")) {
        val test = if (cur.isEmpty()) word else "$cur $word"
        if (paint.measureText(test) > maxW && cur.isNotEmpty()) { lines.add(cur); cur = word } else cur = test
    }
    if (cur.isNotEmpty()) lines.add(cur)
    val lh = paint.textSize * 1.25f
    val pad = 8.dp.toPx()
    val bw = (lines.maxOfOrNull { paint.measureText(it) } ?: 0f) + pad * 2
    val bh = lines.size * lh + pad
    val left = (b.x - bw / 2).coerceIn(4f, size.width - bw - 4f)
    val top = (b.y - sz * 1.05f - bh - 6.dp.toPx()).coerceAtLeast(4f)
    val a = min(1f, bub.ttl * 2f)
    drawRoundRect(Color.White.copy(alpha = 0.95f * a), Offset(left, top), Size(bw, bh), CornerRadius(pad * 1.2f))
    val tail = Path().apply {
        moveTo(b.x - 6.dp.toPx(), top + bh)
        lineTo(b.x, top + bh + 7.dp.toPx())
        lineTo(b.x + 6.dp.toPx(), top + bh)
        close()
    }
    drawPath(tail, Color.White.copy(alpha = 0.95f * a))
    paint.alpha = (255 * a).toInt()
    lines.forEachIndexed { i, l -> drawContext.canvas.nativeCanvas.drawText(l, left + pad, top + pad * 0.5f + lh * (i + 0.85f), paint) }
}

/** Body + extras (used by the preview and by the in-app canvas). */
fun DrawScope.drawBuddy(b: BuddySim, base: Float, reachTo: Offset? = null) {
    drawBuddyBodyAt(b, base, reachTo, b.x, b.y)
    drawBuddyExtras(b, base)
}

/** Only the human, drawn with its feet at (ax, ay). The overlay service draws each buddy in its own small window. */
fun DrawScope.drawBuddyBodyAt(b: BuddySim, base: Float, reachTo: Offset?, ax: Float, ay: Float) {
    val s = b.sizePx(base)
    val a = b.alpha.coerceIn(0f, 1f)
    if (a < 0.02f) return
    val cx = s * 0.4f
    val feetY = s * 0.97f
    withTransform({
        translate(ax - cx, ay - feetY)
        scale(b.facing.toFloat(), 1f, pivot = Offset(cx, s / 2))
        if (b.act == Act.Sleep) rotate(80f, pivot = Offset(cx, feetY))
        if (b.act == Act.Fall) rotate(88f, pivot = Offset(cx, feetY))
    }) {
        drawHumanBody(b, s, a, reachTo)
    }
}

/** Things drawn around a buddy in screen space: Zzz, umbrella, flying car, hologram screen, drone. */
fun DrawScope.drawBuddyExtras(b: BuddySim, base: Float) {
    val s = b.sizePx(base)
    val a = b.alpha.coerceIn(0f, 1f)
    if (a < 0.02f) return
    fun Color.al(): Color = if (b.isHolo) Color(0xFF00E5FF).copy(alpha = 0.8f * a) else copy(alpha = alpha * a)
    val ph = b.phase

    if (b.act == Act.Sleep) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = s * 0.16f
        }
        val dy = (ph * 20f) % 24f
        drawContext.canvas.nativeCanvas.drawText("Zzz", b.x + s * 0.1f, b.y - s * 0.55f - dy, paint)
    }

    if (b.flyKind == 2) {
        val ux = b.x
        val uy = b.y - s * 1.12f
        val dome = Path().apply {
            moveTo(ux - s * .42f, uy)
            quadraticBezierTo(ux - s * .42f, uy - s * .34f, ux, uy - s * .36f)
            quadraticBezierTo(ux + s * .42f, uy - s * .34f, ux + s * .42f, uy)
            quadraticBezierTo(ux + s * .28f, uy + s * .05f, ux + s * .14f, uy)
            quadraticBezierTo(ux, uy + s * .05f, ux - s * .14f, uy)
            quadraticBezierTo(ux - s * .28f, uy + s * .05f, ux - s * .42f, uy)
            close()
        }
        drawPath(dome, Brush.horizontalGradient(listOf(Color(0xFFEF5350).al(), Color(0xFFC62828).al(), Color(0xFF8E0000).al()), ux - s * .42f, ux + s * .42f))
        for (k in -2..2) drawLine(Color.Black.copy(alpha = .22f * a), Offset(ux + k * s * .14f, uy), Offset(ux, uy - s * .35f), s * .006f)
        drawLine(Color(0xFF5D4037).al(), Offset(ux, uy), Offset(ux, b.y - s * .95f), s * .016f)
        drawCircle(Color(0xFFFFD54F).al(), s * .015f, Offset(ux, uy - s * .36f))
    }

    if (b.flyKind == 3) {
        val l = b.x - s * .55f
        val t = b.y - s * .45f
        val carBr = Brush.verticalGradient(listOf(Color(0xFFFFD54F).al(), Color(0xFFFFA000).al(), Color(0xFFE65100).al()), t, t + s * .33f)
        for (k in listOf(-1f, 1f)) {
            val c = Offset(b.x + k * s * .32f, b.y - s * .02f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFAB40).copy(alpha = (.5f + .3f * abs(sin(ph * 20f))) * a), Color.Transparent), c, s * .15f), s * .15f, c)
        }
        val glass = Path().apply {
            moveTo(b.x - s * .26f, t + s * .02f)
            quadraticBezierTo(b.x - s * .16f, t - s * .22f, b.x, t - s * .22f)
            quadraticBezierTo(b.x + s * .22f, t - s * .22f, b.x + s * .32f, t + s * .02f)
            close()
        }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFFB3E5FC).copy(alpha = .75f * a), Color(0xFF0288D1).copy(alpha = .4f * a)), t - s * .22f, t))
        drawRoundRect(carBr, Offset(l, t), Size(s * 1.1f, s * .33f), CornerRadius(s * .12f, s * .12f))
        drawRoundRect(Color(0xFFBF360C).al(), Offset(l, t), Size(s * 1.1f, s * .33f), CornerRadius(s * .12f, s * .12f), style = Stroke(s * .012f))
        drawLine(Color.White.copy(alpha = .45f * a), Offset(l + s * .1f, t + s * .09f), Offset(l + s * .95f, t + s * .09f), s * .012f)
        for (k in listOf(-1f, 1f)) {
            val c = Offset(b.x + k * s * .32f, b.y - s * .12f)
            drawCircle(Color(0xFF212121).al(), s * .09f, c)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFECEFF1).al(), Color(0xFF78909C).al()), c, s * .05f), s * .05f, c)
        }
        val hl = Offset(b.x + b.facing * s * .55f, t + s * .14f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFDE7).al(), Color(0xFFFFEE58).copy(alpha = .3f * a), Color.Transparent), hl, s * .12f), s * .12f, hl)
    }

    if (b.holoT > 0f) {
        val hx = b.x + b.facing * s * 0.55f
        val hy2 = b.y - s * 0.95f
        drawRoundRect(Color(0xFF00E5FF).copy(alpha = 0.25f * a), Offset(hx - s * 0.28f, hy2 - s * 0.2f), Size(s * 0.56f, s * 0.4f), CornerRadius(s * 0.03f, s * 0.03f))
        drawRoundRect(Color(0xFF00E5FF).copy(alpha = 0.9f * a), Offset(hx - s * 0.28f, hy2 - s * 0.2f), Size(s * 0.56f, s * 0.4f), CornerRadius(s * 0.03f, s * 0.03f), style = Stroke(s * 0.012f))
        for (i in 0..3) {
            val wv = (0.3f + 0.6f * abs(sin(ph * 3f + i))) * s * 0.4f
            drawLine(Color(0xFF00E5FF).copy(alpha = 0.8f * a), Offset(hx - s * 0.22f, hy2 - s * 0.13f + i * s * 0.08f), Offset(hx - s * 0.22f + wv, hy2 - s * 0.13f + i * s * 0.08f), s * 0.012f)
        }
    }

    if (b.droneT > 0f) {
        val dx = b.x + cos(ph * 1.5f) * s * 0.8f
        val dy = b.y - s * 1.3f + sin(ph * 3f) * s * 0.05f
        val body = Brush.verticalGradient(listOf(Color(0xFF78909C).al(), Color(0xFF263238).al()), dy - s * .05f, dy + s * .05f)
        for (k in listOf(-1f, 1f)) {
            drawLine(Color(0xFF455A64).al(), Offset(dx, dy), Offset(dx + k * s * .13f, dy - s * .03f), s * .012f)
            val rc = Offset(dx + k * s * .13f, dy - s * .04f)
            drawOval(Color(0xFFB0BEC5).copy(alpha = .35f * a), Offset(rc.x - s * .08f, rc.y - s * .012f), Size(s * .16f, s * .024f))
        }
        drawRoundRect(body, Offset(dx - s * .07f, dy - s * .04f), Size(s * .14f, s * .08f), CornerRadius(s * .03f, s * .03f))
        drawCircle(Color(0xFF29B6F6).al(), s * .014f, Offset(dx, dy + s * .045f))
        drawCircle(Color(0xFFFF1744).copy(alpha = (.5f + .5f * abs(sin(ph * 6f))) * a), s * .012f, Offset(dx + s * .05f, dy - s * .01f))
    }
}
