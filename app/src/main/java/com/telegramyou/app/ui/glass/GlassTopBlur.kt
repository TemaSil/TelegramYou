package com.telegramyou.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader

/** Samples a wider area at the top, then tapers to the unfiltered backdrop. */
internal class GlassTopBlur {
    private val shader = RuntimeShader(
        """
        uniform shader background;
        uniform float height;
        uniform float maxRadius;

        half4 sampleAt(float2 p) {
            return background.eval(float2(p.x, max(0.5, p.y)));
        }

        half4 main(float2 p) {
            float strength = 1.0 - smoothstep(height * 0.35, height, p.y);
            float r = maxRadius * strength;
            half4 blur = sampleAt(p) * 0.20;
            blur += sampleAt(p + float2(-r, 0.0)) * 0.12;
            blur += sampleAt(p + float2(r, 0.0)) * 0.12;
            blur += sampleAt(p + float2(0.0, -r)) * 0.12;
            blur += sampleAt(p + float2(0.0, r)) * 0.12;
            blur += sampleAt(p + float2(-r, -r) * 0.7) * 0.08;
            blur += sampleAt(p + float2(r, -r) * 0.7) * 0.08;
            blur += sampleAt(p + float2(-r, r) * 0.7) * 0.08;
            blur += sampleAt(p + float2(r, r) * 0.7) * 0.08;
            return blur;
        }
        """.trimIndent()
    )
    private var effect: RenderEffect? = null
    private var lastHeight = 0f
    private var lastRadius = 0f

    fun effect(height: Float, radius: Float): RenderEffect {
        if (height != lastHeight || radius != lastRadius || effect == null) {
            shader.setFloatUniform("height", height)
            shader.setFloatUniform("maxRadius", radius)
            lastHeight = height
            lastRadius = radius
            effect = RenderEffect.createRuntimeShaderEffect(shader, "background")
        }
        return checkNotNull(effect)
    }
}
