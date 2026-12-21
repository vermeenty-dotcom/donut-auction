package nl.donutveiling;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Het instellingenmenu: minimumprijs, geluid, overlay, en de veiling bedienen. */
public class VeilingMenuScreen extends Screen {
    private static final int PW = 300;
    private static final int PH = 246;

    private final Screen parent;
    private TextFieldWidget minField;
    private ButtonWidget soundBtn;
    private ButtonWidget overlayBtn;
    private int px, py;
    private String status = "";
    private long statusMs = 0;

    public VeilingMenuScreen(Screen parent) {
        super(Text.literal("Donut Auction"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        VeilingConfig cfg = VeilingConfig.INSTANCE;
        px = (width - PW) / 2;
        py = (height - PH) / 2;
        int left = px + 14;
        int inner = PW - 28;

        // Minimumprijs
        minField = new TextFieldWidget(textRenderer, left, py + 122, inner - 78, 20, Text.literal("Minimum price"));
        minField.setMaxLength(24);
        minField.setText(cfg.minPrice > 0 ? MoneyUtil.format(cfg.minPrice).replace("$", "") : "");
        minField.setPlaceholder(Text.literal("e.g. 250k or 1.5m").formatted(Formatting.DARK_GRAY));
        addDrawableChild(minField);
        addDrawableChild(ButtonWidget.builder(Text.literal("Save").formatted(Formatting.GREEN), b -> saveMin())
                .dimensions(left + inner - 72, py + 122, 72, 20).build());

        int bw = (inner - 8) / 3;
        int r1 = py + 152;
        int r2 = py + 176;

        addDrawableChild(ButtonWidget.builder(Text.literal("Item from hand"), b -> pickFromHand())
                .dimensions(left, r1, bw, 20).build());
        soundBtn = addDrawableChild(ButtonWidget.builder(soundLabel(), b -> {
            cfg.sound = !cfg.sound;
            VeilingConfig.save();
            b.setMessage(soundLabel());
        }).dimensions(left + bw + 4, r1, bw, 20).build());
        overlayBtn = addDrawableChild(ButtonWidget.builder(overlayLabel(), b -> {
            cfg.overlay = !cfg.overlay;
            VeilingConfig.save();
            b.setMessage(overlayLabel());
        }).dimensions(left + (bw + 4) * 2, r1, bw, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Test bid").formatted(Formatting.AQUA), b -> testBid())
                .dimensions(left, r2, bw, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset bids"), b -> {
            AuctionState.resetBids();
            setStatus("Bids cleared.");
        }).dimensions(left + bw + 4, r2, bw, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Stop auction").formatted(Formatting.RED), b -> {
            AuctionState.stop();
            setStatus("Auction stopped.");
        }).dimensions(left + (bw + 4) * 2, r2, bw, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
                .dimensions(px + PW / 2 - 50, py + PH - 28, 100, 20).build());
    }

    private Text soundLabel() {
        return Text.literal("Sound: ").append(VeilingConfig.INSTANCE.sound
                ? Text.literal("ON").formatted(Formatting.GREEN)
                : Text.literal("OFF").formatted(Formatting.RED));
    }

    private Text overlayLabel() {
        return Text.literal("Overlay: ").append(VeilingConfig.INSTANCE.overlay
                ? Text.literal("ON").formatted(Formatting.GREEN)
                : Text.literal("OFF").formatted(Formatting.RED));
    }

    private void saveMin() {
        String raw = minField.getText().trim();
        if (raw.isEmpty()) {
            VeilingConfig.INSTANCE.minPrice = 0;
            VeilingConfig.save();
            setStatus("No minimum set.");
            return;
        }
        double v = MoneyUtil.parse(raw);
        if (v < 0) {
            setStatus("§cInvalid amount. Try e.g. 250k");
            return;
        }
        VeilingConfig.INSTANCE.minPrice = v;
        AuctionState.minReached = AuctionState.topBidder != null && AuctionState.minOk(AuctionState.topBid);
        VeilingConfig.save();
        setStatus("§aMinimum saved: " + MoneyUtil.format(v));
    }

    private void pickFromHand() {
        if (client == null || client.player == null) return;
        ItemStack hand = client.player.getMainHandStack();
        if (hand.isEmpty()) {
            setStatus("§cYou're not holding anything.");
            return;
        }
        AuctionState.start(hand);
        setStatus("§aAuction started!");
    }

    private void testBid() {
        if (!AuctionState.active) {
            setStatus("§ePick an item first.");
            return;
        }
        double step = Math.max(1000, AuctionState.topBid * 0.15);
        String[] names = {"Steve", "Alex", "DonutKing", "xX_Bieder_Xx", "Noob123"};
        String n = names[(int) (Math.random() * names.length)];
        double already = 0;
        for (AuctionState.Bidder b : AuctionState.leaderboard()) if (b.name().equalsIgnoreCase(n)) already = b.total();
        AuctionState.onPayment(n, Math.round(AuctionState.topBid + step - already));
        setStatus("Test bid from " + n + " (not real)");
    }

    private void setStatus(String s) {
        status = s;
        statusMs = System.currentTimeMillis();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    // ---------- tekenen ----------

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        // schaduw
        ctx.fill(px + 4, py + 4, px + PW + 4, py + PH + 4, 0x66000000);
        // paneel
        ctx.fillGradient(px, py, px + PW, py + PH, 0xF2221735, 0xF20F0A1A);
        // header (donut-roze naar paars)
        ctx.fillGradient(px, py, px + PW, py + 30, 0xFFFF6FA8, 0xFFB34BD8);
        ctx.fill(px, py + 30, px + PW, py + 31, 0xFFFFD36E);
        // rand
        int b = 0xFF6B4FA0;
        ctx.fill(px - 1, py - 1, px + PW + 1, py, b);
        ctx.fill(px - 1, py + PH, px + PW + 1, py + PH + 1, b);
        ctx.fill(px - 1, py, px, py + PH, b);
        ctx.fill(px + PW, py, px + PW + 1, py + PH, b);
        // item-kaartje
        ctx.fill(px + 14, py + 40, px + 74, py + 100, 0x55000000);
        ctx.fill(px + 14, py + 40, px + 74, py + 41, 0x55FFD36E);
        // scheidingslijn
        ctx.fill(px + 14, py + 108, px + PW - 14, py + 109, 0x40FFFFFF);
        ctx.fill(px + 14, py + 202, px + PW - 14, py + 203, 0x40FFFFFF);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        Matrix3x2fStack m = ctx.getMatrices();
        long now = System.currentTimeMillis();

        // Titel
        m.pushMatrix();
        m.translate(px + PW / 2f, py + 9);
        m.scale(1.5f, 1.5f);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("✦ Donut Auction ✦").formatted(Formatting.WHITE, Formatting.BOLD), 0, 0, 0xFFFFFFFF);
        m.popMatrix();

        // Item preview (draait langzaam)
        int icx = px + 44, icy = py + 66;
        if (AuctionState.active && !AuctionState.item.isEmpty()) {
            float t = now / 1000f;
            float sx = Math.max(0.1f, Math.abs((float) Math.cos(t * 1.6f)));
            m.pushMatrix();
            m.translate(icx, icy + (float) Math.sin(t * 2) * 2);
            m.scale(2.6f * sx, 2.6f);
            ctx.drawItem(AuctionState.item, -8, -8);
            m.popMatrix();
            m.pushMatrix();
            m.translate(icx, py + 90);
            m.scale(0.7f, 0.7f);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("LIVE").formatted(Formatting.RED, Formatting.BOLD), 0, 0, 0xFFFFFFFF);
            m.popMatrix();
        } else {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("?").formatted(Formatting.DARK_GRAY, Formatting.BOLD), icx, icy - 4, 0xFFFFFFFF);
        }

        // Rechterkolom: info
        int rx = px + 84;
        int ry = py + 42;
        if (AuctionState.active) {
            ctx.drawTextWithShadow(textRenderer, AuctionState.item.getName(), rx, ry, 0xFFFFFFFF);
            ry += 13;
            if (AuctionState.topBidder != null) {
                ctx.drawTextWithShadow(textRenderer, Text.literal("Highest bid: ").formatted(Formatting.GRAY)
                        .append(Text.literal(MoneyUtil.format(AuctionState.topBid)).formatted(Formatting.GOLD))
                        .append(Text.literal(" (" + AuctionState.topBidder + ")").formatted(Formatting.AQUA)), rx, ry, 0xFFFFFFFF);
            } else {
                ctx.drawTextWithShadow(textRenderer, Text.literal("No bids yet").formatted(Formatting.GRAY), rx, ry, 0xFFFFFFFF);
            }
            ry += 13;
            List<AuctionState.Bidder> board = AuctionState.leaderboard();
            for (int i = 1; i < Math.min(4, board.size()); i++) {
                AuctionState.Bidder bd = board.get(i);
                ctx.drawTextWithShadow(textRenderer, Text.literal((i + 1) + ". " + bd.name() + "  ").formatted(Formatting.DARK_GRAY)
                        .append(Text.literal(MoneyUtil.format(bd.total())).formatted(Formatting.GRAY)), rx, ry, 0xFFFFFFFF);
                ry += 10;
            }
        } else {
            ctx.drawTextWithShadow(textRenderer, Text.literal("No auction running").formatted(Formatting.YELLOW), rx, ry, 0xFFFFFFFF);
            ctx.drawTextWithShadow(textRenderer, Text.literal("Open /ah, hover over an").formatted(Formatting.GRAY), rx, ry + 14, 0xFFFFFFFF);
            ctx.drawTextWithShadow(textRenderer, Text.literal("item and press ").formatted(Formatting.GRAY)
                    .append(Text.literal(keyName()).formatted(Formatting.GOLD, Formatting.BOLD)), rx, ry + 24, 0xFFFFFFFF);
            ctx.drawTextWithShadow(textRenderer, Text.literal("or click 'Item from hand'.").formatted(Formatting.GRAY), rx, ry + 34, 0xFFFFFFFF);
        }

        // Label minimum
        ctx.drawTextWithShadow(textRenderer, Text.literal("Minimum price ").formatted(Formatting.WHITE)
                .append(Text.literal("(don't sell below this)").formatted(Formatting.DARK_GRAY)), px + 14, py + 112, 0xFFFFFFFF);

        // Status / tip
        String line = (now - statusMs < 3500 && !status.isEmpty()) ? status
                : "§7Tip: bids come in via §f/pay§7. Outbid = §6✦ sound + spin§7!";
        m.pushMatrix();
        m.translate(px + PW / 2f, py + 207);
        m.scale(0.85f, 0.85f);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal(line), 0, 0, 0xFFFFFFFF);
        m.popMatrix();
    }

    static String keyName() {
        String n = GLFW.glfwGetKeyName(VeilingConfig.INSTANCE.selectKey, 0);
        return n == null ? "B" : n.toUpperCase();
    }
}
