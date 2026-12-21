package nl.donutveiling;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The menu: pick any item (with search), set minimum + timer, control the auction. */
public class AuctionScreen extends Screen {
    private static final int W = 330;
    private static final int H = 214;
    private static final int COLS = 9;
    private static final int ROWS = 8;
    private static final int CELL = 18;

    private record Entry(ItemStack stack, String search) {}
    private static List<Entry> ALL;

    private final Screen parent;
    private final List<Entry> filtered = new ArrayList<>();
    private final List<Ui.Btn> buttons = new ArrayList<>();
    private TextFieldWidget search;
    private TextFieldWidget minField;
    private TextFieldWidget timerField;
    private int x0, y0;
    private int scroll = 0;
    private String status = "";
    private long statusMs = 0;
    private long openedMs;

    public AuctionScreen(Screen parent) {
        super(Text.literal("Donut Auction"));
        this.parent = parent;
    }

    private static List<Entry> all() {
        if (ALL == null) {
            ALL = new ArrayList<>();
            for (Item item : Registries.ITEM) {
                if (item == Items.AIR) continue;
                ItemStack s = new ItemStack(item);
                String name = s.getName().getString().toLowerCase(Locale.ROOT);
                String id = Registries.ITEM.getId(item).getPath().replace('_', ' ');
                ALL.add(new Entry(s, name + " " + id));
            }
        }
        return ALL;
    }

    @Override
    protected void init() {
        openedMs = System.currentTimeMillis();
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        VeilingConfig cfg = VeilingConfig.INSTANCE;

        // search bar (left)
        search = new TextFieldWidget(textRenderer, x0 + 24, y0 + 30, COLS * CELL - 22, 10, Text.literal("Search"));
        search.setDrawsBackground(false);
        search.setMaxLength(40);
        search.setPlaceholder(Text.literal("Search items...").formatted(Formatting.DARK_GRAY));
        search.setChangedListener(s -> refilter());
        addDrawableChild(search);
        setInitialFocus(search);

        int rx = x0 + 186;
        int rw = W - 186 - 10;

        // minimum
        minField = new TextFieldWidget(textRenderer, rx + 6, y0 + 112, rw - 12, 10, Text.literal("Minimum"));
        minField.setDrawsBackground(false);
        minField.setMaxLength(20);
        minField.setText(cfg.minPrice > 0 ? MoneyUtil.format(cfg.minPrice).replace("$", "") : "");
        minField.setPlaceholder(Text.literal("e.g. 250k").formatted(Formatting.DARK_GRAY));
        minField.setChangedListener(s -> saveMin(s));
        addDrawableChild(minField);

        // timer
        timerField = new TextFieldWidget(textRenderer, rx + 6, y0 + 141, 56, 10, Text.literal("Timer"));
        timerField.setDrawsBackground(false);
        timerField.setMaxLength(8);
        timerField.setText(formatDur(cfg.timerSeconds));
        timerField.setPlaceholder(Text.literal("2m").formatted(Formatting.DARK_GRAY));
        timerField.setChangedListener(s -> {
            int sec = parseDur(s);
            if (sec > 0) {
                cfg.timerSeconds = sec;
                VeilingConfig.save();
            }
        });
        addDrawableChild(timerField);

        buttons.clear();
        int half = (rw - 4) / 2;
        Ui.Btn startT = new Ui.Btn(rx + 70, y0 + 135, rw - 70, 20, () -> {
            boolean on = AuctionState.phase == AuctionState.Phase.RUNNING || AuctionState.phase == AuctionState.Phase.DELAY;
            return Text.literal(on ? "\u25A0 Stop" : "\u25B6 Start");
        }, 0xFF7AA2FF, this::toggleTimer);
        buttons.add(startT);

        Ui.Btn sound = new Ui.Btn(rx, y0 + 162, half, 18, () -> Text.literal("Sound"), 0, () -> {
            cfg.sound = !cfg.sound;
            VeilingConfig.save();
        });
        sound.toggled = () -> cfg.sound;
        buttons.add(sound);
        Ui.Btn overlay = new Ui.Btn(rx + half + 4, y0 + 162, half, 18, () -> Text.literal("Overlay"), 0, () -> {
            cfg.overlay = !cfg.overlay;
            VeilingConfig.save();
        });
        overlay.toggled = () -> cfg.overlay;
        buttons.add(overlay);

        int third = (rw - 8) / 3;
        buttons.add(new Ui.Btn(rx, y0 + 184, third, 18, () -> Text.literal("Test"), 0xFF4FD6FF, this::testBid));
        buttons.add(new Ui.Btn(rx + third + 4, y0 + 184, third, 18, () -> Text.literal("Reset"), 0xFFFFC83D, () -> {
            AuctionState.resetBids();
            setStatus("Bids cleared");
        }));
        buttons.add(new Ui.Btn(rx + (third + 4) * 2, y0 + 184, rw - (third + 4) * 2, 18, () -> Text.literal("End"), 0xFFFF5370, () -> {
            AuctionState.stop();
            setStatus("Auction stopped");
        }));

        // close button
        buttons.add(new Ui.Btn(x0 + W - 18, y0 + 4, 14, 12, () -> Text.literal("x"), 0, this::close));

        refilter();
    }

    private void refilter() {
        String q = search == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        filtered.clear();
        for (Entry e : all()) {
            if (q.isEmpty() || e.search().contains(q)) filtered.add(e);
        }
        scroll = 0;
    }

    private int maxScroll() {
        int rows = (filtered.size() + COLS - 1) / COLS;
        return Math.max(0, rows - ROWS);
    }

    private void saveMin(String raw) {
        raw = raw.trim();
        if (raw.isEmpty()) {
            VeilingConfig.INSTANCE.minPrice = 0;
        } else {
            double v = MoneyUtil.parse(raw);
            if (v < 0) return;
            VeilingConfig.INSTANCE.minPrice = v;
        }
        AuctionState.recalc();
        VeilingConfig.save();
    }

    private void toggleTimer() {
        if (!AuctionState.active) {
            setStatus("\u00A7ePick an item first");
            return;
        }
        if (AuctionState.phase == AuctionState.Phase.RUNNING || AuctionState.phase == AuctionState.Phase.DELAY) {
            AuctionState.stopTimer();
            setStatus("Timer stopped");
        } else {
            int sec = parseDur(timerField.getText());
            if (sec <= 0) {
                setStatus("\u00A7cInvalid time, try 2m or 90s");
                return;
            }
            AuctionState.startTimer(sec);
            setStatus("\u00A7aTimer running");
        }
    }

    private void testBid() {
        if (!AuctionState.active) {
            setStatus("\u00A7ePick an item first");
            return;
        }
        double min = VeilingConfig.INSTANCE.minPrice;
        double base = Math.max(AuctionState.topBid, min > 0 ? min : 0);
        double target = Math.round(base + Math.max(1000, base * 0.12));
        String[] names = {"Steve", "Alex", "DonutKing", "xX_Bidder_Xx", "Noob123"};
        String n = names[(int) (Math.random() * names.length)];
        AuctionState.onPayment(n, Math.max(1, target - AuctionState.totalOf(n)));
        setStatus("Test bid from " + n + " (not real)");
    }

    private void setStatus(String s) {
        status = s;
        statusMs = System.currentTimeMillis();
    }

    // ---------- input ----------

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        for (Ui.Btn b : buttons) {
            if (b.over(mx, my)) {
                AuctionState.play(net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK, 0.4f, 1.2f);
                b.action.run();
                return true;
            }
        }
        int gx = x0 + 10, gy = y0 + 46;
        if (mx >= gx && mx < gx + COLS * CELL && my >= gy && my < gy + ROWS * CELL) {
            int col = (int) ((mx - gx) / CELL), row = (int) ((my - gy) / CELL);
            int i = (scroll + row) * COLS + col;
            if (i >= 0 && i < filtered.size()) {
                AuctionState.start(filtered.get(i).stack());
                setStatus("\u00A7aPicked " + filtered.get(i).stack().getName().getString());
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(verticalAmount)));
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    // ---------- drawing ----------

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.renderBackground(ctx, mouseX, mouseY, delta);
        // glow shadow
        Ui.round(ctx, x0 - 3, y0 - 3, W + 6, H + 6, 0x30000000);
        Ui.round(ctx, x0, y0, W, H, Ui.BG);
        Ui.rainbowBorder(ctx, x0, y0, W, H, 255);
        // header
        Ui.rainbowLine(ctx, x0 + 2, y0 + 20, W - 4, 1, 200);
        // search box
        Ui.round(ctx, x0 + 10, y0 + 26, COLS * CELL, 16, search != null && search.isFocused() ? Ui.CARD_HI : Ui.CARD);
        // grid background
        Ui.round(ctx, x0 + 8, y0 + 44, COLS * CELL + 4, ROWS * CELL + 4, 0x66000000);
        // right side cards
        int rx = x0 + 186, rw = W - 186 - 10;
        Ui.round(ctx, rx, y0 + 26, rw, 70, Ui.CARD);
        Ui.round(ctx, rx, y0 + 108, rw, 18, minField != null && minField.isFocused() ? Ui.CARD_HI : Ui.CARD);
        Ui.round(ctx, rx, y0 + 135, 64, 20, timerField != null && timerField.isFocused() ? Ui.CARD_HI : Ui.CARD);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        Matrix3x2fStack m = ctx.getMatrices();
        float t = Ui.time();

        // title
        Text title = Text.literal("DONUT AUCTION").formatted(Formatting.BOLD);
        int tx = x0 + 10;
        for (int i = 0; i < title.getString().length(); i++) {
            String ch = String.valueOf(title.getString().charAt(i));
            ctx.drawText(textRenderer, Text.literal(ch).formatted(Formatting.BOLD), tx, y0 + 7, Ui.rainbow(i * 0.05f, 255), true);
            tx += textRenderer.getWidth(Text.literal(ch).formatted(Formatting.BOLD));
        }
        ctx.drawText(textRenderer, Text.literal("Right Shift").formatted(Formatting.DARK_GRAY), x0 + W - 22 - textRenderer.getWidth("Right Shift"), y0 + 7, 0xFFFFFFFF, false);

        // search icon
        ctx.drawText(textRenderer, Text.literal("\u2315"), x0 + 14, y0 + 30, Ui.TEXT_DIM, false);

        // item grid
        int gx = x0 + 10, gy = y0 + 46;
        Entry hovered = null;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int i = (scroll + r) * COLS + c;
                if (i >= filtered.size()) break;
                int sx = gx + c * CELL, sy = gy + r * CELL;
                boolean over = mouseX >= sx && mouseX < sx + CELL && mouseY >= sy && mouseY < sy + CELL;
                ItemStack st = filtered.get(i).stack();
                boolean sel = AuctionState.active && ItemStack.areItemsEqual(st, AuctionState.item);
                if (over) {
                    Ui.round(ctx, sx, sy, CELL, CELL, Ui.CARD_HI);
                    Ui.rainbowBorder(ctx, sx, sy, CELL, CELL, 255);
                    hovered = filtered.get(i);
                } else if (sel) {
                    Ui.round(ctx, sx, sy, CELL, CELL, 0x553DDC84);
                }
                ctx.drawItem(st, sx + 1, sy + 1);
            }
        }
        if (filtered.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Nothing found").formatted(Formatting.GRAY), gx + COLS * CELL / 2, gy + 60, 0xFFFFFFFF);
        }
        // scrollbar
        int ms = maxScroll();
        if (ms > 0) {
            int trackH = ROWS * CELL;
            int barH = Math.max(12, trackH * ROWS / (ROWS + ms));
            int barY = gy + (trackH - barH) * scroll / ms;
            ctx.fill(gx + COLS * CELL + 3, gy, gx + COLS * CELL + 5, gy + trackH, 0x30FFFFFF);
            ctx.fill(gx + COLS * CELL + 3, barY, gx + COLS * CELL + 5, barY + barH, Ui.rainbow(0.3f, 255));
        }

        // ---- right side: preview ----
        int rx = x0 + 186, rw = W - 186 - 10;
        int pcx = rx + 28, pcy = y0 + 54;
        if (AuctionState.active && !AuctionState.item.isEmpty()) {
            Item3D.draw(ctx, AuctionState.item, pcx, pcy, 30, (float) Math.sin(t * 1.4f) * 0.35f, 0f);
            Text name = AuctionState.item.getName();
            String n = name.getString();
            int maxW = rw - 58;
            Text shown = textRenderer.getWidth(n) > maxW ? Text.literal(textRenderer.trimToWidth(n, maxW - 6) + "...") : name;
            ctx.drawText(textRenderer, shown, rx + 54, y0 + 33, 0xFFFFFFFF, true);
            if (AuctionState.topBidder != null) {
                ctx.drawText(textRenderer, Text.literal(MoneyUtil.format(AuctionState.topBid)).formatted(Formatting.GOLD, Formatting.BOLD), rx + 54, y0 + 46, 0xFFFFFFFF, true);
                ctx.drawText(textRenderer, Text.literal(AuctionState.topBidder).formatted(Formatting.AQUA), rx + 54, y0 + 57, 0xFFFFFFFF, true);
            } else {
                ctx.drawText(textRenderer, Text.literal("No bids yet").formatted(Formatting.GRAY), rx + 54, y0 + 46, 0xFFFFFFFF, true);
            }
            Text ph = switch (AuctionState.phase) {
                case RUNNING -> Text.literal("\u25B6 " + AuctionState.formatTime(AuctionState.remainingMs())).formatted(Formatting.WHITE);
                case DELAY -> Text.literal("DELAY " + (AuctionState.remainingMs() + 999) / 1000 + "s").formatted(Formatting.GOLD);
                case ENDED -> Text.literal(AuctionState.topBidder != null ? "SOLD" : "NOT SOLD").formatted(AuctionState.topBidder != null ? Formatting.GREEN : Formatting.RED);
                default -> Text.literal("LIVE").formatted(Formatting.RED, Formatting.BOLD);
            };
            ctx.drawText(textRenderer, ph, rx + 54, y0 + 80, 0xFFFFFFFF, true);
        } else {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("?").formatted(Formatting.DARK_GRAY, Formatting.BOLD), pcx, pcy - 4, 0xFFFFFFFF);
            ctx.drawText(textRenderer, Text.literal("Click an item").formatted(Formatting.GRAY), rx + 54, y0 + 42, 0xFFFFFFFF, true);
            ctx.drawText(textRenderer, Text.literal("on the left").formatted(Formatting.GRAY), rx + 54, y0 + 53, 0xFFFFFFFF, true);
        }

        // labels
        label(ctx, "MIN PRICE", rx, y0 + 99);
        label(ctx, "TIMER  +" + VeilingConfig.INSTANCE.delaySeconds + "s delay", rx, y0 + 128);
        if (VeilingConfig.INSTANCE.minPrice > 0) {
            String mt = MoneyUtil.format(VeilingConfig.INSTANCE.minPrice);
            ctx.drawText(textRenderer, Text.literal(mt).formatted(Formatting.GREEN), rx + rw - 4 - textRenderer.getWidth(mt), y0 + 99, 0xFFFFFFFF, false);
        }

        // custom buttons
        for (Ui.Btn b : buttons) b.render(ctx, textRenderer, mouseX, mouseY);

        // status line / hover name
        String line;
        if (hovered != null) line = "\u00A7f" + hovered.stack().getName().getString();
        else if (System.currentTimeMillis() - statusMs < 3000 && !status.isEmpty()) line = status;
        else line = "\u00A78Click = pick  \u2022  " + filtered.size() + " items";
        m.pushMatrix();
        m.translate(x0 + 10, y0 + H - 12);
        m.scale(0.85f, 0.85f);
        ctx.drawText(textRenderer, Text.literal(line), 0, 0, 0xFFFFFFFF, true);
        m.popMatrix();
    }

    private void label(DrawContext ctx, String s, int x, int y) {
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x + 1, y);
        m.scale(0.75f, 0.75f);
        ctx.drawText(textRenderer, Text.literal(s).formatted(Formatting.BOLD), 0, 0, Ui.TEXT_DIM, false);
        m.popMatrix();
    }

    // ---------- duration ----------

    static int parseDur(String raw) {
        if (raw == null) return -1;
        String s = raw.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        if (s.isEmpty()) return -1;
        try {
            if (s.contains(":")) {
                String[] p = s.split(":");
                return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
            }
            int total = 0;
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile("(\\d+)([hms]?)").matcher(s);
            int end = 0;
            while (mm.find()) {
                if (mm.start() != end) return -1;
                end = mm.end();
                int v = Integer.parseInt(mm.group(1));
                switch (mm.group(2)) {
                    case "h" -> total += v * 3600;
                    case "m" -> total += v * 60;
                    default -> total += v;
                }
            }
            return end == s.length() ? total : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    static String formatDur(int sec) {
        if (sec % 60 == 0) return (sec / 60) + "m";
        if (sec > 60) return (sec / 60) + "m" + (sec % 60) + "s";
        return sec + "s";
    }
}
