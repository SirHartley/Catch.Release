package catchrelease.rendering.plugins;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import org.dark.shaders.util.ShaderLib;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.util.vector.Vector2f;

import java.io.IOException;

public final class PondTearRenderer {

    // every scroll speed in pond_tear_fragment.shader is a multiple of 1 / TIME_PERIOD, so the wrap has no seam
    public static final float TIME_PERIOD = 5000f;

    // the quad overhangs the mask so the glow and embers have room outside the edge
    private static final float QUAD_SCALE = 1.3f;

    private static boolean attempted = false;
    private static int program = 0;
    private static int uAlphaMult = -1;
    private static int uMaskSize = -1;
    private static int uMaskTexScale = -1;
    private static int uTime = -1;
    private static int uBurn = -1;
    private static int uHeat = -1;
    private static int uPxUnit = -1;
    private static int uParallax = -1;
    private static int uMaskOnly = -1;
    private static int uSoft = -1;
    private static int uSeed = -1;

    private PondTearRenderer() {
    }

    public static boolean isReady() {
        ensureShader();
        return program != 0;
    }

    // soft 1 keeps the mask's own soft edge and draws only the fill, soft 0 cuts the torn edge
    public static void render(SpriteAPI mask,
                              SpriteAPI noise,
                              SpriteAPI far,
                              SpriteAPI cloud,
                              Vector2f center,
                              float maskSize,
                              float alphaMult,
                              float time,
                              float burn,
                              float heat,
                              float pxUnit,
                              float parallaxX,
                              float parallaxY,
                              float soft,
                              float seedX,
                              float seedY) {
        if (maskSize <= 0f || alphaMult <= 0f || !isReady()) return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT);

        GL20.glUseProgram(program);
        GL20.glUniform1f(uAlphaMult, alphaMult);
        GL20.glUniform1f(uHeat, heat);
        GL20.glUniform2f(uParallax, parallaxX, parallaxY);
        GL20.glUniform1f(uMaskOnly, 0f);
        GL20.glUniform1f(uSoft, soft);
        setEdgeUniforms(mask, maskSize, time, burn, pxUnit, seedX, seedY);

        bindTiled(GL13.GL_TEXTURE3, cloud);
        bindTiled(GL13.GL_TEXTURE2, far);
        bindEdgeTextures(mask, noise);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

        drawQuad(center, maskSize);

        GL20.glUseProgram(0);
        GL11.glPopAttrib();
    }

    // draws opaque fragments inside the animated edge and nothing outside, for Stencil.beginDepthMaskWrite
    public static void renderMask(SpriteAPI mask,
                                  SpriteAPI noise,
                                  Vector2f center,
                                  float maskSize,
                                  float time,
                                  float burn,
                                  float pxUnit,
                                  float seedX,
                                  float seedY) {
        if (maskSize <= 0f || !isReady()) return;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT);

        GL20.glUseProgram(program);
        GL20.glUniform1f(uAlphaMult, 1f);
        GL20.glUniform1f(uHeat, 0f);
        GL20.glUniform2f(uParallax, 0f, 0f);
        GL20.glUniform1f(uMaskOnly, 1f);
        GL20.glUniform1f(uSoft, 0f);
        setEdgeUniforms(mask, maskSize, time, burn, pxUnit, seedX, seedY);

        bindEdgeTextures(mask, noise);

        drawQuad(center, maskSize);

        GL20.glUseProgram(0);
        GL11.glPopAttrib();
    }

    private static void setEdgeUniforms(SpriteAPI mask, float maskSize, float time, float burn, float pxUnit,
                                        float seedX, float seedY) {
        GL20.glUniform1f(uMaskSize, maskSize);
        GL20.glUniform2f(uMaskTexScale, mask.getTextureWidth(), mask.getTextureHeight());
        GL20.glUniform1f(uTime, time);
        GL20.glUniform1f(uBurn, burn);
        GL20.glUniform1f(uPxUnit, pxUnit);
        GL20.glUniform2f(uSeed, seedX, seedY);
    }

    private static void bindEdgeTextures(SpriteAPI mask, SpriteAPI noise) {
        bindTiled(GL13.GL_TEXTURE1, noise);

        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        mask.bindTexture();
    }

    private static void bindTiled(int unit, SpriteAPI sprite) {
        GL13.glActiveTexture(unit);
        sprite.bindTexture();
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
    }

    private static void drawQuad(Vector2f center, float maskSize) {
        float half = maskSize * QUAD_SCALE * 0.5f;
        float uv0 = 0.5f - QUAD_SCALE * 0.5f;
        float uv1 = 0.5f + QUAD_SCALE * 0.5f;

        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(uv0, uv0);
        GL11.glVertex2f(center.x - half, center.y - half);
        GL11.glTexCoord2f(uv1, uv0);
        GL11.glVertex2f(center.x + half, center.y - half);
        GL11.glTexCoord2f(uv1, uv1);
        GL11.glVertex2f(center.x + half, center.y + half);
        GL11.glTexCoord2f(uv0, uv1);
        GL11.glVertex2f(center.x - half, center.y + half);
        GL11.glEnd();
    }

    private static void ensureShader() {
        if (attempted) return;
        attempted = true;

        final String vert;
        final String frag;

        try {
            vert = Global.getSettings().loadText("data/catchrelease/shaders/masked_warp_vertex.shader");
            frag = Global.getSettings().loadText("data/catchrelease/shaders/pond_tear_fragment.shader");
        } catch (IOException e) {
            throw new RuntimeException("Shaders not found: Catch.Release", e);
        }

        program = ShaderLib.loadShader(vert, frag);
        if (program == 0) return;

        GL20.glUseProgram(program);

        uAlphaMult = GL20.glGetUniformLocation(program, "alphaMult");
        uMaskSize = GL20.glGetUniformLocation(program, "maskSize");
        uMaskTexScale = GL20.glGetUniformLocation(program, "maskTexScale");
        uTime = GL20.glGetUniformLocation(program, "time");
        uBurn = GL20.glGetUniformLocation(program, "burn");
        uHeat = GL20.glGetUniformLocation(program, "heat");
        uPxUnit = GL20.glGetUniformLocation(program, "pxUnit");
        uParallax = GL20.glGetUniformLocation(program, "parallax");
        uMaskOnly = GL20.glGetUniformLocation(program, "maskOnly");
        uSoft = GL20.glGetUniformLocation(program, "soft");
        uSeed = GL20.glGetUniformLocation(program, "seed");

        GL20.glUniform1i(GL20.glGetUniformLocation(program, "maskTex"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "noiseTex"), 1);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "farTex"), 2);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "cloudTex"), 3);

        GL20.glUseProgram(0);
    }
}
