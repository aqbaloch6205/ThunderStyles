package com.thunder.styles

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

/**
 * Unlock style ids, the AGSL of the lock screen effects and the "home after unlock" maths.
 * This is a copy of ThunderGlassEngine's UnlockStyle.kt / UnlockSettle.kt, so the previews here look exactly like the
 * real thing. The choice is stored in Settings.System (`thunder_glass_unlock_style`, `thunder_glass_unlock_settle`),
 * the same keys the engine reads in SystemUI / the launcher.
 */
internal object UnlockKeys {
    const val STYLE = "thunder_glass_unlock_style"
    const val SETTLE = "thunder_glass_unlock_settle"
    /** Length of the lock screen effect, ms (shared by every style). */
    const val DURATION = "thunder_glass_unlock_ripple_duration"
    /** Length of the home settle animation, ms. */
    const val SETTLE_DURATION = "thunder_glass_unlock_settle_duration"
    const val DEFAULT_DURATION = 1400
    const val DEFAULT_SETTLE_DURATION = 840
}

internal object UnlockStyle {
    const val WATER = 0
    const val AURA = 1
    const val AURORA = 2
    const val PRISM = 3
    const val BLOOM = 4
    const val EDGE = 5
    const val RANDOM = 6
    const val OFF = 7
    const val HALO = 8
    const val GLINT = 9
    const val THUNDER = 10
    const val VEIL = 11
    const val STARDUST = 12
    const val SONAR = 13
    const val COUNT = 14
    const val DEFAULT = WATER

    private val pool = intArrayOf(WATER, AURA, AURORA, PRISM, BLOOM, EDGE, HALO, GLINT, THUNDER, VEIL, STARDUST, SONAR)
    val NAMES = arrayOf("Water", "Aura", "Aurora", "Prism", "Bloom", "Edge", "Random", "Off", "Halo", "Glint", "Thunder", "Veil", "Stardust", "Sonar")
    val ORDER = intArrayOf(OFF, WATER, AURA, AURORA, PRISM, BLOOM, EDGE, HALO, GLINT, VEIL, THUNDER, STARDUST, SONAR, RANDOM)
    /** Small badge under the name (only the new styles have one). */
    val TAGS = arrayOf("", "", "", "", "", "", "", "", "Premium", "Premium", "Unique", "Premium", "Unique", "Unique")

    fun randomStyle(except: Int): Int = pool.filter { it != except }.random()

    const val RESOLUTION = "resolution"
    const val ORIGIN = "origin"
    const val PROGRESS = "progress"
    const val STRENGTH = "strength"
    const val STYLE = "style"
    const val DENSITY = "density"

    val SOURCE = """
        uniform float2 resolution;
        uniform float2 origin;
        uniform float progress;
        uniform float strength;
        uniform float style;
        uniform float density;

        float3 palette(float t) {
            return 0.5 + 0.5 * cos(6.28318 * (t + float3(0.0, 0.33, 0.67)));
        }

        float bell(float x) {
            return exp(-x * x);
        }

        half4 main(float2 p) {
            float d = length(p - origin);
            float2 far = max(origin, resolution - origin);
            float maxR = length(far);
            float e = 1.0 - pow(1.0 - clamp(progress, 0.0, 1.0), 3.0);
            float fadeIn = smoothstep(0.0, 0.06, progress);
            float fadeOut = 1.0 - smoothstep(0.62, 1.0, progress);
            float env = fadeIn * fadeOut;
            float thin = density * 2.2;
            float2 uv = p / resolution;

            float3 col = float3(0.0);
            float a = 0.0;

            if (style < 1.5) {
                // AURA: glowing ring plus a warm core
                float r = e * maxR * 1.05;
                float w = maxR * (0.07 + 0.12 * e);
                float ring = bell((d - r) / w);
                float core = exp(-d / (density * 60.0 + r * 0.25)) * (1.0 - e);
                col = mix(float3(1.0, 0.74, 0.46), float3(0.5, 0.42, 1.0), clamp(d / maxR, 0.0, 1.0));
                col = mix(col, float3(1.0), core * 0.6);
                a = (ring * 0.85 + core * 0.55) * env;
            } else if (style < 2.5) {
                // AURORA: ribbons that climb the screen
                float h = 1.0 - uv.y;
                float front = e * 1.5;
                float s = front - h;
                float band = 0.5 + 0.5 * sin(uv.x * 5.0 + progress * 7.0 + sin(uv.y * 3.0 + progress * 5.0) * 1.6);
                float band2 = 0.5 + 0.5 * sin(uv.x * 9.0 - progress * 5.0 + uv.y * 2.0);
                float shape = smoothstep(0.0, 0.25, s) * (1.0 - smoothstep(0.25, 0.8, s));
                col = palette(0.45 + h * 0.5 + band * 0.25);
                a = shape * (0.3 + 0.45 * band + 0.2 * band2) * env;
            } else if (style < 3.5) {
                // PRISM: red / green / blue rings pulled apart
                float r = e * maxR;
                float wd = thin * (1.0 + e * 2.5);
                float3 ringRgb = float3(
                    bell((d - r * 1.035) / wd),
                    bell((d - r) / wd),
                    bell((d - r * 0.965) / wd)
                );
                float halo = bell((d - r) / (maxR * 0.09)) * 0.2;
                col = clamp(ringRgb + halo * float3(0.8, 0.86, 1.0), 0.0, 1.0);
                a = max(max(col.r, col.g), col.b) * env;
                col = col / max(a / max(env, 0.0001), 0.0001);
                col = clamp(col, 0.0, 1.0);
            } else if (style < 4.5) {
                // BLOOM: soft flash, crisp glass ring, diagonal light sweep
                float r = e * maxR;
                float bloom = pow(1.0 - progress, 2.0) * exp(-d / (maxR * 0.38));
                float ring = smoothstep(thin * 2.2, 0.0, abs(d - r)) * (1.0 - progress);
                float diag = uv.x + uv.y * 0.6;
                float sweep = bell((diag - (progress * 2.4 - 0.7)) / 0.12) * 0.28;
                col = float3(0.95, 0.93, 1.0);
                a = clamp(bloom * 0.55 + ring * 0.7 + sweep, 0.0, 1.0) * fadeIn;
            } else if (style < 5.5) {
                // EDGE: coloured light running around the screen border
                float de = min(min(p.x, resolution.x - p.x), min(p.y, resolution.y - p.y));
                float glow = exp(-de / (density * 26.0));
                float2 c = resolution * 0.5;
                float ang = atan(p.y - c.y, p.x - c.x) / 6.28318;
                float wave = 0.5 + 0.5 * cos(6.28318 * (ang - progress * 1.1));
                col = palette(ang + progress * 1.2);
                a = glow * (0.3 + 0.7 * wave) * sin(3.14159 * clamp(progress, 0.0, 1.0));
            } else if (style < 8.5) {
                // HALO (premium): one crisp ice-white ring with a faint echo and a cool inner glow
                float r = e * maxR * 0.95;
                float w1 = thin * 0.9;
                float ring1 = bell((d - r) / w1);
                float ring2 = bell((d - r * 0.86) / (w1 * 1.7)) * 0.4;
                float inner = (1.0 - smoothstep(r * 0.2, r, d)) * (1.0 - progress) * 0.12;
                col = mix(float3(0.74, 0.88, 1.0), float3(1.0), clamp(ring1, 0.0, 1.0));
                a = (ring1 * 0.9 + ring2 + inner) * env;
            } else if (style < 9.5) {
                // GLINT (premium): a wide glass sheen with a bright core and tiny colour fringes crosses the screen
                float diag = uv.x * 0.8 + (1.0 - uv.y) * 0.6;
                float x = diag - (progress * 1.9 - 0.35);
                float core = bell(x / 0.035);
                float wide = bell(x / 0.17) * 0.32;
                float fr = bell((x - 0.035) / 0.03);
                float fb = bell((x + 0.035) / 0.03);
                col = mix(float3(0.95, 0.97, 1.0), float3(1.0, 0.72, 0.9), clamp(fr, 0.0, 1.0) * 0.7);
                col = mix(col, float3(0.66, 0.84, 1.0), clamp(fb, 0.0, 1.0) * 0.7);
                a = clamp(core * 0.9 + wide + fr * 0.22 + fb * 0.22, 0.0, 1.0) * fadeIn * (1.0 - smoothstep(0.85, 1.0, progress));
            } else if (style < 10.5) {
                // THUNDER (unique): a white-blue flash and electric rays that fork out of the sensor
                float2 q = p - origin;
                float ang = atan(q.y, q.x);
                float dn = clamp(d / maxR, 0.0, 1.0);
                // zig-zag (triangle wave) offsets make the rays jagged like lightning; they re-roll a few times a second
                float seed = floor(progress * 14.0);
                float zz = abs(fract(dn * 9.0 + seed * 0.37 + ang * 0.8) - 0.5) * 2.0;
                float zz2 = abs(fract(dn * 14.0 + seed * 0.61 + 0.3 - ang * 1.3) - 0.5) * 2.0;
                float jag = sin(ang * 8.0 + (zz - 0.5) * 0.9);
                float ray = pow(clamp(1.0 - abs(jag), 0.0, 1.0), 22.0);
                float jag2 = sin(ang * 19.0 + (zz2 - 0.5) * 1.26 + 1.7);
                ray = max(ray, pow(clamp(1.0 - abs(jag2), 0.0, 1.0), 35.0) * 0.6);
                float reach = e * 1.1;
                float front = 1.0 - smoothstep(reach - 0.14, reach, dn);
                float flash = exp(-d / (maxR * 0.12)) * pow(1.0 - clamp(progress, 0.0, 1.0), 3.0);
                float flick = 0.78 + 0.22 * sin(progress * 60.0);
                col = mix(float3(0.55, 0.5, 1.0), float3(0.72, 0.92, 1.0), dn);
                col = mix(col, float3(1.0), clamp(flash + ray * 0.5, 0.0, 1.0));
                a = (ray * front * (1.0 - dn * 0.5) * 1.2 * flick + flash * 0.9) * env;
            } else if (style < 11.5) {
                // VEIL (premium): a soft pastel curtain that lifts up the screen with a glowing edge
                float h = 1.0 - uv.y;
                float front = e * 1.25 - 0.1;
                float edge = bell((h - front) / 0.035);
                float tail = step(h, front) * exp(-(front - h) * 4.5);
                float shimmer = 0.85 + 0.15 * sin(uv.x * 14.0 + progress * 6.0);
                col = mix(palette(0.62 + h * 0.35 + uv.x * 0.1), float3(1.0), 0.35);
                a = (tail * 0.34 * shimmer + edge * 0.8) * env;
            } else if (style < 12.5) {
                // STARDUST (unique): sparkles twinkle on a hidden grid where a wave from the sensor passes
                float cs = 26.0 * density;
                float2 g = floor(p / cs);
                float2 f = fract(p / cs) - 0.5;
                float h1 = fract(sin(dot(g, float2(127.1, 311.7))) * 43758.5453);
                float h2 = fract(sin(dot(g, float2(269.5, 183.3))) * 43758.5453);
                float2 jit = (float2(h1, h2) - 0.5) * 0.5;
                float2 fd = f - jit;
                float star = exp(-dot(fd, fd) * 90.0);
                float flare = exp(-abs(fd.x) * 40.0) * exp(-abs(fd.y) * 6.0) + exp(-abs(fd.y) * 40.0) * exp(-abs(fd.x) * 6.0);
                float dc = length((g + 0.5) * cs - origin);
                float r = e * maxR * 1.1;
                float wave = bell((dc - r) / (maxR * 0.22));
                float tw = 0.5 + 0.5 * sin(progress * 24.0 + h1 * 6.28318);
                col = mix(float3(1.0, 0.92, 0.75), float3(0.75, 0.82, 1.0), h1);
                a = (star + flare * 0.5) * wave * (0.45 + 0.55 * tw) * (0.35 + 0.65 * h2) * env;
                a = a + bell((d - r) / (maxR * 0.05)) * 0.1 * env;
            } else {
                // SONAR (unique): echo rings and a radar sweep that spins inside the widening circle
                float r = e * maxR;
                float w = thin * 0.8;
                float rings = bell((d - r) / w) + 0.6 * bell((d - r * 0.78) / w) + 0.35 * bell((d - r * 0.56) / w) + 0.18 * bell((d - r * 0.34) / w);
                float2 q = p - origin;
                float ang = atan(q.y, q.x);
                float sw = pow(clamp(cos(ang - progress * 9.42478), 0.0, 1.0), 18.0);
                float inside = 1.0 - smoothstep(r * 0.9, r, d);
                float dn = clamp(d / maxR, 0.0, 1.0);
                float sweep = sw * inside * (1.0 - dn * 0.5) * 0.55;
                col = mix(float3(0.35, 1.0, 0.85), float3(0.6, 0.8, 1.0), dn);
                a = (rings * 0.6 + sweep) * env;
            }

            a = clamp(a * strength, 0.0, 1.0);
            return half4(half3(col * a), half(a));
        }
    """.trimIndent()
}

internal object UnlockSettle {
    const val OFF = 0
    const val ZOOM = 1
    const val RISE = 2
    const val SPRING = 3
    const val RIPPLE = 4
    const val FLOAT = 5
    const val RANDOM = 6
    const val SOFT = 7     // premium: a very soft fade with a tiny settle
    const val DROP = 8     // unique: icons drop in from above, row by row, with a bounce
    const val SWEEP = 9    // unique: icons slide in from the left as a wave
    const val BURST = 10   // unique: icons fly out from the middle of the screen
    const val TWIST = 11   // unique: icons spin into place, diagonal wave
    const val COUNT = 12

    /** Used until the user picks one. */
    const val DEFAULT = ZOOM

    /** Indexed by id. */
    val NAMES = arrayOf("Off", "Zoom", "Rise", "Spring", "Ripple", "Float", "Random", "Soft", "Drop", "Sweep", "Burst", "Twist")

    /** The ids in the order the picker shows them. */
    val ORDER = intArrayOf(OFF, ZOOM, RISE, SOFT, SPRING, RIPPLE, FLOAT, DROP, SWEEP, BURST, TWIST, RANDOM)
    /** Small badge under the name (only the new styles have one). */
    val TAGS = arrayOf("", "", "", "", "", "", "", "Premium", "Unique", "Unique", "Unique", "Unique")
    private val POOL = intArrayOf(ZOOM, RISE, SOFT, SPRING, RIPPLE, FLOAT, DROP, SWEEP, BURST, TWIST)

    fun randomStyle(except: Int): Int = POOL.filter { it != except }.random()

    fun resolve(value: Int): Int = when {
        value == RANDOM -> POOL.random()
        value in 0 until COUNT -> value
        else -> DEFAULT
    }

    /** Styles that scale the whole home screen (page + dock + dots). */
    fun usesPage(style: Int): Boolean = style == ZOOM || style == RISE || style == SOFT

    const val TOTAL_MS = 840L
    private const val PAGE_MS = 700f
    private const val ICON_MS = 540f
    private const val SPREAD_MS = 290f
    private const val FLOAT_DP = 46f
    private const val DROP_DP = 44f
    private const val SWEEP_DP = 30f
    private const val BURST_X_DP = 90f
    private const val BURST_Y_DP = 120f
    private const val TWIST_DEG = 24f

    /** Strength used when the home screen was already on screen when the signal came (no alpha, smaller moves). */
    const val LATE_AMP = 0.35f

    class Icon {
        @JvmField var scale = 1f
        @JvmField var alpha = 1f
        @JvmField var ty = 0f // dp
        @JvmField var tx = 0f // dp
        @JvmField var rot = 0f // degrees
    }

    /** Damped spring 0 -> 1 with a little overshoot; [k] damping, [w] frequency. */
    private fun spring(x: Float, k: Float, w: Float): Float {
        if (x >= 1f) return 1f
        if (x <= 0f) return 0f
        return 1f - exp(-k * x) * cos(w * x)
    }

    private fun easeOut(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return 1f - (1f - c) * (1f - c) * (1f - c)
    }

    /** Scale of the whole home screen at [ms] after the start (1 = at rest). */
    fun pageScale(style: Int, ms: Float, amp: Float): Float {
        val x = (ms / PAGE_MS).coerceIn(0f, 1f)
        val s = when (style) {
            ZOOM -> 1.10f - 0.10f * spring(x, 7f, 6f)
            RISE -> 0.86f + 0.14f * spring(x, 6f, 8.5f)
            SOFT -> 1.045f - 0.045f * easeOut(x)
            else -> 1f
        }
        return 1f - (1f - s) * amp
    }

    /**
     * One icon at [ms]; [order] 0..1 is its place in the stagger (see [order]); [nx], [ny] are its place on the screen
     * from the middle (-1..1 each, used by Burst).
     */
    fun icon(style: Int, ms: Float, order: Float, amp: Float, nx: Float, ny: Float, out: Icon) {
        out.scale = 1f
        out.alpha = 1f
        out.ty = 0f
        out.tx = 0f
        out.rot = 0f
        when (style) {
            ZOOM, RISE -> out.alpha = easeOut(ms / (PAGE_MS * 0.45f))
            SOFT -> out.alpha = easeOut(ms / (PAGE_MS * 0.75f))
            SPRING, RIPPLE, FLOAT, DROP, SWEEP, BURST, TWIST -> {
                val x = ((ms - order * SPREAD_MS) / ICON_MS).coerceIn(0f, 1f)
                out.alpha = easeOut(x / 0.4f)
                when (style) {
                    SPRING -> out.scale = 0.55f + 0.45f * spring(x, 6.5f, 9f)
                    RIPPLE -> out.scale = 0.72f + 0.28f * spring(x, 6f, 10f)
                    FLOAT -> {
                        out.ty = FLOAT_DP * (1f - spring(x, 7f, 7f))
                        out.scale = 0.94f + 0.06f * easeOut(x)
                    }
                    DROP -> {
                        out.ty = -DROP_DP * (1f - spring(x, 5.5f, 10.5f))
                        out.scale = 0.9f + 0.1f * easeOut(x)
                    }
                    SWEEP -> {
                        out.tx = -SWEEP_DP * (1f - spring(x, 7f, 7f))
                        out.scale = 0.86f + 0.14f * easeOut(x)
                    }
                    BURST -> {
                        val s = spring(x, 6f, 9f)
                        out.tx = -nx * BURST_X_DP * (1f - s)
                        out.ty = -ny * BURST_Y_DP * (1f - s)
                        out.scale = 0.35f + 0.65f * s
                    }
                    else -> { // TWIST
                        val s = spring(x, 6f, 9.5f)
                        out.rot = -TWIST_DEG * (1f - s)
                        out.scale = 0.62f + 0.38f * s
                    }
                }
            }
        }
        if (amp < 1f) {
            out.alpha = 1f
            out.scale = 1f - (1f - out.scale) * amp
            out.ty *= amp
            out.tx *= amp
            out.rot *= amp
        }
    }

    /** Stagger place of an icon whose middle is at [cx], [cy] on a [w] x [h] screen. */
    fun order(style: Int, cx: Float, cy: Float, w: Float, h: Float): Float = when (style) {
        SPRING, DROP -> (cy / h).coerceIn(0f, 1f) // top row first, the dock last
        FLOAT -> (1f - cy / h).coerceIn(0f, 1f) // the dock first, the top row last
        SWEEP -> (cx / w).coerceIn(0f, 1f) // left to right
        TWIST -> ((cx / w + cy / h) / 2f).coerceIn(0f, 1f) // top-left to bottom-right
        BURST -> (hypot(cx - w / 2f, cy - h / 2f) / hypot(w / 2f, h / 2f)).coerceIn(0f, 1f) // from the middle outwards
        RIPPLE -> {
            // from the fingerprint sensor / bottom middle outwards, like the lock screen ripple
            val ox = w / 2f
            val oy = h * 0.88f
            val maxD = hypot(max(ox, w - ox), oy)
            (hypot(cx - ox, cy - oy) / maxD).coerceIn(0f, 1f)
        }
        else -> 0f
    }
}
