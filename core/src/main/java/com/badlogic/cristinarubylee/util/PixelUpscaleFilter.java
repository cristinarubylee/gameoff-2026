package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.GdxRuntimeException;

public class PixelUpscaleFilter {
    static final String SHARP_UV_GLSL =
        "uniform float u_scale;\n" + // window pixels per buffer pixel
            "uniform float u_sharp;\n" + // see SHARPNESS
            "vec2 sharpUV(vec2 uv, vec2 texSize) {\n" +
            "    if (u_scale <= 1.0) return uv;\n" + // shrinking: nothing to keep crisp
            // The blend band along each pixel edge is 1 / s screen pixels wide, so a bigger s is a thinner band
            "    float s = u_scale * max(u_sharp, 1.0);\n" +
            "    vec2 texel = uv * texSize;\n" +
            "    vec2 d = fract(texel) - 0.5;\n" + // distance from the texel center, -0.5 to 0.5
            // inside this range the whole stretch of screen pixels samples the exact texel center
            "    float range = 0.5 - 0.5 / s;\n" +
            "    vec2 f = (d - clamp(d, vec2(-range), vec2(range))) * s + 0.5;\n" +
            "    return (floor(texel) + f) / texSize;\n" +
            "}\n";

    public static float SHARPNESS = 1.5f;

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
            SHARP_UV_GLSL +
            "void main() {\n" +
            "    gl_FragColor = texture2D(u_texture, sharpUV(v_texCoords, u_texSize)) * v_color;\n" +
            "}\n";

    private final ShaderProgram shader;

    public PixelUpscaleFilter() {
        ShaderProgram.pedantic = false; // don't throw on uniforms the compiler optimized away
        shader = new ShaderProgram(VERT, FRAG);
        if (!shader.isCompiled()) {
            throw new GdxRuntimeException("Pixel upscale shader failed to compile:\n" + shader.getLog());
        }
    }

    public ShaderProgram getShader() {
        return shader;
    }

    /**
     * Call after batch.begin() (that's when the shader gets bound).
     * @param fboW buffer width in pixels
     * @param fboH buffer height in pixels
     * @param scale window pixels per buffer pixel
     */
    public void setUniforms(int fboW, int fboH, float scale) {
        shader.setUniformf("u_texSize", fboW, fboH);
        shader.setUniformf("u_scale", scale);
        shader.setUniformf("u_sharp", SHARPNESS);
    }

    public void dispose() {
        shader.dispose();
    }
}
