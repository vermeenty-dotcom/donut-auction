package nl.donutveiling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.joml.Matrix3x2fStack;

import java.util.List;

/** Floating item at eye level, name below it, timer above it, live bids. */
public final class AuctionHud {
    private AuctionHud() {}

    private static final float TAU = (float) (Math.PI * 2);
    private static final long SPIN_MS = 1400;

    public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        VeilingConfig cfg = VeilingConfig.INSTANCE;
        if (!AuctionState.active || !cfg.overlay || mc.player == null || AuctionState.item.isEmpty()) return;
        if (mc.options.hudHidden || mc.currentScreen instanceof AuctionScreen) return;

        TextRenderer tr = mc.textRenderer;
        Matrix3x2fStack m = ctx.getMatrices();
        long now = System.currentTimeMillis();
        float t = (now - AuctionState.startMs) / 1000f;

        int w = ctx.getScaledWindowWidth();
        int h = ctx.getScaledWindowHeight();
        int cx = w / 2;
        int itemSize = Math.round(16 * cfg.itemScale);
        int cy = (int) (h * cfg.height);
        int bob = Math.round((float) Math.sin(t * 2.2f) * 3f);

        float intro = easeOutBack(Math.min(1f, t / 0.6f));
        float spinP = AuctionState.spinStartMs < 0 ? 1f : Math.min(1f, (now - AuctionState.spinStartMs) / (float) SPIN_MS);
        float spin = spinP < 1f ? easeOutCubic(spinP) * 3 * TAU : 0f;
        float flash = AuctionState.flashMs < 0 ? 0f : Math.max(0f, 1f - (now - AuctionState.flashMs) / 900f);
        boolean ended = AuctionState.phase == AuctionState.Phase.ENDED;

        // ---- rainbow rays ----
        int rays = 16;
        float rayLen = itemSize * 0.85f + flash * 16f;
        m.pushMatrix();
        m.translate(cx, cy + bob);
        m.rotate(t * 0.35f);
        for (int i = 0; i < rays; i++) {
            m.pushMatrix();
            m.rotate(i * TAU / rays);
            float seg = rayLen / 3f;
            int a = (int) ((0.35f + flash * 0.4f) * 255 * intro);
            float off = i / (float) rays;
            ctx.fill(6, -1, (int) (6 + seg), 1, Ui.rainbow(off, a));
            ctx.fill((int) (6 + seg), -1, (int) (6 + seg * 2), 1, Ui.rainbow(off, a / 2));
            ctx.fill((int) (6 + seg * 2), 0, (int) (6 + seg * 3), 1, Ui.rainbow(off, a / 5));
            m.popMatrix();
        }
        m.popMatrix();

        // ---- the item (3D, sharp) ----
        int size = Math.max(8, Math.round(itemSize * intro * (1f + (spinP < 1f ? 0.18f * (float) Math.sin(spinP * Math.PI) : 0f))));
        float yaw = (float) Math.sin(t * 1.1f) * 0.45f + spin;
        Item3D.draw(ctx, AuctionState.item, cx, cy + bob, size, yaw, 0.12f);

        // ---- timer pill above the item ----
        int pillY = cy - itemSize / 2 - 26;
        drawTimer(ctx, tr, cx, pillY, now);

        // ---- name below the item ----
        int y = cy + itemSize / 2 + 10;
        Text name = AuctionState.item.getName();
        m.pushMatrix();
        m.translate(cx, y);
        m.scale(1.25f, 1.25f);
        ctx.drawCenteredTextWithShadow(tr, name, 0, 0, 0xFFFFFFFF);
        m.popMatrix();
        y += 17;

        // ---- info card ----
        double min = cfg.minPrice;
        List<AuctionState.Bidder> board = AuctionState.leaderboard();
        int rows = Math.min(3, board.size());
        int pw = 176;
        int ph = 31 + (min > 0 ? 11 : 0) + (rows > 1 ? 3 + (rows - 1) * 10 : 0);
        int px = cx - pw / 2;
        int py = y;

        Ui.round(ctx, px, py, pw, ph, 0xC80E0B16);
        Ui.rainbowBorder(ctx, px, py, pw, ph, (int) (150 + flash * 105));
        if (flash > 0) Ui.round(ctx, px, py, pw, ph, Ui.withAlpha(0xFFFFFF, (int) (flash * 40)));

        int ty = py + 5;
        if (AuctionState.topBidder == null) {
            ctx.drawCenteredTextWithShadow(tr, Text.literal("No bids yet").formatted(Formatting.GRAY), cx, ty + 2, 0xFFFFFFFF);
            ctx.drawCenteredTextWithShadow(tr, Text.literal("/pay " + mc.player.getName().getString() + " <amount>").formatted(Formatting.DARK_GRAY), cx, ty + 13, 0xFFFFFFFF);
        } else {
            m.pushMatrix();
            m.translate(cx, ty);
            m.scale(0.75f, 0.75f);
            ctx.drawCenteredTextWithShadow(tr, Text.literal(ended ? "WINNER" : "HIGHEST BID").formatted(Formatting.BOLD), 0, 0, Ui.rainbow(0, 255));
            m.popMatrix();
            Text big = Text.literal(MoneyUtil.format(AuctionState.topBid)).formatted(Formatting.GOLD, Formatting.BOLD)
                    .append(Text.literal("  " + AuctionState.topBidder).formatted(Formatting.AQUA));
            float bs = 1.1f + flash * 0.25f;
            m.pushMatrix();
            m.translate(cx, ty + 10);
            m.scale(bs, bs);
            ctx.drawCenteredTextWithShadow(tr, big, 0, 0, 0xFFFFFFFF);
            m.popMatrix();
        }
        ty += 26;

        if (min > 0) {
            m.pushMatrix();
            m.translate(cx, ty);
            m.scale(0.8f, 0.8f);
            ctx.drawCenteredTextWithShadow(tr, Text.literal("Min " + MoneyUtil.format(min)).formatted(Formatting.GRAY), 0, 0, 0xFFFFFFFF);
            m.popMatrix();
            ty += 11;
        }

        if (rows > 1) {
            ty += 2;
            for (int i = 1; i < rows; i++) {
                AuctionState.Bidder b = board.get(i);
                Text line = Text.literal("#" + (i + 1) + " ").formatted(Formatting.DARK_GRAY)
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

        // ---- floating "+$500 Name" popups ----
        int idx = 0;
        for (AuctionState.Payment p : AuctionState.feed) {
            float age = (now - p.timeMs()) / 1000f;
            if (age > 3f) break;
            float alpha = age < 2f ? 1f : 1f - (age - 2f);
            int a = (int) (255 * Math.max(0.05f, alpha));
            int py2 = (int) (cy - 4 - age * 12 - idx * 11);
            int px2 = cx + itemSize / 2 + 22;
            int col = p.newTop() ? Ui.withAlpha(0x55FF88, a) : p.belowMin() ? Ui.withAlpha(0x8C84A8, a) : Ui.withAlpha(0xDDDDDD, a);
            String txt = "+" + MoneyUtil.format(p.amount()) + " " + p.name() + (p.belowMin() ? " (below min)" : "");
            ctx.drawTextWithShadow(tr, Text.literal(txt), px2, py2, col);
            idx++;
        }
    }

    private static void drawTimer(DrawContext ctx, TextRenderer tr, int cx, int y, long now) {
        AuctionState.Phase ph = AuctionState.phase;
        if (ph == AuctionState.Phase.IDLE) return;
        Text txt;
        int accent;
        float pulse = 0;
        switch (ph) {
            case RUNNING -> {
                long rem = AuctionState.remainingMs();
                txt = Text.literal("\u25B6 " + AuctionState.formatTime(rem)).formatted(Formatting.WHITE, Formatting.BOLD);
                accent = rem <= 5000 ? 0xFFFF5370 : 0xFF7AA2FF;
                if (rem <= 5000) pulse = (float) Math.abs(Math.sin(now / 160.0));
            }
            case DELAY -> {
                long s = (AuctionState.remainingMs() + 999) / 1000;
                txt = Text.literal("STREAM DELAY " + s + "s").formatted(Formatting.GOLD, Formatting.BOLD);
                accent = 0xFFFFA62B;
                pulse = (float) Math.abs(Math.sin(now / 220.0));
            }
            default -> {
                boolean sold = AuctionState.topBidder != null;
                txt = Text.literal(sold ? "SOLD!" : "NOT SOLD").formatted(sold ? Formatting.GREEN : Formatting.RED, Formatting.BOLD);
                accent = sold ? 0xFF3DDC84 : 0xFFFF5370;
            }
        }
        int tw = tr.getWidth(txt);
        int pw = tw + 16, phh = 15;
        int px = cx - pw / 2;
        Ui.round(ctx, px, y, pw, phh, 0xD00E0B16);
        Ui.round(ctx, px, y + phh - 2, pw, 2, Ui.withAlpha(accent, (int) (180 + pulse * 75)));
        if (pulse > 0) Ui.rainbowBorder(ctx, px, y, pw, phh, (int) (pulse * 200));
        ctx.drawText(tr, txt, cx - tw / 2, y + 4, 0xFFFFFFFF, true);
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
