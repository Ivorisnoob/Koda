package com.ivor.ivormusic.ui.festive

import java.time.LocalDate
import java.time.Month
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * When the snow falls: the first of December to Twelfth Night, the sixth of
 * January, by the phone's own calendar. Read on every resume rather than baked
 * into a build, so the season ends on its own without a release.
 */
internal object FestiveSeason {
    fun isOn(date: LocalDate): Boolean =
        date.month == Month.DECEMBER ||
            (date.month == Month.JANUARY && date.dayOfMonth <= LAST_DAY_IN_JANUARY)

    private const val LAST_DAY_IN_JANUARY = 6
}

/** Which surfaces a ledge belongs to: the page that scrolls, or the bars that stay over it. */
enum class SnowLayer { CONTENT, CHROME }

/**
 * One surface snow can settle on, in the field's pixels.
 *
 * The surface is a rectangle with a shaped top: [base] holds, for each column
 * across it, how far below [top] the shape actually begins (a rounded corner,
 * the dome of an album's arch), or NaN where the shape has no top in that
 * column. [drift] is the snow lying on it, as a height per column. Snow is kept
 * relative to the surface, so it rides along when the surface moves smoothly
 * and is only shaken off when the surface lurches.
 *
 * Plain Kotlin with no Android in it, so the physics can be checked off a
 * device (`SnowFieldTest`).
 */
internal class SnowLedge(
    val layer: SnowLayer,
    /** Chrome that hides the page under it: the page's snow is neither caught nor drawn there. */
    val occludes: Boolean,
    /** False for a surface that only hides the page and holds no snow itself. */
    val catches: Boolean = true,
) {
    var left = 0f; private set
    var top = 0f; private set
    var width = 0f; private set
    var height = 0f; private set
    var columnWidth = 1f; private set

    /** The part of the surface on screen; a card half out of its row is only caught where it shows. */
    var visibleLeft = 0f; private set
    var visibleTop = 0f; private set
    var visibleRight = 0f; private set
    var visibleBottom = 0f; private set

    var base = FloatArray(0); private set
    var drift = FloatArray(0); private set

    /** False until the first place arrives, and while the surface is gone from the screen. */
    var placed = false; private set

    /** How far the surface moved this step, for catching flakes it rose through. */
    internal var stepDy = 0f
    internal var velocityX = 0f
    internal var velocityY = 0f
    internal var hasVelocity = false
    internal var lastLeft = 0f
    internal var lastTop = 0f
    internal var spillLeft = 0f
    internal var spillRight = 0f

    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val columns: Int get() = base.size

    /** Snow lying on it, as an area in square pixels. */
    fun snowArea(): Float {
        var sum = 0f
        for (h in drift) sum += h
        return sum * columnWidth
    }

    /** Whether any snow lies on it. */
    fun hasSnow(): Boolean {
        for (h in drift) if (h > 0f) return true
        return false
    }

    /**
     * Places the surface. A new size or column count re-lays the snow by
     * position, so snow over a part of the surface that no longer exists (a
     * pill closing into a bubble) is handed back as [lost] to fall.
     */
    fun place(
        left: Float, top: Float, width: Float, height: Float,
        visibleLeft: Float, visibleTop: Float, visibleRight: Float, visibleBottom: Float,
        base: FloatArray, columnWidth: Float,
        lost: (x: Float, y: Float, area: Float) -> Unit = { _, _, _ -> },
    ) {
        if (placed && (base.size != this.base.size || abs(columnWidth - this.columnWidth) > 0.01f ||
                abs(width - this.width) > 0.5f)
        ) {
            val old = drift
            val oldBase = this.base
            val oldLeft = this.left
            val oldTop = this.top
            val oldWidth = this.columnWidth
            val fresh = FloatArray(base.size)
            for (i in base.indices) {
                if (base[i].isNaN()) continue
                val x = left + (i + 0.5f) * columnWidth
                val j = ((x - oldLeft) / oldWidth).toInt()
                if (j in old.indices && !oldBase[j].isNaN()) fresh[i] = old[j]
            }
            // Old columns whose ground is gone let their snow go.
            for (j in old.indices) {
                if (old[j] <= 0f || oldBase[j].isNaN()) continue
                val x = oldLeft + (j + 0.5f) * oldWidth
                val i = ((x - left) / columnWidth).toInt()
                if (x < left || i !in base.indices || base[i].isNaN()) {
                    lost(x, oldTop + oldBase[j] - old[j], old[j] * oldWidth)
                }
            }
            drift = fresh
        } else if (base.size != drift.size) {
            drift = FloatArray(base.size)
        }
        this.base = base
        this.columnWidth = columnWidth
        this.left = left
        this.top = top
        this.width = width
        this.height = height
        this.visibleLeft = visibleLeft
        this.visibleTop = visibleTop
        this.visibleRight = visibleRight
        this.visibleBottom = visibleBottom
        placed = true
    }

    /** The surface has left the screen; its snow goes with it. */
    fun hide() {
        placed = false
        hasVelocity = false
        drift.fill(0f)
        spillLeft = 0f
        spillRight = 0f
    }

    /** The y of the snow's top (or the bare surface) in column [i]; NaN where there is no top. */
    fun surfaceY(i: Int): Float {
        val b = base[i]
        return if (b.isNaN()) Float.NaN else top + b - drift[i]
    }

    fun columnAt(x: Float): Int {
        if (x < left || x >= right || x < visibleLeft || x >= visibleRight) return -1
        val i = ((x - left) / columnWidth).toInt()
        return if (i in base.indices) i else -1
    }

    fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
}

/**
 * The falling snow and what it settles on.
 *
 * Flakes have a depth: far ones are small, faint and slow, and pass behind
 * everything; near ones are larger and land on ledges. Each falls toward its
 * own terminal speed along [gravityX]/[gravityY] (the way the phone leans when
 * tilt is on), pushed about by a slow gusting wind and a sway of its own.
 * Snow that lands builds a drift that holds its angle of repose, creeps
 * downhill when the phone tilts, spills off the edges in small clumps, slowly
 * melts, and is shaken loose, keeping its momentum, when its surface jolts.
 *
 * Every length here is in pixels; [dp] converts the tuning, which is in dp.
 */
internal class SnowField(
    private val random: Random = Random.Default,
    capacity: Int = MAX_PARTICLES,
) {
    var dp = 1f
        private set
    var width = 0f
        private set
    var height = 0f
        private set

    /** Where gravity points on the screen, a unit vector that always has some downward pull. */
    var gravityX = 0f
        private set
    var gravityY = 1f
        private set
    private var targetGravityX = 0f
    private var targetGravityY = 1f

    /** New flakes keep coming while this is on; off, the sky empties and the drifts melt. */
    var snowing = true

    val ledges = ArrayList<SnowLedge>()

    private val cap = capacity
    val x = FloatArray(cap)
    val y = FloatArray(cap)
    val vx = FloatArray(cap)
    val vy = FloatArray(cap)
    /** Radius in pixels. */
    val radius = FloatArray(cap)
    /** 0 is far, 1 is near. */
    val depth = FloatArray(cap)
    val age = FloatArray(cap)
    private val phase = FloatArray(cap)
    private val sway = FloatArray(cap)
    private val speed = FloatArray(cap)
    /** [DEAD], [FLAKE] or [CLUMP]. */
    val kind = ByteArray(cap)
    private val ignored = arrayOfNulls<SnowLedge>(cap)
    private val ignoredFor = FloatArray(cap)

    /** How many flakes the sky holds, from the screen's area. */
    var flakeTarget = 0
        private set
    private var time = 0f
    private var spawnCredit = 0f
    private var everSized = false

    fun resize(width: Float, height: Float, dp: Float) {
        val first = !everSized
        this.width = width
        this.height = height
        this.dp = dp
        val areaDp = (width / dp) * (height / dp)
        flakeTarget = (areaDp / DP2_PER_FLAKE).toInt().coerceIn(MIN_FLAKES, MAX_FLAKES)
        everSized = width > 0f && height > 0f
        if (first && everSized && snowing) prefill()
    }

    /**
     * The way the phone leans, as gravity on the screen (x right, y down), in
     * any units. Flat on a table there is no lean to read, and snow falls
     * straight down the screen.
     */
    fun lean(screenX: Float, screenY: Float) {
        val sideways = screenX.coerceIn(-MAX_SIDEWAYS, MAX_SIDEWAYS)
        val down = max(screenY, MIN_DOWNWARD)
        val length = hypot(sideways, down)
        targetGravityX = sideways / length
        targetGravityY = down / length
    }

    /** Back to straight down, for tilt turned off or no sensor. */
    fun level() {
        targetGravityX = 0f
        targetGravityY = 1f
    }

    /** Nothing left to draw or move: the loop driving it can rest. */
    val isIdle: Boolean
        get() {
            for (i in 0 until cap) if (kind[i] != DEAD) return false
            for (ledge in ledges) if (ledge.hasSnow()) return false
            return true
        }

    fun clear() {
        kind.fill(DEAD)
        for (i in 0 until cap) ignored[i] = null
        for (ledge in ledges) ledge.hide()
    }

    /**
     * Snow starting again after a rest (Home back in front): the sky opens
     * part full, as it does the first time, rather than empty.
     */
    fun restart() {
        if (!everSized) return
        spawnCredit = 0f
        prefill()
    }

    fun step(rawDt: Float) {
        if (width <= 0f || height <= 0f) return
        val dt = rawDt.coerceIn(0f, MAX_STEP)
        if (dt <= 0f) return
        time += dt

        val ease = 1f - exp(-dt / GRAVITY_EASE)
        gravityX += (targetGravityX - gravityX) * ease
        gravityY += (targetGravityY - gravityY) * ease
        val norm = hypot(gravityX, gravityY)
        if (norm > 0f) {
            gravityX /= norm
            gravityY /= norm
        }

        for (ledge in ledges) if (ledge.placed) shake(ledge, dt)
        for (ledge in ledges) if (ledge.placed && ledge.catches) settle(ledge, dt)
        moveParticles(dt)
        if (snowing) spawn(dt)
    }

    // --- Surfaces ----------------------------------------------------------

    /**
     * Snow rides a surface that glides, and comes off one that lurches: a
     * row flung sideways, a list starting to scroll, the bar sliding away.
     * The loose snow keeps the velocity the surface had a moment before.
     */
    private fun shake(ledge: SnowLedge, dt: Float) {
        val nowX = ledge.left
        val nowY = ledge.top
        if (!ledge.hasVelocity) {
            ledge.lastLeft = nowX
            ledge.lastTop = nowY
            ledge.velocityX = 0f
            ledge.velocityY = 0f
            ledge.stepDy = 0f
            ledge.hasVelocity = true
            return
        }
        val dx = nowX - ledge.lastLeft
        val dy = nowY - ledge.lastTop
        ledge.lastLeft = nowX
        ledge.lastTop = nowY
        ledge.stepDy = dy
        if (hypot(dx, dy) > TELEPORT_DP * dp) {
            // Not a movement anyone could see: a recycled row, a new layout.
            ledge.drift.fill(0f)
            ledge.stepDy = 0f
            ledge.velocityX = 0f
            ledge.velocityY = 0f
            return
        }
        val newVx = dx / dt
        val newVy = dy / dt
        val oldVx = ledge.velocityX
        val oldVy = ledge.velocityY
        ledge.velocityX = newVx
        ledge.velocityY = newVy
        if (!ledge.catches) return
        val jolt = hypot(newVx - oldVx, newVy - oldVy) / dt
        val threshold = SHAKE_DP * dp
        if (jolt <= threshold) return
        val fraction = ((jolt / threshold - 1f) * SHAKE_RESPONSE).coerceIn(0f, 1f)
        shed(ledge, fraction, oldVx, oldVy)
    }

    /** Lets [fraction] of a surface's snow go as clumps carrying the given velocity. */
    private fun shed(ledge: SnowLedge, fraction: Float, carryVx: Float, carryVy: Float) {
        val drift = ledge.drift
        var area = 0f
        var start = 0
        for (i in drift.indices) {
            if (ledge.base[i].isNaN() || drift[i] <= 0f) continue
            val loose = drift[i] * fraction
            drift[i] -= loose
            if (area == 0f) start = i
            area += loose * ledge.columnWidth
            if (area >= MAX_CLUMP_AREA_DP2 * dp * dp || i - start >= CLUMP_COLUMNS) {
                // A gap in the outline between the runs has no surface to leave from.
                val mid = ((start + i) / 2).let { if (ledge.base[it].isNaN()) i else it }
                emitClump(
                    ledge.left + (mid + 0.5f) * ledge.columnWidth,
                    ledge.surfaceY(mid),
                    area, carryVx, carryVy, ledge
                )
                area = 0f
            }
        }
        if (area > 0f) {
            val mid = min(start + CLUMP_COLUMNS / 2, drift.size - 1)
            emitClump(
                ledge.left + (mid + 0.5f) * ledge.columnWidth,
                ledge.top + ledge.base[mid].let { if (it.isNaN()) 0f else it } - drift[mid],
                area, carryVx, carryVy, ledge
            )
        }
    }

    /**
     * Melts the drift a little and lets it slump to its angle of repose
     * under the current gravity, spilling over the edges as clumps.
     */
    private fun settle(ledge: SnowLedge, dt: Float) {
        val drift = ledge.drift
        val base = ledge.base
        val n = drift.size
        if (n == 0) return

        // Slow while it snows, so drifts build; quicker once it stops, so a
        // surface left behind is bare again within a minute or so.
        val thaw = if (snowing) 1f else THAW
        val meltBase = MELT_DP_PER_S * dp * dt * thaw
        val meltRate = MELT_PER_S * dt * thaw
        var any = false
        for (i in 0 until n) {
            val h = drift[i]
            if (h <= 0f) continue
            val melted = h - meltBase - h * meltRate
            drift[i] = if (melted < MIN_DRIFT_PX) 0f else min(melted, MAX_DRIFT_DP * dp)
            if (drift[i] > 0f) any = true
        }
        if (!any) {
            ledge.spillLeft = 0f
            ledge.spillRight = 0f
            return
        }

        val gx = gravityX
        val gy = gravityY
        val w = ledge.columnWidth
        val allowed = REPOSE * w * gy
        // Potential: higher is further "up" against gravity.
        fun potential(i: Int, x: Float): Float = -(gx * x + gy * (ledge.top + base[i] - drift[i]))

        // Alternate the sweep so neither side is favoured.
        val forward = (time * 60f).toInt() % 2 == 0
        for (k in 0 until n - 1) {
            val i = if (forward) k else n - 2 - k
            val j = i + 1
            if (base[i].isNaN() || base[j].isNaN()) continue
            val xi = ledge.left + (i + 0.5f) * w
            val xj = xi + w
            val diff = potential(i, xi) - potential(j, xj)
            if (diff > allowed && drift[i] > 0f) {
                val move = min(drift[i], (diff - allowed) / (2f * gy) * RELAX)
                drift[i] -= move
                drift[j] += move
            } else if (-diff > allowed && drift[j] > 0f) {
                val move = min(drift[j], (-diff - allowed) / (2f * gy) * RELAX)
                drift[j] -= move
                drift[i] += move
            }
        }

        // Fresh snow settles into a soft blanket rather than a row of heaps.
        val smooth = min(0.25f, SMOOTH_PER_S * dt)
        for (i in 0 until n - 1) {
            val j = i + 1
            if (base[i].isNaN() || base[j].isNaN()) continue
            val move = (drift[i] - drift[j]) * smooth
            if (move > 0f) {
                val m = min(move, drift[i])
                drift[i] -= m
                drift[j] += m
            } else if (move < 0f) {
                val m = min(-move, drift[j])
                drift[j] -= m
                drift[i] += m
            }
        }

        // The edges: past them the surface falls away, so snow piled higher
        // than its repose over the lip tips off.
        for (i in 0 until n) {
            if (base[i].isNaN()) continue
            val leftEdge = i == 0 || base[i - 1].isNaN()
            val rightEdge = i == n - 1 || base[i + 1].isNaN()
            if (!leftEdge && !rightEdge) continue
            val xi = ledge.left + (i + 0.5f) * w
            val lip = ledge.top + base[i]
            if (leftEdge && drift[i] > 0f) {
                val diff = potential(i, xi) + (gx * (xi - w) + gy * lip)
                if (diff > allowed) {
                    val move = min(drift[i], (diff - allowed) / gy * RELAX)
                    drift[i] -= move
                    ledge.spillLeft += move * w
                }
            }
            if (rightEdge && drift[i] > 0f) {
                val diff = potential(i, xi) + (gx * (xi + w) + gy * lip)
                if (diff > allowed) {
                    val move = min(drift[i], (diff - allowed) / gy * RELAX)
                    drift[i] -= move
                    ledge.spillRight += move * w
                }
            }
        }
        val clump = MIN_CLUMP_AREA_DP2 * dp * dp
        if (ledge.spillLeft >= clump) {
            val i = firstColumn(base)
            if (i >= 0) {
                emitClump(
                    ledge.left - CLUMP_OUTSET_DP * dp, ledge.top + base[i] - CLUMP_OUTSET_DP * dp,
                    ledge.spillLeft, ledge.velocityX - SPILL_SPEED_DP * dp, ledge.velocityY, ledge
                )
            }
            ledge.spillLeft = 0f
        }
        if (ledge.spillRight >= clump) {
            val i = lastColumn(base)
            if (i >= 0) {
                emitClump(
                    ledge.right + CLUMP_OUTSET_DP * dp, ledge.top + base[i] - CLUMP_OUTSET_DP * dp,
                    ledge.spillRight, ledge.velocityX + SPILL_SPEED_DP * dp, ledge.velocityY, ledge
                )
            }
            ledge.spillRight = 0f
        }
    }

    // --- Particles ---------------------------------------------------------

    private fun wind(): Float =
        (WIND_A * sin(time * 0.13f) + WIND_B * sin(time * 0.37f + 1.3f) + WIND_C * sin(time * 0.71f + 2.1f)) * dp

    private fun moveParticles(dt: Float) {
        val wind = wind()
        val gx = gravityX
        val gy = gravityY
        val follow = 1f - exp(-dt / FLAKE_RESPONSE)
        val margin = EXIT_MARGIN_DP * dp
        for (p in 0 until cap) {
            val k = kind[p]
            if (k == DEAD) continue
            age[p] += dt
            if (ignoredFor[p] > 0f) {
                ignoredFor[p] -= dt
                if (ignoredFor[p] <= 0f) ignored[p] = null
            }
            if (k == FLAKE) {
                val terminal = speed[p] * dp
                val drag = 0.5f + 0.5f * depth[p]
                val swayV = sway[p] * dp * sin(time * (0.8f + phase[p] * 0.25f) + phase[p] * 6.28f)
                val targetX = gx * terminal + wind * drag + swayV
                val targetY = gy * terminal
                vx[p] += (targetX - vx[p]) * follow
                vy[p] += (targetY - vy[p]) * follow
            } else {
                vx[p] += gx * CLUMP_GRAVITY_DP * dp * dt
                vy[p] += gy * CLUMP_GRAVITY_DP * dp * dt
                val v = hypot(vx[p], vy[p])
                val terminal = CLUMP_TERMINAL_DP * dp
                if (v > terminal) {
                    vx[p] *= terminal / v
                    vy[p] *= terminal / v
                }
            }
            val x0 = x[p]
            val y0 = y[p]
            val x1 = x0 + vx[p] * dt
            val y1 = y0 + vy[p] * dt
            x[p] = x1
            y[p] = y1
            if ((k == CLUMP || depth[p] >= CATCH_DEPTH) && land(p, y0, x1, y1)) continue
            // Off a side only counts heading away from the screen: under a lean,
            // new flakes start well beyond the side the snow blows in from.
            if (y1 > height + margin || y1 < -height ||
                (x1 < -margin * 4f && vx[p] <= 0f) || (x1 > width + margin * 4f && vx[p] >= 0f)
            ) {
                kind[p] = DEAD
                ignored[p] = null
            }
        }
    }

    /** Lands particle [p] on the first surface it fell onto, if any. True when it is gone. */
    private fun land(p: Int, y0: Float, x1: Float, y1: Float): Boolean {
        val inOccluder = occluded(x1, y1)
        for (ledge in ledges) {
            if (!ledge.placed || !ledge.catches) continue
            if (ledge === ignored[p]) continue
            if (inOccluder && ledge.layer == SnowLayer.CONTENT) continue
            val c = ledge.columnAt(x1)
            if (c < 0) continue
            val surface = ledge.surfaceY(c)
            if (surface.isNaN()) continue
            // Only where the ground itself shows: not a card's top scrolled out of its list.
            val ground = ledge.top + ledge.base[c]
            if (ground < ledge.visibleTop - 0.5f || ground > ledge.visibleBottom) continue
            // A surface rising into the snow (the page scrolling up) sweeps up what it passes.
            val reach = 2f * dp + min(MAX_SWEEP_DP * dp, max(0f, -ledge.stepDy))
            if (y1 < surface || y0 > surface + reach) continue

            // Steep ground (an arch's flank, a circle's side) cannot hold it:
            // the flake skids along and tries again further down.
            val slope = slopeAt(ledge, c)
            val along = gravityX + gravityY * slope
            val into = gravityY - gravityX * slope
            if (into <= 0f || abs(along) > into * REPOSE) {
                y[p] = surface - 0.5f
                val skid = SKID_DP * dp
                val dir = if (along >= 0f) 1f else -1f
                val len = sqrt(1f + slope * slope)
                vx[p] = dir * skid / len + ledge.velocityX
                vy[p] = dir * skid * slope / len + ledge.velocityY
                return false
            }

            val area = if (kind[p] == CLUMP) {
                PI.toFloat() * radius[p] * radius[p]
            } else {
                PI.toFloat() * radius[p] * radius[p] * DEPOSIT
            }
            deposit(ledge, c, area)
            kind[p] = DEAD
            ignored[p] = null
            return true
        }
        return false
    }

    private fun occluded(px: Float, py: Float): Boolean {
        for (ledge in ledges) if (ledge.placed && ledge.occludes && ledge.contains(px, py)) return true
        return false
    }

    private fun slopeAt(ledge: SnowLedge, c: Int): Float {
        val n = ledge.columns
        val here = ledge.surfaceY(c)
        val before = if (c > 0) ledge.surfaceY(c - 1) else Float.NaN
        val after = if (c < n - 1) ledge.surfaceY(c + 1) else Float.NaN
        val w = ledge.columnWidth
        return when {
            !before.isNaN() && !after.isNaN() -> (after - before) / (2f * w)
            !after.isNaN() -> (after - here) / w
            !before.isNaN() -> (here - before) / w
            else -> 0f
        }
    }

    /** Spreads a landed flake over the columns round [c], a soft heap rather than a spike. */
    internal fun deposit(ledge: SnowLedge, c: Int, area: Float) {
        val base = ledge.base
        val drift = ledge.drift
        var weight = 0f
        for (d in -SPREAD..SPREAD) {
            val i = c + d
            if (i in base.indices && !base[i].isNaN()) weight += SPREAD_WEIGHTS[d + SPREAD]
        }
        if (weight <= 0f) return
        val cap = MAX_DRIFT_DP * dp
        for (d in -SPREAD..SPREAD) {
            val i = c + d
            if (i !in base.indices || base[i].isNaN()) continue
            val add = area * SPREAD_WEIGHTS[d + SPREAD] / weight / ledge.columnWidth
            drift[i] = min(cap, drift[i] + add)
        }
    }

    /** Snow whose ground went away (a surface that shrank) falls from where it lay. */
    fun release(ledge: SnowLedge, px: Float, py: Float, area: Float) {
        emitClump(px, py, area, ledge.velocityX, ledge.velocityY, ledge)
    }

    private fun freeSlot(): Int {
        for (i in 0 until cap) if (kind[i] == DEAD) return i
        return -1
    }

    private fun emitClump(px: Float, py: Float, area: Float, cvx: Float, cvy: Float, from: SnowLedge) {
        if (area < MIN_CLUMP_AREA_DP2 * dp * dp * 0.25f) return
        val s = freeSlot()
        if (s < 0) return
        val r = sqrt(area / PI.toFloat()).coerceIn(MIN_CLUMP_RADIUS_DP * dp, MAX_CLUMP_RADIUS_DP * dp)
        kind[s] = CLUMP
        x[s] = px + (random.nextFloat() - 0.5f) * dp
        y[s] = py
        vx[s] = cvx + (random.nextFloat() - 0.5f) * JITTER_DP * dp
        vy[s] = cvy - random.nextFloat() * JITTER_DP * dp
        radius[s] = r
        depth[s] = 1f
        age[s] = 1f
        ignored[s] = from
        ignoredFor[s] = CLUMP_GRACE_S
    }

    private fun countFlakes(): Int {
        var n = 0
        for (i in 0 until cap) if (kind[i] == FLAKE) n++
        return n
    }

    private fun spawn(dt: Float) {
        val missing = flakeTarget - countFlakes()
        if (missing <= 0) {
            spawnCredit = 0f
            return
        }
        spawnCredit += flakeTarget / FILL_SECONDS * dt
        var n = min(missing, spawnCredit.toInt())
        spawnCredit -= n
        while (n-- > 0) {
            val s = freeSlot()
            if (s < 0) return
            newFlake(s, prefill = false)
        }
    }

    /** A sky already part-full when the snow starts, so it does not arrive as one line. */
    private fun prefill() {
        val n = (flakeTarget * PREFILL).toInt()
        repeat(n) {
            val s = freeSlot()
            if (s < 0) return
            newFlake(s, prefill = true)
        }
    }

    private fun newFlake(s: Int, prefill: Boolean) {
        val d = random.nextFloat()
        val near = d * d
        depth[s] = d
        radius[s] = (FAR_RADIUS_DP + (NEAR_RADIUS_DP - FAR_RADIUS_DP) * near) * dp *
            (0.8f + random.nextFloat() * 0.4f)
        speed[s] = (FAR_SPEED_DP + (NEAR_SPEED_DP - FAR_SPEED_DP) * d) * (0.85f + random.nextFloat() * 0.3f)
        phase[s] = random.nextFloat()
        sway[s] = SWAY_DP * (0.4f + random.nextFloat() * 0.6f)
        kind[s] = FLAKE
        age[s] = 0f
        ignored[s] = null
        ignoredFor[s] = 0f
        // Wider than the screen on the side the lean and the wind blow from.
        val reach = height * abs(gravityX) / max(gravityY, 0.2f)
        val from = if (gravityX > 0f) -reach else 0f
        val span = width + reach
        x[s] = from + random.nextFloat() * span
        y[s] = if (prefill) random.nextFloat() * height * 0.7f else -radius[s] - random.nextFloat() * 24f * dp
        vx[s] = gravityX * speed[s] * dp
        vy[s] = gravityY * speed[s] * dp
    }

    internal fun particleCount(): Int {
        var n = 0
        for (i in 0 until cap) if (kind[i] != DEAD) n++
        return n
    }

    private fun firstColumn(base: FloatArray): Int {
        for (i in base.indices) if (!base[i].isNaN()) return i
        return -1
    }

    private fun lastColumn(base: FloatArray): Int {
        for (i in base.indices.reversed()) if (!base[i].isNaN()) return i
        return -1
    }

    companion object {
        const val DEAD: Byte = 0
        const val FLAKE: Byte = 1
        const val CLUMP: Byte = 2

        /** The width of one column of a drift. */
        const val COLUMN_DP = 3f

        const val MAX_PARTICLES = 220
        private const val MIN_FLAKES = 36
        private const val MAX_FLAKES = 160
        /** One flake per this many square dp: about 130 on a phone. */
        private const val DP2_PER_FLAKE = 2600f
        private const val PREFILL = 0.35f
        private const val FILL_SECONDS = 5f

        private const val MAX_STEP = 0.05f
        private const val GRAVITY_EASE = 0.35f
        private const val MAX_SIDEWAYS = 1.25f
        private const val MIN_DOWNWARD = 0.55f

        private const val FAR_RADIUS_DP = 0.9f
        private const val NEAR_RADIUS_DP = 3.4f
        private const val FAR_SPEED_DP = 26f
        private const val NEAR_SPEED_DP = 72f
        private const val SWAY_DP = 14f
        private const val FLAKE_RESPONSE = 0.6f
        /** Flakes nearer than this land on things; the rest pass behind. */
        const val CATCH_DEPTH = 0.45f
        private const val WIND_A = 12f
        private const val WIND_B = 7f
        private const val WIND_C = 4f
        private const val EXIT_MARGIN_DP = 24f

        /** How much of a flake's disc becomes drift: snow packs as it lands. */
        private const val DEPOSIT = 0.5f
        private const val SPREAD = 2
        private val SPREAD_WEIGHTS = floatArrayOf(0.12f, 0.24f, 0.28f, 0.24f, 0.12f)
        const val MAX_DRIFT_DP = 8f
        /** Slope a drift holds before it slumps, about 50 degrees. */
        private const val REPOSE = 1.2f
        private const val RELAX = 0.5f
        private const val SMOOTH_PER_S = 1.2f
        private const val MELT_DP_PER_S = 0.012f
        private const val MELT_PER_S = 0.006f
        private const val THAW = 6f
        private const val MIN_DRIFT_PX = 0.05f
        private const val SKID_DP = 46f

        private const val TELEPORT_DP = 220f
        private const val MAX_SWEEP_DP = 40f
        private const val SHAKE_DP = 1800f
        private const val SHAKE_RESPONSE = 0.6f
        private const val CLUMP_COLUMNS = 4
        private const val MIN_CLUMP_AREA_DP2 = 7f
        private const val MAX_CLUMP_AREA_DP2 = 26f
        private const val MIN_CLUMP_RADIUS_DP = 1.1f
        private const val MAX_CLUMP_RADIUS_DP = 3.2f
        private const val CLUMP_OUTSET_DP = 1f
        private const val CLUMP_GRAVITY_DP = 900f
        private const val CLUMP_TERMINAL_DP = 320f
        private const val CLUMP_GRACE_S = 0.15f
        private const val SPILL_SPEED_DP = 18f
        private const val JITTER_DP = 10f
    }
}
