package com.metahumanz.pacilread.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * 移植自 `chen08209/prism_ui/shaders/liquid_glass.frag` 的 AGSL 光学着色器（API 33+）。
 *
 * 包含两套与 `LiquidGlassStyle.pill` / `LiquidGlassStyle.lens` 一致的光学材质：
 * 1. `BAR_AGSL`：底栏环形斜面折射、28% 清晰 + 72% 宽雾混合、高饱和、背景亮度自适应对比度染色、
 *    法线驱动上下缘镜面高光、浅色 0.67dp 外缘极细暗线、手指触控光晕扩散；
 * 2. `LENS_AGSL`：抬升透镜反向外折、ultra 档红蓝色散、两端轻微压暗、深色 1.33x 提亮、透镜高光与暗线。
 *
 * 所有 RuntimeShader 编译与 uniform 设置均做容错，失败时返回 null 以自动降级到 Canvas/RenderEffect。
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class LiquidGlassAgslShader private constructor() {

    private var barShader: RuntimeShader? = null
    private var lensShader: RuntimeShader? = null
    private val sharpMatrix = Matrix()
    private val hazeMatrix = Matrix()
    private var sharpShaderRef: BitmapShader? = null
    private var hazeShaderRef: BitmapShader? = null
    private var lastSharpBitmap: Bitmap? = null
    private var lastHazeBitmap: Bitmap? = null

    init {
        barShader = compileSafe(BAR_AGSL)
        lensShader = compileSafe(LENS_AGSL)
    }

    val isReady: Boolean
        get() = barShader != null

    val isLensReady: Boolean
        get() = lensShader != null

    fun prepareBarShader(
        sharpBitmap: Bitmap,
        hazeBitmap: Bitmap,
        viewWidth: Float,
        viewHeight: Float,
        density: Float,
        isDark: Boolean,
        tintColor: Int,
        tintAlphaScale: Float,
        behindLuma: Float,
        glowX: Float,
        glowY: Float,
        glowStrength: Float,
        glowReachPx: Float,
    ): RuntimeShader? {
        val shader = barShader ?: return null
        return try {
            val sharpSh = obtainBitmapShader(sharpBitmap, isSharp = true)
            val hazeSh = obtainBitmapShader(hazeBitmap, isSharp = false)
            sharpMatrix.reset()
            sharpMatrix.setScale(
                viewWidth / sharpBitmap.width.coerceAtLeast(1).toFloat(),
                viewHeight / sharpBitmap.height.coerceAtLeast(1).toFloat(),
            )
            sharpSh.setLocalMatrix(sharpMatrix)

            hazeMatrix.reset()
            hazeMatrix.setScale(
                viewWidth / hazeBitmap.width.coerceAtLeast(1).toFloat(),
                viewHeight / hazeBitmap.height.coerceAtLeast(1).toFloat(),
            )
            hazeSh.setLocalMatrix(hazeMatrix)

            shader.setInputShader("uSharp", sharpSh)
            shader.setInputShader("uHaze", hazeSh)
            shader.setFloatUniform("uSize", viewWidth, viewHeight)
            shader.setFloatUniform("uDensity", density)
            shader.setFloatUniform("uHazeShare", 0.72f)
            // 对齐 LiquidGlassStyle.pill：浅色 2.1 / contrast +0.4 / hairline 0.35；深色 1.925 / contrast -0.4 / 无暗线
            shader.setFloatUniform(
                "uOptics",
                60f,
                20f,
                if (isDark) 1.925f else 2.1f,
                if (isDark) -0.4f else 0.4f,
            )
            val baseAlpha = if (isDark) 0.48f else 0.576f
            val finalAlpha = (baseAlpha * tintAlphaScale).coerceIn(0.18f, 0.88f)
            shader.setFloatUniform(
                "uTint",
                redF(tintColor),
                greenF(tintColor),
                blueF(tintColor),
                finalAlpha,
            )
            shader.setFloatUniform("uBehindLuma", behindLuma.coerceIn(0f, 1f))
            // rimStrength, rimWidthDp, hairline
            shader.setFloatUniform(
                "uRim",
                if (isDark) 0.35f else 0.60f,
                1.3f,
                if (isDark) 0f else 0.35f,
            )
            // glowCenter, glowStrength, glowReachPx
            shader.setFloatUniform("uGlow", glowX, glowY, glowStrength, glowReachPx.coerceAtLeast(1f))
            shader
        } catch (_: Throwable) {
            null
        }
    }

    fun prepareLensShader(
        sharpBitmap: Bitmap,
        sharpOffsetX: Float,
        sharpOffsetY: Float,
        sharpScaleX: Float,
        sharpScaleY: Float,
        lensLeft: Float,
        lensTop: Float,
        lensWidth: Float,
        lensHeight: Float,
        density: Float,
        isDark: Boolean,
        ultra: Boolean,
        liftAmount: Float,
    ): RuntimeShader? {
        val shader = lensShader ?: return null
        return try {
            val sharpSh = obtainBitmapShader(sharpBitmap, isSharp = true)
            sharpMatrix.reset()
            sharpMatrix.setScale(sharpScaleX, sharpScaleY)
            sharpMatrix.postTranslate(sharpOffsetX, sharpOffsetY)
            sharpSh.setLocalMatrix(sharpMatrix)

            shader.setInputShader("uSharp", sharpSh)
            shader.setFloatUniform("uBounds", lensLeft, lensTop, lensWidth, lensHeight)
            shader.setFloatUniform("uDensity", density)
            // 对齐 LiquidGlassStyle.lens：refraction -4.3, bevel 5.5, brightness dark 1.33 / light 1.0, dispersion ultra 6.5
            val scale = liftAmount.coerceIn(0f, 1f)
            shader.setFloatUniform(
                "uOptics",
                4.3f * scale,
                5.5f,
                if (isDark) 1f + 0.33f * scale else 1f,
                if (ultra) 6.5f * scale else 0f,
            )
            shader.setFloatUniform(
                "uRim",
                (if (isDark) 0.30f else 0.60f) * scale,
                1.1f,
                0.045f * scale,
                0.42f * scale,
            )
            shader
        } catch (_: Throwable) {
            null
        }
    }

    private fun obtainBitmapShader(bitmap: Bitmap, isSharp: Boolean): BitmapShader {
        if (isSharp) {
            val cached = sharpShaderRef
            if (cached != null && lastSharpBitmap === bitmap) return cached
            return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                sharpShaderRef = it
                lastSharpBitmap = bitmap
            }
        } else {
            val cached = hazeShaderRef
            if (cached != null && lastHazeBitmap === bitmap) return cached
            return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                hazeShaderRef = it
                lastHazeBitmap = bitmap
            }
        }
    }

    private fun compileSafe(source: String): RuntimeShader? = try {
        RuntimeShader(source)
    } catch (_: Throwable) {
        null
    }

    private fun redF(color: Int): Float = ((color ushr 16) and 0xFF) / 255f
    private fun greenF(color: Int): Float = ((color ushr 8) and 0xFF) / 255f
    private fun blueF(color: Int): Float = (color and 0xFF) / 255f

    companion object {
        fun tryCreate(): LiquidGlassAgslShader? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            return try {
                LiquidGlassAgslShader().takeIf { it.isReady }
            } catch (_: Throwable) {
                null
            }
        }

        // 底栏玻璃着色器：逐行对照 prism_ui/shaders/liquid_glass.frag (LiquidGlassStyle.pill)
        private const val BAR_AGSL = """
            uniform shader uSharp;
            uniform shader uHaze;
            uniform float2 uSize;
            uniform float uDensity;
            uniform float uHazeShare;
            uniform float4 uOptics;
            uniform float4 uTint;
            uniform float uBehindLuma;
            uniform float3 uRim;
            uniform float4 uGlow;

            float sdRoundBox(float2 p, float2 halfSize, float radius) {
                float2 q = abs(p) - halfSize + radius;
                return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
            }

            float2 roundBoxNormal(float2 p, float2 halfSize, float radius) {
                float2 q = abs(p) - halfSize + radius;
                float2 n;
                if (q.x > 0.0 && q.y > 0.0) {
                    float len = max(length(q), 0.0001);
                    n = q / len;
                } else if (q.x > q.y) {
                    n = float2(1.0, 0.0);
                } else {
                    n = float2(0.0, 1.0);
                }
                return float2(p.x < 0.0 ? -n.x : n.x, p.y < 0.0 ? -n.y : n.y);
            }

            half4 main(float2 fragCoord) {
                float invD = 1.0 / max(uDensity, 0.5);
                float2 sizeDp = uSize * invD;
                float2 halfDp = sizeDp * 0.5;
                float halfMinor = min(halfDp.x, halfDp.y);
                float2 p = fragCoord * invD - halfDp;
                float sd = sdRoundBox(p, halfDp, halfMinor);
                if (sd > 0.5) {
                    return half4(0.0);
                }
                float coverage = clamp(0.5 - sd * uDensity, 0.0, 1.0);
                float inset = max(-sd, 0.0);
                float2 normal = roundBoxNormal(p, halfDp, halfMinor);

                // 边缘环形斜面折射挤压
                float bevel = max(min(uOptics.y, halfMinor * 0.5), 0.01);
                float rise = 1.0 - clamp(inset / bevel, 0.0, 1.0);
                float depth = min(uOptics.x, halfMinor) * (1.0 - sqrt(max(0.0, 1.0 - rise * rise)));
                float2 samplePt = clamp(fragCoord - normal * depth * uDensity, float2(0.5), uSize - float2(0.5));

                // 28% 清晰 + 72% 宽雾混合
                half4 sharpC = uSharp.eval(samplePt);
                half4 hazeC = uHaze.eval(samplePt);
                float3 baseRgb = mix(float3(sharpC.rgb), float3(hazeC.rgb), uHazeShare);

                // 饱和度提升
                float3 kLuma = float3(0.2126, 0.7152, 0.0722);
                float luma = dot(baseRgb, kLuma);
                float3 color = clamp(mix(float3(luma), baseRgb, uOptics.z), float3(0.0), float3(1.0));

                // 背景亮度自适应对比度染色 clash
                float contrast = uOptics.w;
                float tintLuma = dot(uTint.rgb, kLuma);
                float dir = contrast >= 0.0 ? 1.0 : -1.0;
                float clash = clamp((dir * (tintLuma - uBehindLuma) - 0.3) / 0.5, 0.0, 1.0);
                float cover = uTint.a + (1.0 - uTint.a) * clash * abs(contrast);
                float3 glass = color * (1.0 - cover) + uTint.rgb * cover;

                // 法线驱动上下缘镜面高光（tab bar 曲线：normal.y * normal.y）
                float kLine = 0.67;
                float within = max(inset - kLine, 0.0);
                float facing = normal.y * normal.y;
                float band = clamp(1.0 - within / max(uRim.y, 0.1), 0.0, 1.0);
                float shine = min(uRim.x * facing * band, 1.0);
                glass += (float3(1.0) - glass) * shine;

                // 浅色 0.67dp 外缘极细暗线（深色 uRim.z == 0）
                if (uRim.z > 0.0) {
                    float lineMask = clamp((kLine - inset) * uDensity + 0.5, 0.0, 1.0);
                    float3 dark = max(baseRgb - float3(0.298), 0.22 * baseRgb);
                    glass = mix(glass, mix(baseRgb, dark, uRim.z), lineMask);
                }

                // 手指触控光晕扩散（LiquidGlass.glow）
                if (uGlow.z > 0.001) {
                    float2 toGlow = fragCoord - uGlow.xy;
                    float reach2 = max(uGlow.w * uGlow.w, 1.0);
                    float falloff = exp(-dot(toGlow, toGlow) / reach2);
                    glass += uGlow.z * mix(falloff, 1.0, 0.70);
                }

                glass = clamp(glass, float3(0.0), float3(1.0));
                return half4(glass * coverage, coverage);
            }
        """

        // 抬升水滴透镜着色器：逐行对照 prism_ui/shaders/liquid_glass.frag (LiquidGlassStyle.lens)
        private const val LENS_AGSL = """
            uniform shader uSharp;
            uniform float4 uBounds;
            uniform float uDensity;
            uniform float4 uOptics;
            uniform float4 uRim;

            float sdRoundBox(float2 p, float2 halfSize, float radius) {
                float2 q = abs(p) - halfSize + radius;
                return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
            }

            float2 roundBoxNormal(float2 p, float2 halfSize, float radius) {
                float2 q = abs(p) - halfSize + radius;
                float2 n;
                if (q.x > 0.0 && q.y > 0.0) {
                    float len = max(length(q), 0.0001);
                    n = q / len;
                } else if (q.x > q.y) {
                    n = float2(1.0, 0.0);
                } else {
                    n = float2(0.0, 1.0);
                }
                return float2(p.x < 0.0 ? -n.x : n.x, p.y < 0.0 ? -n.y : n.y);
            }

            half4 main(float2 fragCoord) {
                float invD = 1.0 / max(uDensity, 0.5);
                float2 sizeDp = uBounds.zw * invD;
                float2 halfDp = sizeDp * 0.5;
                float halfMinor = min(halfDp.x, halfDp.y);
                float2 localDp = (fragCoord - uBounds.xy) * invD - halfDp;
                float sd = sdRoundBox(localDp, halfDp, halfMinor);
                if (sd > 0.5) {
                    return half4(0.0);
                }
                float coverage = clamp(0.5 - sd * uDensity, 0.0, 1.0);
                float inset = max(-sd, 0.0);
                float2 normal = roundBoxNormal(localDp, halfDp, halfMinor);

                // 反向外折：沿法线向外采样，营造饱满凸透镜水滴边缘
                float bevel = max(min(uOptics.y, halfMinor * 0.5), 0.01);
                float2 shiftPx = normal * (uOptics.x * smoothstep(0.0, bevel, inset) * (1.0 - smoothstep(bevel, halfMinor, inset)) * uDensity);
                float2 baseCoord = fragCoord + shiftPx;
                half4 midSample = uSharp.eval(baseCoord);
                float3 color = float3(midSample.rgb);

                // ultra 档红蓝色散（沿法线切向分离）
                float dispersion = uOptics.w;
                if (dispersion > 0.05 && inset < 10.0) {
                    float band = 0.6 + 0.4 * abs(normal.y) * max(1.0 - inset / 7.0, 0.0);
                    float fall = 1.0 - smoothstep(7.0, 10.0, inset);
                    float2 partPx = float2(normal.y, normal.x) * (0.5 * dispersion * band * fall * uDensity);
                    float r = float(uSharp.eval(baseCoord + partPx).r);
                    float b = float(uSharp.eval(baseCoord - partPx).b);
                    color = float3(r, color.g, b);
                }

                // 深色提亮 1.33x + 两端轻微压暗
                color *= uOptics.z;
                color *= 1.0 - uRim.z * abs(normal.x) * exp(-inset / 3.0);

                // 顶部/底部透镜高光
                float kLine = 0.67;
                float within = max(inset - kLine, 0.0);
                float facing = smoothstep(0.65, 0.95, abs(normal.y));
                float band = clamp(1.0 - within / max(uRim.y, 0.1), 0.0, 1.0);
                float shine = min(uRim.x * facing * band, 1.0);
                color += (float3(1.0) - color) * shine;

                // 外缘极细暗线
                float lineMask = clamp((kLine - inset) * uDensity + 0.5, 0.0, 1.0);
                float3 dark = max(float3(midSample.rgb) - float3(0.298), 0.22 * float3(midSample.rgb));
                color = mix(color, mix(float3(midSample.rgb), dark, uRim.w), lineMask);

                color = clamp(color, float3(0.0), float3(1.0));
                return half4(color * coverage, coverage);
            }
        """
    }
}
