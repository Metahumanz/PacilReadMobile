package com.metahumanz.pacilread.ui

import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/** Popup optics. Independent of the dock's sliding selection lens. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object GlassPanelShader {
    fun prepare(
        shader: RuntimeShader, detail: BitmapShader, haze: BitmapShader,
        width: Float, height: Float, density: Float, radius: Float, tint: Int,
        style: GlassPanelStyle, dark: Boolean, ultra: Boolean,
    ) {
        detail.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        haze.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        shader.setInputShader("detail", detail)
        shader.setInputShader("haze", haze)
        shader.setFloatUniform("shape", width / density, height / density, radius, density)
        shader.setFloatUniform("tint", Color.red(tint) / 255f, Color.green(tint) / 255f,
            Color.blue(tint) / 255f, Color.alpha(tint) / 255f)
        val dispersion = if (style.softBevel) 0f else .72f
        shader.setFloatUniform("material", style.bevel, style.haze, if (ultra) dispersion * 1.5f else dispersion,
            if (dark) 1f else 0f)
        shader.setFloatUniform("rimScale", style.rimStrength)
    }

    // Based on the circular bevel, two scene samples and directional rim in FlClash's
    // prism_ui. Dense type needs a clearer lip and a quieter face than a coloured icon.
    const val SOURCE = """
        uniform shader detail;
        uniform shader haze;
        uniform float4 shape;
        uniform float4 tint;
        uniform float4 material;
        uniform float rimScale;
        uniform float3 pose;
        uniform float4 plate;
        uniform float4 bubble;
        uniform float2 transition;

        half4 main(float2 xy) {
            bool expanding = plate.z > 0.;
            float2 halfSize = expanding ? plate.zw : shape.xy * .5;
            float2 p = xy / shape.w - (expanding ? plate.xy : halfSize);
            float minor = min(halfSize.x, halfSize.y);
            float radius = min(expanding ? transition.x : shape.z, minor);
            float2 q = abs(p) - halfSize + radius;
            float2 corner = max(q, float2(0.));
            float arc = length(corner);
            float edge = radius - arc - min(max(q.x, q.y), 0.);
            float2 normal = (arc > .001 ? corner / arc :
                (q.x > q.y ? float2(1., 0.) : float2(0., 1.))) * sign(p);
            float alpha = 1.;
            if (expanding) {
                // Blend the signed distances before shading, so the two lobes have
                // one continuous rim and refract the same, stationary background.
                float2 relative = xy / shape.w - bubble.xy;
                float len = length(relative);
                float circle = bubble.z - len;
                float amount = clamp(.5 + .5 * (circle - edge) / max(.001, bubble.w), 0., 1.);
                edge = mix(edge, circle, amount) + bubble.w * amount * (1. - amount);
                if (edge * shape.w < -.5) return half4(0.);
                alpha = clamp(edge * shape.w + .5, 0., 1.);
                normal = mix(normal, relative / max(.001, len), amount);
                normal /= max(.001, length(normal));
            }
            edge = max(0., edge);
            float bevel = max(.1, min(material.x, minor * .5));
            float2 point = expanding ? xy / shape.w : p * pose.x + halfSize + pose.yz;
            float motion = min(1., abs(1. - pose.x) * 3.125 + length(pose.yz) / 18.);
            float3 luma = float3(.2126, .7152, .0722);
            float dark = material.w;
            float3 face = float3(haze.eval(point * shape.w).rgb);
            float mismatch = (dot(tint.rgb, luma) - dot(face, luma)) * (1. - 2. * dark);
            float cover = mix(tint.a, 1., smoothstep(.26, .83, mismatch) * .7);
            float lip = 0.;
            float3 scene;
            if (edge < bevel) {
                float rise = 1. - edge / bevel;
                float depth = min(60., minor) * (1. - sqrt(max(0., 1. - rise * rise)));
                float2 bent = (point - normal * depth * (1. + motion * .20)) * shape.w;
                lip = 1. - smoothstep(.08, .87, edge / bevel);
                float2 part = (normal.yx * .75 + normal * .25) * material.z *
                    (1. + .55 * motion) * lip * shape.w;
                if (material.z == 0.) {
                    // Menu edges bend the blurred image. Do not lens text and icons
                    // into sharp black marks along the perimeter of a menu row.
                    scene = float3(haze.eval(bent).rgb);
                    cover *= 1. - .16 * lip;
                } else {
                    float3 clear = float3(detail.eval(bent + part).r, detail.eval(bent).g,
                        detail.eval(bent - part).b);
                    scene = mix(clear, float3(haze.eval(bent).rgb), mix(material.y, .16, lip));
                    cover = mix(cover, cover * .52, lip);
                }
            } else {
                scene = mix(float3(detail.eval(point * shape.w).rgb), face, material.y);
            }

            float light = dot(scene, luma);
            float saturation = mix(1.18, 1.24, lip);
            float3 body = mix(float3(light), scene, saturation);
            body *= 1. + (.066 + .12 * dark) * (1. - lip);
            float3 glass = mix(body, tint.rgb, cover);
            if (edge < bevel) {
                // Two opposing light sources. A narrow white reflection and a longer
                // falloff give the edge thickness even on a blank page.
                float facing = dot(normal, float2(-.47 + .34 * motion, -.88));
                float shine = pow(abs(facing), 4.);
                float side = abs(normal.x);
                float band = 1. - smoothstep(.72, 2.25, edge);
                float tail = 1. - smoothstep(.65, 6.7, edge);
                float inner = smoothstep(.4, 1.8, edge) * (1. - smoothstep(2., 7.5, edge));
                float rim = rimScale;
                glass *= 1. - inner * (.032 + .05 * side) * (1. - .84 * shine) * rim;
                float flash = band * (.24 + .42 * shine) + tail * (.055 + .10 * shine);
                glass += ((float3(1.) - glass) * flash + float3(.12 * shine * tail)) * rim;
                float line = clamp((.64 - edge) * shape.w + .5, 0., 1.);
                float3 stroke = mix(face * (.87 - .21 * side), face * .62 + .18, dark);
                glass = mix(glass, stroke, line * .84);
            }
            if (expanding) {
                float3 lens = mix(face, tint.rgb, .64) + (.04 * dark - .016);
                float reflection = pow(abs(normal.y), 3.) * (1. - smoothstep(1.1, 2.4, edge));
                lens += reflection * (.06 + .16 * dark);
                float line = clamp((.62 - edge) * shape.w + .5, 0., 1.);
                float3 edgeColor = mix(float3(0.), float3(1.), dark);
                lens = mix(lens, edgeColor, line * (.08 + .19 * abs(normal.x)));
                glass = mix(lens, glass, transition.y);
            }
            return half4(clamp(glass, float3(0.), float3(1.)) * alpha, alpha);
        }
    """
}
