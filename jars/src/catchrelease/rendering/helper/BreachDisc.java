package catchrelease.rendering.helper;

import com.fs.starfarer.api.graphics.SpriteAPI;
import org.lwjgl.opengl.GL11;

import java.awt.Color;

// the round breach, shared by the campaign lamp and the Monstrance's combat lights
public final class BreachDisc {

    public static final int RINGS = 4;
    public static final int SEGMENTS = 48;

    private BreachDisc() {
    }

    // the fill tiles at one texel per world unit, offset by uOff and vOff in texture units
    public static void drawFill(float x, float y, float radius, SpriteAPI fill, float uOff, float vOff, float alpha) {
        drawFill(x, y, radius, fill, uOff, vOff, alpha, 0f, 0f);
    }

    // core is the share of the radius held at full alpha; glow adds the fill again, additive, at that share of alpha
    public static void drawFill(float x, float y, float radius, SpriteAPI fill, float uOff, float vOff, float alpha,
                                float core, float glow) {
        if (radius <= 0f || alpha <= 0f) return;
        float fillSizeWorld = fill.getWidth();

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_TEXTURE_BIT);

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        fill.bindTexture();

        // world-coordinate uvs run past [0,1], so the texture has to tile
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        emitDisc(x, y, radius, fillSizeWorld, uOff, vOff, alpha, core);

        if (glow > 0f) {
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            emitDisc(x, y, radius, fillSizeWorld, uOff, vOff, alpha * glow, core);
        }

        GL11.glPopAttrib();
    }

    // an additive band that peaks at the radius and fades to nothing a width to either side
    public static void drawRim(float x, float y, float radius, float width, Color color, float alpha) {
        if (radius <= 0f || width <= 0f || alpha <= 0f) return;

        float r = color.getRed() / 255f;
        float g = color.getGreen() / 255f;
        float b = color.getBlue() / 255f;
        float inner = Math.max(0f, radius - width);
        float outer = radius + width;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);

        emitBand(x, y, inner, radius, r, g, b, 0f, alpha);
        emitBand(x, y, radius, outer, r, g, b, alpha, 0f);

        GL11.glPopAttrib();
    }

    public static float falloff(float t) {
        float inBeam = 1f - t;
        return inBeam * inBeam;
    }

    // annuli, not one fan, so alpha falls off along a curve
    private static void emitDisc(float x, float y, float radius, float fillSizeWorld, float uOff, float vOff,
                                 float alpha, float core) {
        if (core > 0f) emitAnnulus(x, y, 0f, radius * core, fillSizeWorld, uOff, vOff, alpha, alpha);

        for (int ring = 0; ring < RINGS; ring++) {
            float tInner = ring / (float) RINGS;
            float tOuter = (ring + 1) / (float) RINGS;

            emitAnnulus(x, y, radius * (core + (1f - core) * tInner), radius * (core + (1f - core) * tOuter),
                    fillSizeWorld, uOff, vOff, falloff(tInner) * alpha, falloff(tOuter) * alpha);
        }
    }

    private static void emitAnnulus(float x, float y, float from, float to, float fillSizeWorld, float uOff, float vOff,
                                    float alphaFrom, float alphaTo) {
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        for (int seg = 0; seg <= SEGMENTS; seg++) {
            double angle = 2.0 * Math.PI * seg / SEGMENTS;
            float dx = (float) Math.cos(angle);
            float dy = (float) Math.sin(angle);

            emitFill(x + dx * from, y + dy * from, fillSizeWorld, uOff, vOff, alphaFrom);
            emitFill(x + dx * to, y + dy * to, fillSizeWorld, uOff, vOff, alphaTo);
        }
        GL11.glEnd();
    }

    private static void emitFill(float x, float y, float fillSizeWorld, float uOff, float vOff, float alpha) {
        GL11.glColor4f(1f, 1f, 1f, alpha);
        GL11.glTexCoord2f(x / fillSizeWorld + uOff, y / fillSizeWorld + vOff);
        GL11.glVertex2f(x, y);
    }

    private static void emitBand(float x, float y, float from, float to, float r, float g, float b,
                                 float alphaFrom, float alphaTo) {
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        for (int seg = 0; seg <= SEGMENTS; seg++) {
            double angle = 2.0 * Math.PI * seg / SEGMENTS;
            float dx = (float) Math.cos(angle);
            float dy = (float) Math.sin(angle);

            GL11.glColor4f(r, g, b, alphaFrom);
            GL11.glVertex2f(x + dx * from, y + dy * from);
            GL11.glColor4f(r, g, b, alphaTo);
            GL11.glVertex2f(x + dx * to, y + dy * to);
        }
        GL11.glEnd();
    }
}
