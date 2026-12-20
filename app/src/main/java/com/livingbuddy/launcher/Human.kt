package com.livingbuddy.launcher

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private fun shade(c: Color, f: Float): Color {
    val base = c.copy(alpha = 1f)
    val r = if (f < 0f) lerp(base, Color.Black, -f) else lerp(base, Color.White, f)
    return r.copy(alpha = c.alpha)
}

private fun DrawScope.ov(x: Float, y: Float, rx: Float, ry: Float, col: Color) {
    if (rx <= 0f || ry <= 0f) return
    drawOval(col, Offset(x - rx, y - ry), Size(rx * 2f, ry * 2f))
}

private fun DrawScope.ovB(x: Float, y: Float, rx: Float, ry: Float, br: Brush) {
    if (rx <= 0f || ry <= 0f) return
    drawOval(br, Offset(x - rx, y - ry), Size(rx * 2f, ry * 2f))
}

private fun DrawScope.rr(x: Float, y: Float, w: Float, h: Float, r: Float, col: Color) {
    drawRoundRect(col, Offset(x, y), Size(w, h), CornerRadius(r, r))
}

private fun DrawScope.limb(x1: Float, y1: Float, r1: Float, x2: Float, y2: Float, r2: Float, col: Color) {
    val a = atan2(y2 - y1, x2 - x1)
    val nx = cos(a + 1.5708f)
    val ny = sin(a + 1.5708f)
    val br = Brush.linearGradient(
        listOf(shade(col, .16f), col, shade(col, -.24f)),
        Offset(x1 + nx * r1, y1 + ny * r1), Offset(x1 - nx * r1, y1 - ny * r1),
    )
    val p = Path().apply {
        moveTo(x1 + nx * r1, y1 + ny * r1)
        lineTo(x2 + nx * r2, y2 + ny * r2)
        lineTo(x2 - nx * r2, y2 - ny * r2)
        lineTo(x1 - nx * r1, y1 - ny * r1)
        close()
    }
    drawPath(p, br)
    drawCircle(br, r1, Offset(x1, y1))
    drawCircle(br, r2, Offset(x2, y2))
}

private class Ik(val ex: Float, val ey: Float, val hx: Float, val hy: Float)

/** Two-bone IK in 2D. `side` picks the outward bend direction, `bias` prefers a lower elbow/knee. */
private fun ik2(x0: Float, y0: Float, tx: Float, ty: Float, l1: Float, l2: Float, side: Float, bias: Float): Ik {
    var dx = tx - x0
    var dy = ty - y0
    var d = sqrt(dx * dx + dy * dy)
    val m = l1 + l2 - 0.001f
    if (d > m) { dx *= m / d; dy *= m / d; d = m }
    if (d < 0.01f) d = 0.01f
    val a = atan2(dy, dx)
    val cA = (l1 * l1 + d * d - l2 * l2) / (2f * l1 * d)
    val ang = acos(cA.coerceIn(-1f, 1f))
    var bx = 0f
    var by = 0f
    var bs = -1e9f
    for (i in 0..1) {
        val s = if (i == 1) -1f else 1f
        val ex = x0 + cos(a + ang * s) * l1
        val ey = y0 + sin(a + ang * s) * l1
        val sc = side * (ex - x0) + (ey - y0) * bias
        if (sc > bs) { bs = sc; bx = ex; by = ey }
    }
    return Ik(bx, by, x0 + dx, y0 + dy)
}

/** pose: 0 relaxed, 1 open, 2 fist, 3 point, 4 grip */
private fun DrawScope.hand(x: Float, y: Float, ang: Float, r: Float, col: Color, pose: Int, side: Float) {
    if (pose == 2) {
        ov(x, y, r * 1.05f, r * .95f, col)
        for (i in -1..1) {
            ov(x + cos(ang) * r * .8f - sin(ang) * i * r * .5f, y + sin(ang) * r * .8f + cos(ang) * i * r * .5f, r * .35f, r * .3f, shade(col, -.08f))
        }
        return
    }
    ov(x, y, r * .95f, r * 1.05f, col)
    val fl = when (pose) { 1 -> 1.9f; 0 -> 1.35f; 3 -> 1.9f; else -> 1.2f }
    for (i in 0..3) {
        val spread = (i - 1.5f) * (if (pose == 1) .2f else .1f)
        val fa = ang + spread
        var ln = r * fl * (if (i == 1 || i == 2) 1.05f else .9f)
        if (pose == 3 && i != 0) ln = r * .9f
        if (pose == 3 && i == 0) ln = r * 2.2f
        val bx = x + cos(ang + 1.5708f) * (i - 1.5f) * r * .5f
        val by = y + sin(ang + 1.5708f) * (i - 1.5f) * r * .5f
        val cur = when (pose) { 0 -> .25f; 4 -> .7f; else -> 0f }
        val mx = bx + cos(fa) * ln * .55f
        val my = by + sin(fa) * ln * .55f
        val ex = mx + cos(fa + cur) * ln * .5f
        val ey = my + sin(fa + cur) * ln * .5f
        limb(bx, by, r * .2f, mx, my, r * .18f, col)
        limb(mx, my, r * .18f, ex, ey, r * .15f, col)
    }
    val ta = ang - 1.0f * side
    val tx = x + cos(ang - 1.5708f * side) * r * .8f
    val ty = y + sin(ang - 1.5708f * side) * r * .8f
    limb(tx, ty, r * .24f, tx + cos(ta) * r * 1.2f, ty + sin(ta) * r * 1.2f, r * .18f, col)
}

private fun irisFor(id: String): Color = Color(
    when (id) {
        "genius" -> 0xFF3A5A7A; "funny" -> 0xFF3A2A1A; "cool" -> 0xFF2A1A10; "girl" -> 0xFF3D6B4A
        "adventure" -> 0xFF4A5A2A; "shy" -> 0xFF6B4A2B; "wise" -> 0xFF4A3A2A; "diva" -> 0xFF2A1A10
        else -> 0xFF5A3A1E
    }
)

private fun DrawScope.brow(xi: Float, yi: Float, xo: Float, yo: Float, peak: Float, t: Float, col: Color) {
    val mx = (xi + xo) / 2f
    val my = minOf(yi, yo) - peak
    val p = Path().apply {
        moveTo(xi, yi - t * .4f)
        quadraticBezierTo(mx, my - t, xo, yo - t * .2f)
        lineTo(xo, yo + t * .2f)
        quadraticBezierTo(mx, my + t * .5f, xi, yi + t * .6f)
        close()
    }
    drawPath(p, col)
}

/**
 * Realistic-proportion human: ~6.3 heads tall, shaded skin, almond eyes with iris + highlight, brows, nose, lips with teeth,
 * ears, neck, collar, tapered limbs with elbows/knees (2-bone IK), five-finger hands, hair styles, beard, accessories.
 * The caller has already translated (feet at y = 0.97*S, centre x = 0.4*S), flipped and rotated the canvas.
 */
fun DrawScope.drawHumanBody(b: BuddySim, S: Float, a: Float, reachTo: Offset?) {
    val p = b.profile
    val holo = b.isHolo
    fun tint(c: Color): Color = if (holo) Color(0xFF00E5FF).copy(alpha = 0.8f * a) else c.copy(alpha = c.alpha * a)
    fun Color.al(): Color = copy(alpha = alpha * a)
    val act = b.act
    val ph = b.phase
    val mood = b.mood
    val sl = act == Act.Sleep
    val fem = p.female
    val wm = p.widthMul
    val skin = tint(p.skin)
    val hairC = tint(p.hair)
    val shirt = tint(if (b.look.shirt in Palette.shirts.indices) Palette.shirts[b.look.shirt] else p.shirt)
    val pants = tint(p.pants)
    val iris = tint(irisFor(p.id))
    val hs = b.look.hair
    val acc = b.look.accessory
    val beard = if (p.id == "wise") tint(Color(0xFFE6E6E6)) else null

    val cx = S * .4f
    val fy = S * .97f
    val sw = S * (if (fem) .092f else .108f) * (.85f + .15f * wm)
    val cw = S * (if (fem) .075f else .088f) * (.8f + .2f * wm)
    val ww = S * (if (fem) .058f else .07f) * (.8f + .2f * wm)
    val hwd = S * (if (fem) .088f else .082f) * (.8f + .2f * wm)
    val sy = S * .215f
    val waistY = S * .4f
    val hipY = S * .5f
    val seat = if (act == Act.Sit) S * .16f else 0f
    val bob = if (act == Act.Dance) -abs(sin(ph * 8f)) * S * .012f else sin(ph * 2f) * S * .003f
    val sway = if (act == Act.Dance) sin(ph * 4f) * S * .012f else 0f
    val dy = seat + bob

    ov(cx, fy + S * .005f, S * .2f, S * .018f, Color.Black.copy(alpha = .18f * a))

    // long hair behind the body
    if (hs == 2) {
        val bhy = S * .095f + dy
        val bhH = S * .082f
        val bhw = S * .058f * (.9f + .1f * wm)
        val bg = Brush.verticalGradient(listOf(shade(hairC, .1f), shade(hairC, -.25f)), bhy - bhH, sy + S * .12f + dy)
        val hp = Path().apply {
            moveTo(cx - bhw * 1.1f, bhy - bhH * .4f)
            cubicTo(cx - bhw * 1.5f, bhy + bhH * .6f, cx - bhw * 1.7f, sy + S * .05f + dy, cx - bhw * 1.4f, sy + S * .13f + dy)
            quadraticBezierTo(cx, sy + S * .16f + dy, cx + bhw * 1.4f, sy + S * .13f + dy)
            cubicTo(cx + bhw * 1.7f, sy + S * .05f + dy, cx + bhw * 1.5f, bhy + bhH * .6f, cx + bhw * 1.1f, bhy - bhH * .4f)
            close()
        }
        drawPath(hp, bg)
    }

    // ---------------------------------------------------------------- legs
    val hl = Offset(cx - S * .045f * wm - S * .01f, hipY + dy)
    val hr = Offset(cx + S * .045f * wm + S * .01f, hipY + dy)
    val swing = when (act) { Act.Walk -> sin(ph * 9f); Act.Run -> sin(ph * 14f); else -> 0f }
    var flx = cx - S * .062f + swing * S * .075f
    var fly = fy
    var frx = cx + S * .062f - swing * S * .075f
    var fry = fy
    if (act == Act.Walk || act == Act.Run) {
        fly = fy - max(0f, -cos(ph * 9f)) * S * .03f
        fry = fy - max(0f, cos(ph * 9f)) * S * .03f
    }
    if (act == Act.Dance) {
        flx += sin(ph * 8f) * S * .03f; frx -= sin(ph * 8f) * S * .03f
        fly -= max(0f, sin(ph * 8f)) * S * .03f; fry -= max(0f, -sin(ph * 8f)) * S * .03f
    }
    if (act == Act.Jump) { fly = fy - S * .1f; fry = fy - S * .1f }
    if (act == Act.Fly) { fly = fy - S * .06f; fry = fy - S * .04f }
    if (act == Act.Push) { flx -= S * .03f; frx += S * .03f }
    val l1 = S * .235f
    val kl: Ik
    val kr: Ik
    if (act == Act.Sit) {
        kl = Ik(hl.x - S * .03f, hl.y + S * .07f, 0f, 0f)
        kr = Ik(hr.x + S * .03f, hr.y + S * .07f, 0f, 0f)
        flx = cx - S * .075f; fly = fy; frx = cx + S * .075f; fry = fy
    } else {
        kl = ik2(hl.x, hl.y, flx, fly, l1, l1, -1f, .1f)
        kr = ik2(hr.x, hr.y, frx, fry, l1, l1, 1f, .1f)
    }
    // backpack (+ jetpack tanks while flying)
    rr(cx - sw - S * .07f, sy + S * .03f + dy, S * .075f, S * .19f, S * .025f, Color(0xFF7A5A4C).al())
    if (b.flyKind == 1) {
        for (k in 0..1) {
            val tx = cx - sw - S * .01f - k * S * .055f
            limb(tx, sy + S * .04f + dy, S * .024f, tx, sy + S * .24f + dy, S * .024f, Color(0xFF90A4AE).al())
            drawCircle(Color(0xFFE53935).al(), S * .02f, Offset(tx, sy + S * .04f + dy))
            rr(tx - S * .016f, sy + S * .24f + dy, S * .032f, S * .03f, S * .008f, Color(0xFF37474F).al())
        }
    }
    fun leg(hp: Offset, kn: Ik, fx: Float, fyy: Float, sd: Float) {
        limb(hp.x, hp.y, S * .044f * (.9f + .1f * wm), kn.ex, kn.ey, S * .031f, pants)
        limb(kn.ex, kn.ey, S * .031f, fx, fyy - S * .02f, S * .021f, pants)
        ov(fx + sd * S * .012f, fyy - S * .008f, S * .043f, S * .02f, Color(0xFF1C1C1C).al())
        ov(fx + sd * S * .012f, fyy - S * .016f, S * .03f, S * .009f, Color(0xFF4A4A4A).al())
        drawCircle(Color.White.copy(alpha = .12f * a), S * .01f, Offset(fx + sd * S * .018f, fyy - S * .016f))
    }
    leg(hl, kl, flx, fly, -1f)
    leg(hr, kr, frx, fry, 1f)
    val pelvis = Path().apply {
        moveTo(cx - ww, waistY + bob); lineTo(cx + ww, waistY + bob)
        lineTo(cx + hwd + S * .01f, hipY + S * .045f + dy); lineTo(cx - hwd - S * .01f, hipY + S * .045f + dy); close()
    }
    drawPath(pelvis, pants)
    drawRect(Color.Black.copy(alpha = .18f * a), Offset(cx - ww, waistY + bob), Size(ww * 2f, S * .012f))

    // ---------------------------------------------------------------- upper body
    val lean = if (act == Act.Push) 7f else 0f
    withTransform({
        translate(cx + sway, hipY + dy)
        rotate(lean, Offset.Zero)
        translate(-cx, -(hipY + dy))
    }) {
        val slx = cx - sw * .9f
        val srx = cx + sw * .9f
        val shy = sy + S * .032f + dy
        var lhx = cx - sw - S * .025f
        var lhy = sy + S * .3f + dy + swing * S * .03f
        var rhx = cx + sw + S * .025f
        var rhy = sy + S * .3f + dy - swing * S * .03f
        var lp = 0
        var rp = 0
        when (act) {
            Act.Wave -> { rhx = cx + sw + S * .07f; rhy = sy - S * .1f + dy + sin(ph * 12f) * S * .012f; rp = 1 }
            Act.Dance -> {
                lhx = cx - sw - S * .09f; lhy = sy - S * .07f + dy + sin(ph * 9f) * S * .04f
                rhx = cx + sw + S * .09f; rhy = sy - S * .07f + dy - sin(ph * 9f) * S * .04f; lp = 1; rp = 1
            }
            Act.Surprised -> { lhx = cx - sw - S * .1f; lhy = sy + dy; rhx = cx + sw + S * .1f; rhy = sy + dy; lp = 1; rp = 1 }
            Act.FoldArms -> { lhx = cx + cw * .95f; lhy = sy + S * .17f + dy; rhx = cx - cw * .95f; rhy = sy + S * .19f + dy; lp = 2; rp = 2 }
            Act.Laugh -> { lhx = cx - S * .04f; lhy = sy + S * .215f + dy; rhx = cx + S * .04f; rhy = sy + S * .215f + dy }
            Act.Aim -> {
                val down = if (b.reloading) S * .1f else 0f
                val rc = S * .05f * (b.recoilT / 0.3f)
                lhx = cx + S * .3f - rc; lhy = sy + S * .17f + dy + down; rhx = cx + S * .17f - rc; rhy = sy + S * .185f + dy + down; lp = 4; rp = 4
            }
            Act.Fall, Act.GetUp -> { lhx = cx - sw - S * .1f; lhy = sy + S * .1f + dy; rhx = cx + sw + S * .1f; rhy = sy + S * .14f + dy; lp = 1; rp = 1 }
            Act.Stretch -> { lhx = cx - S * .12f; lhy = sy - S * .14f + dy; rhx = cx + S * .12f; rhy = sy - S * .14f + dy; lp = 1; rp = 1 }
            Act.Selfie -> { rhx = cx + S * .17f; rhy = sy - S * .03f + dy; rp = 4 }
            Act.Cry -> { lhx = cx - S * .07f; lhy = S * .11f + dy; rhx = cx + S * .07f; rhy = S * .11f + dy; lp = 2; rp = 2 }
            Act.Backpack -> { rhx = cx - sw - S * .02f; rhy = sy + S * .15f + dy }
            Act.Fly -> {
                lhx = cx - sw - S * .08f; lhy = sy - S * .02f + dy; lp = 1
                if (b.flyKind == 2) { rhx = cx + S * .03f; rhy = sy - S * .2f + dy } else { rhx = cx + sw + S * .08f; rhy = sy - S * .02f + dy }
                rp = 1
            }
            Act.Push -> { lhx = cx + S * .25f; lhy = sy + S * .16f + dy; rhx = cx + S * .28f; rhy = sy + S * .18f + dy; lp = 2; rp = 2 }
            Act.Reach -> if (reachTo != null) {
                val tx = cx + (reachTo.x - b.x) * b.facing
                val ty = reachTo.y - (b.y - fy)
                var vx = tx - srx
                var vy = ty - shy
                val ln = sqrt(vx * vx + vy * vy)
                val mx = S * .29f
                if (ln > mx) { vx *= mx / ln; vy *= mx / ln }
                rhx = srx + vx; rhy = shy + vy; rp = 3
            }
            Act.Gadget -> when (b.gadget) {
                Gadget.GiantHammer -> {
                    val sg = sin((b.gadgetT / 1.9f) * 3.1416f * 1.2f)
                    rhx = cx + S * .2f; rhy = sy + S * .15f + dy + sg * S * .12f; lhx = cx + S * .16f; lhy = sy + S * .19f + dy + sg * S * .1f; lp = 4; rp = 4
                }
                Gadget.LaserBlaster, Gadget.FreezeRay, Gadget.ShrinkRay, Gadget.BubbleGun, Gadget.MagneticGloves -> {
                    lhx = cx + S * .3f; lhy = sy + S * .17f + dy; rhx = cx + S * .17f; rhy = sy + S * .185f + dy; lp = 4; rp = 4
                }
                Gadget.BambooComputer -> {
                    lhx = cx - S * .08f; lhy = sy + S * .22f + dy + sin(ph * 20f) * S * .006f
                    rhx = cx + S * .08f; rhy = sy + S * .22f + dy - sin(ph * 20f) * S * .006f; lp = 1; rp = 1
                }
                Gadget.MiniDrone, Gadget.TimeMachine -> { lhx = cx - S * .12f; lhy = sy + S * .0f + dy; rhx = cx + S * .12f; rhy = sy + dy; lp = 4; rp = 4 }
                Gadget.MagicPencil -> { rhx = cx + S * .22f + sin(ph * 10f) * S * .03f; rhy = sy - S * .03f + dy + sin(ph * 7f) * S * .03f; rp = 4 }
                else -> { rhx = cx + S * .2f; rhy = sy + S * .2f + dy; rp = 4 }
            }
            else -> {}
        }
        if (b.carrying && (act == Act.Idle || act == Act.Walk || act == Act.Run)) {
            lhx = cx + S * .15f; lhy = sy + S * .2f + dy; rhx = cx + S * .28f; rhy = sy + S * .2f + dy; lp = 4; rp = 4
        }
        val bias = if (act == Act.FoldArms) 2f else .3f
        val el = ik2(slx, shy, lhx, lhy, S * .15f, S * .14f, -1f, bias)
        val er = ik2(srx, shy, rhx, rhy, S * .15f, S * .14f, 1f, bias)

        fun arm(sx: Float, e: Ik, sd: Float, pose: Int) {
            val ua = S * .027f
            val fa = S * .02f
            limb(sx, shy, ua, e.ex, e.ey, fa * 1.05f, skin)
            limb(e.ex, e.ey, fa * 1.05f, e.hx, e.hy, S * .015f, skin)
            val f = .55f
            limb(sx, shy, ua * 1.18f, sx + (e.ex - sx) * f, shy + (e.ey - shy) * f, ua * 1.08f, shirt)
            val ang = atan2(e.hy - e.ey, e.hx - e.ex)
            hand(e.hx + cos(ang) * S * .012f, e.hy + sin(ang) * S * .012f, ang, S * .022f, skin, pose, sd)
        }

        val armsBehind = act == Act.FoldArms
        if (!armsBehind) arm(slx, el, -1f, lp)

        // torso
        val tg = Brush.horizontalGradient(listOf(shade(shirt, .14f), shirt, shade(shirt, -.22f)), cx - sw, cx + sw)
        val tp = Path().apply {
            moveTo(cx - S * .02f, sy - S * .012f + dy)
            quadraticBezierTo(cx - sw * .65f, sy - S * .002f + dy, cx - sw, sy + S * .03f + dy)
            quadraticBezierTo(cx - cw - S * .01f, sy + S * .11f + dy, cx - cw, sy + S * .17f + dy)
            quadraticBezierTo(cx - ww - S * .005f, waistY - S * .02f + dy, cx - ww, waistY + dy)
            quadraticBezierTo(cx - hwd, hipY - S * .02f + dy, cx - hwd - S * .008f, hipY + S * .03f + dy)
            lineTo(cx + hwd + S * .008f, hipY + S * .03f + dy)
            quadraticBezierTo(cx + hwd, hipY - S * .02f + dy, cx + ww, waistY + dy)
            quadraticBezierTo(cx + ww + S * .005f, waistY - S * .02f + dy, cx + cw, sy + S * .17f + dy)
            quadraticBezierTo(cx + cw + S * .01f, sy + S * .11f + dy, cx + sw, sy + S * .03f + dy)
            quadraticBezierTo(cx + sw * .65f, sy - S * .002f + dy, cx + S * .02f, sy - S * .012f + dy)
            close()
        }
        drawPath(tp, tg)
        val folds = Path().apply {
            moveTo(cx - S * .03f, sy + S * .2f + dy); quadraticBezierTo(cx - S * .01f, sy + S * .23f + dy, cx - S * .035f, sy + S * .27f + dy)
            moveTo(cx + S * .05f, sy + S * .19f + dy); quadraticBezierTo(cx + S * .03f, sy + S * .24f + dy, cx + S * .04f, sy + S * .28f + dy)
        }
        drawPath(folds, Color.Black.copy(alpha = .1f * a), style = Stroke(S * .003f))

        // neck + collar
        val nk = S * .019f
        val ng = Brush.horizontalGradient(listOf(shade(skin, .05f), shade(skin, -.2f)), cx - nk, cx + nk)
        drawRect(ng, Offset(cx - nk, S * .15f + dy), Size(nk * 2f, S * .07f))
        val under = Path().apply {
            moveTo(cx - nk, sy - S * .01f + dy); quadraticBezierTo(cx, sy + S * .03f + dy, cx + nk, sy - S * .01f + dy); close()
        }
        drawPath(under, shade(skin, -.3f))
        val collar = Path().apply {
            moveTo(cx - nk * 1.5f, sy - S * .012f + dy); lineTo(cx, sy + S * .04f + dy); lineTo(cx + nk * 1.5f, sy - S * .012f + dy)
            lineTo(cx + nk * 1.1f, sy - S * .016f + dy); lineTo(cx, sy + S * .028f + dy); lineTo(cx - nk * 1.1f, sy - S * .016f + dy); close()
        }
        drawPath(collar, shade(shirt, -.15f))
        val vneck = Path().apply {
            moveTo(cx - nk * 1.1f, sy - S * .012f + dy); lineTo(cx, sy + S * .03f + dy); lineTo(cx + nk * 1.1f, sy - S * .012f + dy); close()
        }
        drawPath(vneck, skin)

        arm(srx, er, 1f, rp)
        if (armsBehind) arm(slx, el, -1f, lp)

        // props in the hands
        if (act == Act.Aim) {
            val gx = rhx - S * .1f
            val gy = rhy - S * .005f
            val gc = Color(0xFF4E6B4F).al()
            limb(gx - S * .07f, gy, S * .042f, gx, gy, S * .03f, shade(gc, -.25f))
            limb(gx, gy, S * .03f, gx + S * .34f, gy, S * .03f, gc)
            rr(gx + S * .3f, gy - S * .04f, S * .035f, S * .08f, S * .01f, Color(0xFF2B2B2B).al())
            rr(gx + S * .08f, gy - S * .054f, S * .13f, S * .022f, S * .008f, Color(0xFF37474F).al())
            drawCircle(Color(0xFF80DEEA).copy(alpha = .8f * a), S * .008f, Offset(gx + S * .205f, gy - S * .043f))
            limb(gx + S * .12f, gy + S * .02f, S * .01f, gx + S * .115f, gy + S * .078f, S * .013f, Color(0xFF222222).al())
            drawLine(Color.White.copy(alpha = .25f * a), Offset(gx, gy - S * .02f), Offset(gx + S * .32f, gy - S * .02f), S * .004f)
        }
        if (act == Act.Selfie) rr(rhx - S * .02f, rhy - S * .06f, S * .04f, S * .075f, S * .008f, Color(0xFF263238).al())
        if (act == Act.Gadget) {
            when (b.gadget) {
                Gadget.GiantHammer -> {
                    limb(rhx, rhy, S * .013f, rhx + S * .02f, rhy - S * .3f, S * .013f, Color(0xFF8D6E43).al())
                    val hx0 = rhx - S * .11f
                    val hy0 = rhy - S * .4f
                    val steel = Brush.verticalGradient(listOf(Color(0xFFECEFF1).al(), Color(0xFF90A4AE).al(), Color(0xFF455A64).al()), hy0, hy0 + S * .12f)
                    drawRoundRect(steel, Offset(hx0, hy0), Size(S * .25f, S * .12f), CornerRadius(S * .02f, S * .02f))
                    drawRoundRect(Color(0xFF263238).al(), Offset(hx0, hy0), Size(S * .25f, S * .12f), CornerRadius(S * .02f, S * .02f), style = Stroke(S * .004f))
                    rr(hx0 - S * .012f, hy0 + S * .012f, S * .022f, S * .096f, S * .008f, Color(0xFFB71C1C).al())
                }
                Gadget.LaserBlaster, Gadget.FreezeRay, Gadget.ShrinkRay, Gadget.BubbleGun -> {
                    val gcol = when (b.gadget) {
                        Gadget.LaserBlaster -> Color(0xFFFF1744)
                        Gadget.FreezeRay -> Color(0xFF4FC3F7)
                        Gadget.ShrinkRay -> Color(0xFFAB47BC)
                        else -> Color(0xFFF48FB1)
                    }.al()
                    val x0 = rhx - S * .05f
                    limb(x0, rhy, S * .022f, x0 + S * .2f, rhy, S * .016f, gcol)
                    limb(x0 + S * .04f, rhy + S * .01f, S * .01f, x0 + S * .035f, rhy + S * .065f, S * .012f, Color(0xFF263238).al())
                    val tip = Offset(x0 + S * .21f, rhy)
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .9f * a), gcol.copy(alpha = .55f * a), Color.Transparent), tip, S * .05f), S * .05f, tip)
                }
                else -> {}
            }
        }
    }

    // ---------------------------------------------------------------- head
    val hy = S * .095f + dy
    val hH = S * .088f
    val hw = S * .062f * (.9f + .1f * wm)
    val tilt = when (act) { Act.Laugh -> -4.5f; Act.Sleep -> 5.7f; else -> sin(ph * .8f) * 1.1f }
    withTransform({
        translate(cx + sway * .6f, hy + hH * .9f)
        rotate(tilt, Offset.Zero)
        translate(-cx, -(hy + hH * .9f))
    }) {
        val fo = hw * .1f
        fun headPath() = Path().apply {
            moveTo(cx, hy - hH)
            cubicTo(cx + hw * 1.15f, hy - hH, cx + hw * 1.05f, hy + hH * .1f, cx + hw * .8f, hy + hH * .62f)
            quadraticBezierTo(cx + hw * .4f, hy + hH * 1.02f, cx, hy + hH * 1.04f)
            quadraticBezierTo(cx - hw * .4f, hy + hH * 1.02f, cx - hw * .8f, hy + hH * .62f)
            cubicTo(cx - hw * 1.05f, hy + hH * .1f, cx - hw * 1.15f, hy - hH, cx, hy - hH)
            close()
        }
        // ears
        ov(cx - hw, hy + hH * .12f, hw * .17f, hH * .26f, shade(skin, -.08f))
        ov(cx + hw, hy + hH * .12f, hw * .17f, hH * .26f, shade(skin, -.08f))
        ov(cx - hw, hy + hH * .14f, hw * .08f, hH * .15f, shade(skin, -.28f))
        ov(cx + hw, hy + hH * .14f, hw * .08f, hH * .15f, shade(skin, -.28f))
        // face with lighting
        val hg = Brush.radialGradient(
            listOf(shade(skin, .18f), skin, shade(skin, -.26f)),
            Offset(cx - hw * .2f, hy - hH * .1f), hw * 1.5f,
        )
        drawPath(headPath(), hg)
        clipPath(headPath()) { ov(cx, hy + hH * 1.1f, hw, hH * .22f, Color.Black.copy(alpha = .08f * a)) }

        val eyeY = hy + hH * .02f
        val ex = hw * .45f
        val ew = hw * .3f
        val surpr = act == Act.Surprised
        val angry = act == Act.FoldArms || mood == Mood.Angry
        val sad = act == Act.Cry || mood == Mood.Sad
        val blink = when {
            sl -> .05f
            (ph % 4f) < .12f -> .12f
            mood == Mood.Sleepy -> .55f
            else -> 1f
        }
        val eh = ew * (if (surpr) .75f else .5f) * blink
        fun eye(sd: Float) {
            val x = cx + sd * ex + fo
            val eyePath = Path().apply {
                moveTo(x - ew, eyeY + S * .001f)
                quadraticBezierTo(x, eyeY - eh * 2.1f, x + ew, eyeY)
                quadraticBezierTo(x, eyeY + eh * 1.5f, x - ew, eyeY + S * .001f)
                close()
            }
            drawPath(eyePath, Color(0xFFF4F1EE).al())
            clipPath(eyePath) {
                val ir = ew * .64f
                val ix = x + sin(ph * .6f) * ew * .1f + fo * .6f
                val ig = Brush.radialGradient(listOf(iris, shade(iris, -.3f), Color(0xFF1A0F08).al()), Offset(ix, eyeY), ir)
                drawCircle(ig, ir, Offset(ix, eyeY))
                ov(ix, eyeY, ir * .42f, ir * .42f, Color(0xFF070707).al())
                ov(ix - ir * .35f, eyeY - ir * .35f, ir * .2f, ir * .2f, Color.White.copy(alpha = .9f * a))
                drawRect(Color.Black.copy(alpha = .18f * a), Offset(x - ew, eyeY - eh * 1.4f), Size(ew * 2f, eh * .9f))
            }
            val upper = Path().apply { moveTo(x - ew, eyeY + S * .001f); quadraticBezierTo(x, eyeY - eh * 2.1f, x + ew, eyeY) }
            drawPath(upper, Color(0xFF2A1A14).al(), style = Stroke(S * .0032f))
            val lower = Path().apply { moveTo(x - ew * .9f, eyeY + S * .002f); quadraticBezierTo(x, eyeY + eh * 1.5f, x + ew * .9f, eyeY + S * .002f) }
            drawPath(lower, Color.Black.copy(alpha = .18f * a), style = Stroke(S * .002f))
            if (fem) {
                for (k in 0..2) {
                    val lx = x + sd * ew * (.55f + k * .18f)
                    drawLine(Color(0xFF1A0F0C).al(), Offset(lx, eyeY - eh * 1.3f), Offset(lx + sd * S * .004f, eyeY - eh * 1.3f - S * .006f), S * .0014f)
                }
            }
        }
        eye(-1f)
        eye(1f)

        // brows
        val tilt2 = when {
            angry -> .55f
            mood == Mood.Jealous -> .3f
            mood == Mood.Naughty -> .25f
            sad -> -.4f
            mood == Mood.Shy -> -.2f
            else -> 0f
        }
        val raise = if (surpr || mood == Mood.Confused) hH * .12f else 0f
        val by = eyeY - hH * .2f - raise
        val bc = if (hs == 5) shade(skin, -.35f) else hairC
        brow(cx - ex * .45f + fo, by + tilt2 * hH * .09f, cx - ex * 1.65f + fo, by - tilt2 * hH * .04f, hH * .045f, S * .0055f, bc)
        brow(cx + ex * .45f + fo, by + tilt2 * hH * .09f, cx + ex * 1.65f + fo, by - tilt2 * hH * .04f, hH * .045f, S * .0055f, bc)

        // nose
        val nose = Path().apply {
            moveTo(cx + fo * 1.5f - hw * .06f, eyeY + hH * .02f)
            quadraticBezierTo(cx + fo * 1.5f - hw * .12f, hy + hH * .25f, cx + fo * 1.5f - hw * .15f, hy + hH * .33f)
        }
        drawPath(nose, Color.Black.copy(alpha = .1f * a), style = Stroke(S * .003f))
        ov(cx + fo * 1.5f, hy + hH * .37f, hw * .19f, hH * .07f, shade(skin, -.14f))
        ov(cx + fo * 1.5f - hw * .1f, hy + hH * .38f, hw * .045f, hH * .03f, Color(0xFF280A0A).copy(alpha = .55f * a))
        ov(cx + fo * 1.5f + hw * .1f, hy + hH * .38f, hw * .045f, hH * .03f, Color(0xFF280A0A).copy(alpha = .55f * a))
        ov(cx + fo * 1.5f - hw * .02f, hy + hH * .32f, hw * .06f, hH * .05f, shade(skin, .15f))
        if (fem || act == Act.Laugh || mood == Mood.Shy || mood == Mood.Happy) {
            ov(cx - hw * .6f + fo, hy + hH * .38f, hw * .22f, hH * .1f, Color(0xFFE65A5A).copy(alpha = .16f * a))
            ov(cx + hw * .6f + fo, hy + hH * .38f, hw * .22f, hH * .1f, Color(0xFFE65A5A).copy(alpha = .16f * a))
        }

        // mouth (expression + lip-sync visemes)
        val my = hy + hH * .64f
        val mw = hw * .34f
        val lc = if (fem) Color(0xFFC04A5C) else Color(0xFFA8534F)
        var open = 0f
        var smile = when (mood) {
            Mood.Happy, Mood.Excited -> .7f
            Mood.Naughty -> .6f
            Mood.Angry, Mood.Sad -> -.5f
            Mood.Sleepy, Mood.Lazy -> .1f
            Mood.Dramatic -> .4f
            else -> .35f
        }
        var wide = 1f
        when {
            act == Act.Laugh || act == Act.Dance -> { open = .55f; smile = .9f }
            act == Act.Surprised -> { open = .5f; smile = -.1f }
            act == Act.FoldArms -> smile = -.5f
            act == Act.Cry -> smile = -.7f
            sl -> { open = 0f; smile = 0f }
        }
        if (b.talking) {
            val vis = if (System.currentTimeMillis() - b.visemeT < 350L) b.viseme else -1
            when (vis) {
                0 -> open = 0f
                1 -> open = .18f
                2 -> { open = .6f; wide = 1f }
                3 -> { open = .5f; wide = .55f }
                4 -> { open = .16f; wide = 1.25f }
                else -> open = .15f + .3f * abs(sin(ph * 14f))
            }
            smile = 0.15f
        }
        val mx = cx + fo * 1.2f
        val mww = mw * wide
        val cy1 = my - smile * mww * .3f
        val lh2 = hH * .06f
        val mp = Path().apply {
            moveTo(mx - mww, cy1)
            quadraticBezierTo(mx - mww * .35f, my - lh2 * (if (fem) 1.6f else 1.2f), mx, my - lh2 * .5f)
            quadraticBezierTo(mx + mww * .35f, my - lh2 * (if (fem) 1.6f else 1.2f), mx + mww, cy1)
            quadraticBezierTo(mx, my + open * mww * 1.4f + lh2 * (if (fem) 1.9f else 1.4f) + smile * mww * .2f, mx - mww, cy1)
            close()
        }
        if (open > .08f) {
            drawPath(mp, Color(0xFF4A1818).al())
            clipPath(mp) {
                drawRect(Color(0xFFF5F2EE).al(), Offset(mx - mww, my - lh2), Size(mww * 2f, open * mww * .5f + lh2 * .8f))
                ov(mx, my + open * mww * .9f, mww * .45f, mww * .3f * open + 1f, Color(0xFFC0636A).al())
            }
        } else drawPath(mp, lc.al())
        val ml = Path().apply {
            moveTo(mx - mww, cy1)
            quadraticBezierTo(mx, my - lh2 * .2f + (if (open > .08f) 0f else smile * mww * .35f), mx + mww, cy1)
        }
        drawPath(ml, Color(0xFF3C0F0F).copy(alpha = .65f * a), style = Stroke(S * .0028f))

        // beard + moustache
        if (beard != null) {
            val bp = Path().apply {
                moveTo(cx - hw * .85f, hy + hH * .4f)
                quadraticBezierTo(cx - hw * .95f, hy + hH * 1.3f, cx, hy + hH * 1.4f)
                quadraticBezierTo(cx + hw * .95f, hy + hH * 1.3f, cx + hw * .85f, hy + hH * .4f)
                quadraticBezierTo(cx + hw * .55f, hy + hH * .78f, mx + mww * 1.1f, my + lh2 * .2f)
                quadraticBezierTo(mx, my + lh2 * 2.2f + open * mww * 1.4f, mx - mww * 1.1f, my + lh2 * .2f)
                quadraticBezierTo(cx - hw * .55f, hy + hH * .78f, cx - hw * .85f, hy + hH * .4f)
                close()
            }
            drawPath(bp, beard)
            val mu = Path().apply {
                moveTo(mx - mww * 1.5f, my - lh2 * .2f)
                quadraticBezierTo(mx - mww * .6f, my - lh2 * 2.6f, mx, my - lh2 * 1.6f)
                quadraticBezierTo(mx + mww * .6f, my - lh2 * 2.6f, mx + mww * 1.5f, my - lh2 * .2f)
                quadraticBezierTo(mx + mww * .6f, my - lh2 * .9f, mx, my - lh2 * .8f)
                quadraticBezierTo(mx - mww * .6f, my - lh2 * .9f, mx - mww * 1.5f, my - lh2 * .2f)
                close()
            }
            drawPath(mu, beard)
        }

        // hair
        val hgc = Brush.verticalGradient(listOf(shade(hairC, .22f), hairC), hy - hH * 1.2f, hy + hH * .3f)
        fun hairPath() = Path().apply {
            moveTo(cx - hw * 1.12f, hy + hH * .18f)
            cubicTo(cx - hw * 1.35f, hy - hH * 1.55f, cx + hw * 1.35f, hy - hH * 1.55f, cx + hw * 1.12f, hy + hH * .18f)
            quadraticBezierTo(cx + hw * 1.0f, hy - hH * .5f, cx + hw * .35f, hy - hH * .62f)
            quadraticBezierTo(cx - hw * .2f, hy - hH * .7f, cx - hw * .75f, hy - hH * .35f)
            quadraticBezierTo(cx - hw * .95f, hy - hH * .1f, cx - hw * 1.12f, hy + hH * .18f)
            close()
        }
        if (hs in 0..4) {
            drawPath(hairPath(), hgc)
            clipPath(hairPath()) {
                for (k in 0..8) {
                    val u = (k - 4) * hw * .2f
                    val sp = Path().apply {
                        moveTo(cx + u * .5f, hy - hH * 1.12f)
                        quadraticBezierTo(cx + u * 1.2f, hy - hH * .85f, cx + u * 1.7f, hy - hH * .35f)
                    }
                    drawPath(sp, Color.Black.copy(alpha = .2f * a), style = Stroke(S * .0016f))
                }
                ov(cx - hw * .35f, hy - hH * .85f, hw * .5f, hH * .1f, Color.White.copy(alpha = .14f * a))
            }
        }
        when (hs) {
            1 -> for (q in -2..2) {
                val sp = Path().apply {
                    moveTo(cx + q * hw * .38f - hw * .22f, hy - hH * 1.0f)
                    lineTo(cx + q * hw * .4f + q * hw * .08f, hy - hH * 1.75f + abs(q) * hH * .14f)
                    lineTo(cx + q * hw * .38f + hw * .22f, hy - hH * 1.0f)
                    close()
                }
                drawPath(sp, hgc)
            }
            3 -> { ov(cx, hy - hH * 1.3f, hw * .4f, hw * .4f, hairC); ov(cx, hy - hH * 1.3f, hw * .2f, hw * .2f, shade(hairC, -.2f)) }
            4 -> {
                val mo = Path().apply {
                    moveTo(cx - hw * .22f, hy - hH * .95f)
                    quadraticBezierTo(cx, hy - hH * 1.9f, cx + hw * .22f, hy - hH * .95f)
                    close()
                }
                drawPath(mo, hgc)
            }
        }

        // accessories
        when (acc) {
            1 -> {
                val cp = Path().apply {
                    moveTo(cx - hw * 1.12f, hy - hH * .1f)
                    cubicTo(cx - hw * 1.2f, hy - hH * 1.2f, cx + hw * 1.2f, hy - hH * 1.2f, cx + hw * 1.12f, hy - hH * .1f)
                    close()
                }
                drawPath(cp, shirt)
                rr(cx + hw * .2f, hy - hH * .22f, hw * 1.2f, hH * .14f, hH * .06f, shade(shirt, -.2f))
            }
            2, 4 -> {
                val gc = if (acc == 4) Color(0xFF0D0D0D).al() else Color(0xFF222222).al()
                for (s2 in listOf(-1f, 1f)) {
                    val gx = cx + s2 * ex + fo
                    if (acc == 4) {
                        val lens = Path().apply {
                            moveTo(gx - ew * 1.35f, eyeY - hH * .1f); lineTo(gx + ew * 1.35f, eyeY - hH * .1f)
                            lineTo(gx + ew * 1.1f, eyeY + hH * .26f); lineTo(gx - ew * 1.1f, eyeY + hH * .26f); close()
                        }
                        drawPath(lens, Color(0xFF0A0A0A).copy(alpha = .88f * a))
                    } else {
                        drawCircle(gc, ew * 1.35f, Offset(gx, eyeY), style = Stroke(S * .0032f))
                    }
                }
                drawLine(gc, Offset(cx - ex + ew * 1.35f + fo, eyeY), Offset(cx + ex - ew * 1.35f + fo, eyeY), S * .0032f)
            }
            3 -> {
                val hb = Path().apply {
                    moveTo(cx - hw * 1.08f, hy - hH * .4f)
                    quadraticBezierTo(cx, hy - hH * .52f, cx + hw * 1.08f, hy - hH * .4f)
                }
                drawPath(hb, Color(0xFFE53935).al(), style = Stroke(hH * .14f))
            }
            5 -> {
                val cr = Path().apply {
                    moveTo(cx - hw * .75f, hy - hH * .85f); lineTo(cx - hw * .75f, hy - hH * 1.5f); lineTo(cx - hw * .38f, hy - hH * 1.15f)
                    lineTo(cx, hy - hH * 1.62f); lineTo(cx + hw * .38f, hy - hH * 1.15f); lineTo(cx + hw * .75f, hy - hH * 1.5f)
                    lineTo(cx + hw * .75f, hy - hH * .85f); close()
                }
                drawPath(cr, Color(0xFFFFD54F).al())
                drawPath(cr, Color(0xFFC79100).al(), style = Stroke(S * .002f))
                ov(cx, hy - hH * 1.2f, hw * .07f, hw * .07f, Color(0xFFE53935).al())
            }
        }

        // soot after a rocket hit
        if (b.sootT > 0f) {
            val sa = minOf(1f, b.sootT / 2f) * .55f * a
            ov(cx, hy + hH * .1f, hw * 1.15f, hH * 1.1f, Color(0xFF212121).copy(alpha = sa))
        }
    }
    if (b.sootT > 0f) {
        val sa = minOf(1f, b.sootT / 2f) * .5f * a
        drawPath(Path().apply { addRect(androidx.compose.ui.geometry.Rect(cx - sw, sy + dy, cx + sw, hipY + S * .03f + dy)) }, Color(0xFF212121).copy(alpha = sa))
    }
    if (act == Act.Frozen) {
        rr(cx - S * .2f, S * .0f, S * .4f, S * .98f, S * .06f, Color(0xFF81D4FA).copy(alpha = .5f * a))
        drawRoundRect(Color.White.copy(alpha = .8f * a), Offset(cx - S * .2f, S * .0f), Size(S * .4f, S * .98f), CornerRadius(S * .06f, S * .06f), style = Stroke(S * .015f))
    }
}
