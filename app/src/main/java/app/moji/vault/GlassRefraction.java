package app.moji.vault;

import android.annotation.TargetApi;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;

/**
 * Rounded-edge refraction adapted from Liquid Glass Android by Max Shevyakov.
 * The original MIT license is included in assets/licenses.
 */
@TargetApi(33)
final class GlassRefraction {
    private static final String SHADER = """
            uniform shader backdrop;
            uniform float2 panelOrigin;
            uniform float2 panelSize;
            uniform float cornerRadius;
            uniform float edgeWidth;
            uniform float refractionAmount;

            float roundedDistance(float2 point, float2 halfSize, float radius) {
                float2 delta = abs(point) - (halfSize - float2(radius));
                return length(max(delta, 0.0)) + min(max(delta.x, delta.y), 0.0) - radius;
            }

            float2 roundedNormal(float2 point, float2 halfSize, float radius) {
                float2 corner = abs(point) - (halfSize - float2(radius));
                if (corner.x >= 0.0 && corner.y >= 0.0) {
                    return sign(point) * corner / max(length(corner), 0.0001);
                }
                if (corner.x > corner.y) {
                    return float2(sign(point.x), 0.0);
                }
                return float2(0.0, sign(point.y));
            }

            half4 main(float2 position) {
                float2 halfSize = panelSize * 0.5;
                float2 centered = position - panelOrigin - halfSize;
                float distance = roundedDistance(centered, halfSize, cornerRadius);
                if (distance > 0.0 || distance < -edgeWidth) {
                    return backdrop.eval(position);
                }

                float edge = clamp(1.0 + distance / edgeWidth, 0.0, 1.0);
                float curve = 1.0 - sqrt(max(0.0, 1.0 - edge * edge));
                float2 normal = roundedNormal(centered, halfSize, cornerRadius);
                return backdrop.eval(position + normal * (curve * refractionAmount));
            }
            """;

    private final RuntimeShader shader = new RuntimeShader(SHADER);

    RenderEffect apply(RenderEffect backdrop, float margin, float width, float height,
                       float corner, float edge, float amount) {
        shader.setFloatUniform("panelOrigin", margin, margin);
        shader.setFloatUniform("panelSize", width, height);
        shader.setFloatUniform("cornerRadius", Math.min(corner, Math.min(width, height) / 2f));
        shader.setFloatUniform("edgeWidth", Math.max(edge, 0.5f));
        shader.setFloatUniform("refractionAmount", amount);
        RenderEffect lens = RenderEffect.createRuntimeShaderEffect(shader, "backdrop");
        return RenderEffect.createChainEffect(lens, backdrop);
    }
}
