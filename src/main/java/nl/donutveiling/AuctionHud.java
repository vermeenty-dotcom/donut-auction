package nl.donutveiling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.joml.Matrix3x2fStack;

import java.util.List;

/** Tekent het zwevende item op ooghoogte, de naam eronder, en de live biedingen. */
public final class AuctionHud {
    private AuctionHud() {}

    private static final float TAU = (float) (Math.PI * 2);
    private static final long SPIN_MS = 1400;

    public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        VeilingConfig cfg = VeilingConfig.INSTANCE;
        if (!AuctionState.active || !cfg.overlay || mc.player == null || AuctionState.item.isEmpty()) return;
        if (mc.options.hudHidden) return;

        TextRenderer tr = mc.textRenderer;
        Matrix3x2fStack m = ctx.getMatrices();
        long now = System.currentTimeMillis();
        float t = (now - AuctionState.startMs) / 1000f;

        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        float cx = w / 2f;
        float cy = h * cfg.height;
        float bob = (float) Math.sin(t * 2.2f) * 3f;

        // Intro "pop"
        float intro = easeOutBack(Math.min(1f, t / 0.6f));

        // Draai-animatie (bij start en als iemand overbiedt)
        float spinP = AuctionState.spinStartMs < 0 ? 1f : Math.min(1f, (now - AuctionState.spinStartMs) / (float) SPIN_MS);
        boolean spinning = spinP < 1f;
        float angle = spinning ? easeOutCubic(spinP) * 3 * TAU : 0f;
        float pulse = spinning ? 1f + 0.22f * (float) Math.sin(spinP * Math.PI) : 1f;

        // Flits bij nieuw hoogste bod
        float flash = AuctionState.flashMs < 0 ? 0f : Math.max(0f, 1f - (now - AuctionState.flashMs) / 900f);

        float s = cfg.itemScale * intro;
        boolean minOk = AuctionState.topBidder != null && AuctionState.minOk(AuctionState.topBid);

        // ---- Lichtstralen achter het item ----
        int rayRgb = minOk ? 0x55FF88 : 0xFFC83D;
        int rays = 14;
        float rayLen = 26f * s / 3.5f + 10f + flash * 14f;
        m.pushMatrix();
        m.translate(cx, cy + bob);
        m.rotate(t * 0.35f);
        for (int i = 0; i < rays; i++) {
            m.pushMatrix();
            m.rotate(i * TAU / rays);
            int a1 = (int) ((0.30f + flash * 0.4f) * 255 * intro);
            int a2 = (int) ((0.14f + flash * 0.2f) * 255 * intro);
            int a3 = (int) ((0.05f + flash * 0.1f) * 255 * intro);
            float seg = rayLen / 3f;
            ctx.fill(4, -1, (int) (4 + seg), 1, argb(a1, rayRgb));
            ctx.fill((int) (4 + seg), -1, (int) (4 + seg * 2), 1, argb(a2, rayRgb));
            ctx.fill((int) (4 + seg * 2), 0, (int) (4 + seg * 3), 1, argb(a3, rayRgb));
            m.popMatrix();
        }
        m.popMatrix();

        // Zachte gloed (gestapelde vierkanten, 45 graden gedraaid)
        m.pushMatrix();
        m.translate(cx, cy + bob);
        m.rotate(TAU / 8 + t * 0.2f);
        for (int i = 4; i >= 1; i--) {
            int r = (int) (i * 6 * s / 3.5f);
            ctx.fill(-r, -r, r, r, argb((int) ((10 + flash * 30) * intro), rayRgb));
        }
        m.popMatrix();

        // ---- Het item zelf ----
        float sx = Math.abs((float) Math.cos(angle));
        if (sx < 0.08f) sx = 0.08f;
        m.pushMatrix();
        m.translate(cx, cy + bob);
        m.scale(s * sx * pulse, s * pulse);
        ctx.drawItem(AuctionState.item, -8, -8);
        m.popMatrix();

        // ---- Naam onder het item ----
        float y = cy + 8 * cfg.itemScale + 10;
        Text name = AuctionState.item.getName();
        m.pushMatrix();
        m.translate(cx, y);
        m.scale(1.3f, 1.3f);
        ctx.drawCenteredTextWithShadow(tr, name, 0, 0, 0xFFFFFFFF);
        m.popMatrix();
        y += 16;

        // ---- Info-paneel ----
        int pw = 190;
        int px = (int) (cx - pw / 2f);
        int py = (int) y;
        double min = cfg.minPrice;
        List<AuctionState.Bidder> board = AuctionState.leaderboard();
        int rows = Math.min(3, board.size());
        int ph = 30 + (min > 0 ? 16 : 0) + (rows > 1 ? 4 + (rows - 1) * 10 : 0);

        ctx.fill(px, py, px + pw, py + ph, 0xB0100A1C);
        int border = minOk ? 0xFF3DDC84 : 0xFFE0A526;
        if (flash > 0) border = lerpColor(border, 0xFFFFFFFF, flash);
        ctx.fill(px, py, px + pw, py + 1, border);
        ctx.fill(px, py + ph - 1, px + pw, py + ph, border);
        ctx.fill(px, py, px + 1, py + ph, border);
        ctx.fill(px + pw - 1, py, px + pw, py + ph, border);

        int ty = py + 5;
        if (AuctionState.topBidder == null) {
            ctx.drawCenteredTextWithShadow(tr, Text.literal("No bids yet…").formatted(Formatting.GRAY), (int) cx, ty + 2, 0xFFFFFFFF);
            ctx.drawCenteredTextWithShadow(tr, Text.literal("/pay " + mc.player.getName().getString() + " <amount>").formatted(Formatting.DARK_GRAY), (int) cx, ty + 13, 0xFFFFFFFF);
        } else {
            ctx.drawCenteredTextWithShadow(tr, Text.literal("HIGHEST BID").formatted(Formatting.GRAY, Formatting.BOLD), (int) cx, ty, 0xFFFFFFFF);
            Text big = Text.literal(MoneyUtil.format(AuctionState.topBid)).formatted(Formatting.GOLD, Formatting.BOLD)
                    .append(Text.literal("  " + AuctionState.topBidder).formatted(Formatting.AQUA));
            float bs = 1f + flash * 0.25f;
            m.pushMatrix();
            m.translate(cx, ty + 11);
            m.scale(bs, bs);
            ctx.drawCenteredTextWithShadow(tr, big, 0, 0, 0xFFFFFFFF);
            m.popMatrix();
        }
        ty += 26;

        // Minimum-balk
        if (min > 0) {
            int bx = px + 10, bw = pw - 20;
            double prog = Math.min(1.0, AuctionState.topBid / min);
            ctx.fill(bx, ty, bx + bw, ty + 4, 0xFF2A2238);
            int fillCol = prog >= 1.0 ? 0xFF3DDC84 : 0xFFFF9F1C;
            ctx.fill(bx, ty, bx + (int) (bw * prog), ty + 4, fillCol);
            Text minText = prog >= 1.0
                    ? Text.literal("Minimum " + MoneyUtil.format(min) + " reached ✔").formatted(Formatting.GREEN)
                    : Text.literal("Minimum " + MoneyUtil.format(min) + "  (" + MoneyUtil.format(min - AuctionState.topBid) + " to go)").formatted(Formatting.YELLOW);
            m.pushMatrix();
            m.translate(cx, ty + 6);
            m.scale(0.8f, 0.8f);
            ctx.drawCenteredTextWithShadow(tr, minText, 0, 0, 0xFFFFFFFF);
            m.popMatrix();
            ty += 16;
        }

        // Plek 2 en 3
        if (rows > 1) {
            ty += 2;
            for (int i = 1; i < rows; i++) {
                AuctionState.Bidder b = board.get(i);
                Text line = Text.literal((i + 1) + ". ").formatted(Formatting.DARK_GRAY)
                        .append(Text.literal(b.name()).formatted(Formatting.WHITE))
                        .append(Text.literal("  " + MoneyUtil.format(b.total())).formatted(Formatting.GRAY));
                m.pushMatrix();
                m.translate(cx, ty);
                m.scale(0.85f, 0.85f);
                ctx.drawCenteredTextWithShadow(tr, line, 0, 0, 0xFFFFFFFF);
                m.popMatrix();
                ty += 10;
            }
        }

        // ---- Zwevende "+$500 Naam" popups ----
        int idx = 0;
        for (AuctionState.Payment p : AuctionState.feed) {
            float age = (now - p.timeMs()) / 1000f;
            if (age > 3f) break;
            float alpha = age < 2f ? 1f : 1f - (age - 2f);
            int a = (int) (255 * Math.max(0.05f, alpha));
            float py2 = cy - 8 * cfg.itemScale - 14 - age * 12 - idx * 11;
            float px2 = cx + 8 * cfg.itemScale + 18;
            int rgb = p.newTop() ? 0x55FF88 : 0xDDDDDD;
            String txt = "+" + MoneyUtil.format(p.amount()) + " " + p.name();
            ctx.drawTextWithShadow(tr, Text.literal(txt), (int) px2, (int) py2, argb(a, rgb));
            idx++;
        }
    }

    // ---------- kleine helpers ----------

    static int argb(int a, int rgb) {
        a = Math.max(0, Math.min(255, a));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    static int lerpColor(int c1, int c2, float f) {
        int a = (int) (((c1 >>> 24) & 255) + (((c2 >>> 24) & 255) - ((c1 >>> 24) & 255)) * f);
        int r = (int) (((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * f);
        int g = (int) (((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * f);
        int b = (int) ((c1 & 255) + ((c2 & 255) - (c1 & 255)) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static float easeOutCubic(float x) {
        float i = 1 - x;
        return 1 - i * i * i;
    }

    static float easeOutBack(float x) {
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }
}
