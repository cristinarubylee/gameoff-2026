package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.GdxRuntimeException;


public class TiltShiftFilter {
    private static final float DEFAULT_FOCUS_HALF_HEIGHT = 0.08f, DEFAULT_FALLOFF = 0.3f, DEFAULT_MAX_RADIUS = 5f;

    /** Half the height of the fully sharp band, as a fraction of the screen height (0 - 0.5). */
    public float focusHalfHeight = DEFAULT_FOCUS_HALF_HEIGHT;
    /** How far (as a fraction of screen height) it takes to go from sharp to full blur. */
    public float falloff = DEFAULT_FALLOFF;
    /** Blur radius at full blur, in buffer texels (sprite pixels). */
    public float maxRadius = DEFAULT_MAX_RADIUS;

    private final ShaderProgram shader;

    private static final String VERT =
        "attribute vec4 a_position;\n" +
            "attribute vec4 a_color;\n" +
            "attribute vec2 a_texCoord0;\n" +
            "uniform mat4 u_projTrans;\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_texCoords;\n" +
            "void main() {\n" +
            "    v_color = a_color;\n" +
            "    v_color.a = v_color.a * (255.0 / 254.0);\n" +
            "    v_texCoords = a_texCoord0;\n" +
            "    gl_Position = u_projTrans * a_position;\n" +
            "}\n";

    private static final String FRAG =
        "#ifdef GL_ES\n" +
            "precision highp float;\n" +
            "#endif\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_texCoords;\n" +
            "uniform sampler2D u_texture;\n" +
            "uniform vec2 u_texSize;\n" + // buffer size in pixels
            "uniform float u_cropV;\n" + // fraction of the buffer's height cropped off each of top/bottom
            "uniform float u_focusHalf;\n" +
            "uniform float u_falloff;\n" +
            "uniform float u_maxRadius;\n" +
            PixelUpscaleFilter.SHARP_UV_GLSL + // declares u_scale and sharpUV()
            "const int SAMPLES = 24;\n" +
            "const float GOLDEN = 2.39996323;\n" +
            "void main() {\n" +
            "    vec2 uv = v_texCoords;\n" +
            // 0 = bottom of the visible window, 1 = top (v grows upward for the flipped blit)
            "    float y01 = (uv.y - u_cropV) / (1.0 - 2.0 * u_cropV);\n" +
            "    float d = abs(y01 - 0.5);\n" +
            "    float b = smoothstep(u_focusHalf, u_focusHalf + u_falloff, d);\n" +
            // sharp bilinear: crisp pixels at any scale, so the sharp band stays crisp
            "    vec3 crisp = texture2D(u_texture, sharpUV(uv, u_texSize)).rgb;\n" +
            "    if (b <= 0.0) {\n" +
            "        gl_FragColor = vec4(crisp, 1.0) * v_color;\n" +
            "        return;\n" +
            "    }\n" +
            "    float radius = b * u_maxRadius;\n" +
            "    vec3 sum = vec3(0.0);\n" +
            "    for (int i = 0; i < SAMPLES; i++) {\n" +
            "        float fi = float(i) + 0.5;\n" +
            "        float r = sqrt(fi / float(SAMPLES));\n" +
            "        float ang = fi * GOLDEN;\n" +
            "        vec2 off = vec2(cos(ang), sin(ang)) * r * radius / u_texSize;\n" +
            "        sum += texture2D(u_texture, uv + off).rgb;\n" +
            "    }\n" +
            "    vec3 blurred = sum / float(SAMPLES);\n" +
            // ease from the crisp pixel look into the blur so the band edge doesn't pop
            "    float w = smoothstep(0.0, 0.25, b);\n" +
            "    gl_FragColor = vec4(mix(crisp, blurred, w), 1.0) * v_color;\n" +
            "}\n";

    public TiltShiftFilter() {
        ShaderProgram.pedantic = false; // don't throw on uniforms the compiler optimized away
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new GdxRuntimeException("Tilt-shift shader failed to compile:\n" + shader.getLog());
        }
    }

    public ShaderProgram getShader() {
        return shader;
    }

    /** The filter is shared by every screen, so each one starts from the same settings (a level can leave it mid-fade). */
    public void resetDefaults() {
        focusHalfHeight = DEFAULT_FOCUS_HALF_HEIGHT;
        falloff = DEFAULT_FALLOFF;
        maxRadius = DEFAULT_MAX_RADIUS;
    }

    /**
     * Call after batch.begin() (that's when the shader gets bound).
     * @param fboW buffer width in pixels
     * @param fboH buffer height in pixels
     * @param cropV fraction of the buffer height that is cropped off the top and bottom of the window
     * @param scale window pixels per buffer pixel (may be fractional)
     */
    public void setUniforms(int fboW, int fboH, float cropV, float scale) {
        shader.setUniformf("u_texSize", fboW, fboH);
        shader.setUniformf("u_scale", scale);
        shader.setUniformf("u_sharp", PixelUpscaleFilter.SHARPNESS);
        shader.setUniformf("u_cropV", cropV);
        shader.setUniformf("u_focusHalf", focusHalfHeight);
        shader.setUniformf("u_falloff", falloff);
        shader.setUniformf("u_maxRadius", maxRadius);
    }

    public void dispose() {
        shader.dispose();
    }
}
