package com.telegramyou.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader

/** Two Gaussian passes with the widest kernel at the top of the chat. */
@androidx.annotation.RequiresApi(MATERIAL_GLASS_MIN_SDK)
internal class GlassTopBlur {
    private val horizontal = RuntimeShader(SHADER)
    private val vertical = RuntimeShader(SHADER)
    private var effect: RenderEffect? = null
    private var lastWidth = 0f
    private var lastCaptureHeight = 0f
    private var lastFadeHeight = 0f
    private var lastRadius = 0f

    fun effect(width: Float, captureHeight: Float, fadeHeight: Float, radius: Float): RenderEffect {
        if (width != lastWidth || captureHeight != lastCaptureHeight ||
            fadeHeight != lastFadeHeight || radius != lastRadius || effect == null
        ) {
            val xPass = configure(horizontal, width, captureHeight, fadeHeight, radius, 1f, 0f)
            val yPass = configure(vertical, width, captureHeight, fadeHeight, radius, 0f, 1f)
            effect = RenderEffect.createChainEffect(yPass, xPass)
            lastWidth = width
            lastCaptureHeight = captureHeight
            lastFadeHeight = fadeHeight
            lastRadius = radius
        }
        return checkNotNull(effect)
    }

    private fun configure(
        shader: RuntimeShader,
        width: Float,
        captureHeight: Float,
        fadeHeight: Float,
        radius: Float,
        x: Float,
        y: Float,
    ): RenderEffect {
        shader.setFloatUniform("bounds", width, captureHeight)
        shader.setFloatUniform("fadeHeight", fadeHeight)
        shader.setFloatUniform("maxRadius", radius)
        shader.setFloatUniform("axis", x, y)
        return RenderEffect.createRuntimeShaderEffect(shader, "background")
    }
}

private val SHADER = """
    uniform shader background;
    uniform float2 bounds;
    uniform float fadeHeight;
    uniform float maxRadius;
    uniform float2 axis;

    half4 main(float2 p) {
        float strength = 1.0 - smoothstep(fadeHeight * 0.35, fadeHeight, p.y);
        float radius = maxRadius * strength;
        if (radius < 0.5) return background.eval(p);

        half4 color = half4(0.0);
        half totalWeight = 0.0;
        for (int i = -10; i <= 10; ++i) {
            float t = float(i) / 10.0;
            half weight = half(exp(-3.125 * t * t));
            float2 uv = clamp(p + axis * (t * radius), float2(0.5), bounds - float2(0.5));
            color += background.eval(uv) * weight;
            totalWeight += weight;
        }
        return color / totalWeight;
    }
""".trimIndent()
