package nl.donutveiling;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.function.Supplier;

/** Eigen tekenstijl: afgeronde blokken, regenboog-randen, moderne knoppen. */
public final class Ui {
    private Ui() {}

    public static final int BG = 0xF00E0B16;
    public static final int CARD = 0xFF19152A;
    public static final int CARD_HI = 0xFF241E3C;
    public static final int TEXT_DIM = 0xFF8C84A8;

    public static float time() {
        return (System.currentTimeMillis() % 1_000_000L) / 1000f;
    }

    /** HSV -> ARGB. h,s,v in 0..1 */
    public static int hsv(float h, float s, float v, int alpha) {
        h = h - (float) Math.floor(h);
        int i = (int) (h * 6);
        float f = h * 6 - i, p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.max(0, Math.min(255, alpha)) << 24) | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    /** Regenboogkleur die door de tijd verschuift. */
    public static int rainbow(float offset, int alpha) {
        return hsv(time() * 0.18f + offset, 0.65f, 1f, alpha);
    }

    public static int withAlpha(int argb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0xFFFFFF);
    }

    /** Blok met afgeronde hoeken (straal 2). */
    public static void round(DrawContext ctx, int x, int y, int w, int h, int color) {
        if (w < 4 || h < 4) {
            ctx.fill(x, y, x + w, y + h, color);
            return;
        }
        ctx.fill(x + 2, y, x + w - 2, y + 1, color);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        ctx.fill(x, y + 2, x + w, y + h - 2, color);
        ctx.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    /** Geanimeerde regenboogrand rondom een afgerond blok. */
    public static void rainbowBorder(DrawContext ctx, int x, int y, int w, int h, int alpha) {
        float per = 2f * (w + h);
        int step = 3;
        for (int i = 2; i < w - 2; i += step) {
            int e = Math.min(i + step, w - 2);
            ctx.fill(x + i, y - 1, x + e, y, rainbow(i / per, alpha));
            ctx.fill(x + i, y + h, x + e, y + h + 1, rainbow((w + h + (w - i)) / per, alpha));
        }
        for (int i = 2; i < h - 2; i += step) {
            int e = Math.min(i + step, h - 2);
            ctx.fill(x + w, y + i, x + w + 1, y + e, rainbow((w + i) / per, alpha));
            ctx.fill(x - 1, y + i, x, y + e, rainbow((2 * w + h + (h - i)) / per, alpha));
        }
        // hoekjes
        ctx.fill(x, y, x + 2, y + 1, rainbow(0, alpha));
        ctx.fill(x, y, x + 1, y + 2, rainbow(0, alpha));
        ctx.fill(x + w - 2, y, x + w, y + 1, rainbow(w / per, alpha));
        ctx.fill(x + w - 1, y, x + w, y + 2, rainbow(w / per, alpha));
        ctx.fill(x + w - 2, y + h - 1, x + w, y + h, rainbow((w + h) / per, alpha));
        ctx.fill(x + w - 1, y + h - 2, x + w, y + h, rainbow((w + h) / per, alpha));
        ctx.fill(x, y + h - 1, x + 2, y + h, rainbow((2 * w + h) / per, alpha));
        ctx.fill(x, y + h - 2, x + 1, y + h, rainbow((2 * w + h) / per, alpha));
    }

    /** Horizontale regenboog-lijn. */
    public static void rainbowLine(DrawContext ctx, int x, int y, int w, int h, int alpha) {
        for (int i = 0; i < w; i += 2) {
            ctx.fill(x + i, y, x + Math.min(i + 2, w), y + h, rainbow(i / (float) Math.max(1, w) * 0.6f, alpha));
        }
    }

    /** Thinner, smoother font than the normal blocky Minecraft one. */
    public static final net.minecraft.util.Identifier SMOOTH_FONT = net.minecraft.util.Identifier.of("minecraft", "uniform");

    public static Text smooth(String s) {
        return Text.literal(s).styled(st -> st.withFont(new net.minecraft.text.StyleSpriteSource.Font(SMOOTH_FONT)));
    }

    /** Rainbow text whose letters gently wave up and down, centred on cx. */
    public static void wavyRainbow(DrawContext ctx, TextRenderer tr, String s, int cx, int y, float alphaF) {
        int total = tr.getWidth(smooth(s));
        float x = cx - total / 2f;
        float t = time();
        org.joml.Matrix3x2fStack m = ctx.getMatrices();
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            Text c = smooth(ch);
            float dy = (float) Math.sin(t * 4.0 + i * 0.45) * 1.6f;
            m.pushMatrix();
            m.translate(x, y + dy);
            ctx.drawText(tr, c, 0, 0, rainbow(i * 0.035f, (int) (255 * alphaF)), true);
            m.popMatrix();
            x += tr.getWidth(c);
        }
    }

    /** Knop / schakelaar met eigen stijl. */
    public static final class Btn {
        public int x, y, w, h;
        public final Supplier<Text> label;
        public final Runnable action;
        public int accent;
        public Supplier<Boolean> toggled;

        public Btn(int x, int y, int w, int h, Supplier<Text> label, int accent, Runnable action) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.label = label; this.accent = accent; this.action = action;
        }

        public boolean over(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        public void render(DrawContext ctx, TextRenderer tr, int mx, int my) {
            boolean hover = over(mx, my);
            boolean on = toggled != null && toggled.get();
            int base = hover ? CARD_HI : CARD;
            round(ctx, x, y, w, h, base);
            // accent-streep links
            int acc = toggled != null ? (on ? 0xFF3DDC84 : 0xFFFF5370) : accent;
            ctx.fill(x + 1, y + 2, x + 3, y + h - 2, acc);
            if (hover) rainbowBorder(ctx, x, y, w, h, 220);
            else {
                ctx.fill(x + 2, y + h - 1, x + w - 2, y + h, 0x18FFFFFF);
            }
            Text t = label.get();
            int tw = tr.getWidth(t);
            ctx.drawText(tr, t, x + 2 + (w - 2 - tw) / 2, y + (h - 8) / 2 + 1, hover ? 0xFFFFFFFF : 0xFFE6E1F5, true);
        }
    }
}
