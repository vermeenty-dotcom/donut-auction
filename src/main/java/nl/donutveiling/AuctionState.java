package nl.donutveiling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The current auction: item, bids, timer and animation moments. */
public final class AuctionState {
    private AuctionState() {}

    public enum Phase { IDLE, RUNNING, DELAY, ENDED }

    public record Payment(String name, double amount, double total, long timeMs, boolean newTop, boolean belowMin) {}
    public record Bidder(String name, double total) {}

    public static ItemStack item = ItemStack.EMPTY;
    public static boolean active = false;

    /** Total paid per player (paying twice = raising the bid). */
    private static final Map<String, Double> totals = new LinkedHashMap<>();
    private static final Map<String, String> displayNames = new HashMap<>();
    public static final ArrayDeque<Payment> feed = new ArrayDeque<>();

    public static String topBidder = null;
    public static double topBid = 0;

    public static long startMs = 0;
    public static long spinStartMs = -1;
    public static long flashMs = -1;

    // ---- timer ----
    public static Phase phase = Phase.IDLE;
    public static long timerEndMs = 0;
    public static long delayEndMs = 0;
    public static long endedMs = 0;
    private static int lastBeepSecond = -1;
    /** How long SOLD / NOT SOLD stays on screen before everything resets. */
    public static final long RESULT_SHOW_MS = 8000;

    public static void start(ItemStack stack) {
        item = stack.copy();
        item.setCount(1);
        active = true;
        resetBids();
        phase = Phase.IDLE;
        startMs = System.currentTimeMillis();
        spinStartMs = startMs;
        flashMs = -1;
        play(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.6f);
        msg(Text.literal("Auction started for ").formatted(Formatting.GRAY)
                .append(item.getName().copy().formatted(Formatting.GOLD))
                .append(Text.literal(". Bids come in via /pay.").formatted(Formatting.GRAY)));
    }

    public static void stop() {
        if (!active) return;
        active = false;
        phase = Phase.IDLE;
        if (topBidder != null) {
            msg(Text.literal("Auction stopped. Highest bid: ").formatted(Formatting.GRAY)
                    .append(Text.literal(MoneyUtil.format(topBid)).formatted(Formatting.GOLD))
                    .append(Text.literal(" from ").formatted(Formatting.GRAY))
                    .append(Text.literal(topBidder).formatted(Formatting.AQUA)));
        } else {
            msg(Text.literal("Auction stopped. No valid bids.").formatted(Formatting.GRAY));
        }
    }

    public static void resetBids() {
        totals.clear();
        displayNames.clear();
        feed.clear();
        topBidder = null;
        topBid = 0;
    }

    public static boolean minOk(double amount) {
        double min = VeilingConfig.INSTANCE.minPrice;
        return min <= 0 || amount >= min;
    }

    // ---------- timer ----------

    public static void startTimer(int seconds) {
        if (!active) return;
        if (phase == Phase.ENDED) newRound();
        if (seconds <= 0) seconds = VeilingConfig.INSTANCE.timerSeconds;
        phase = Phase.RUNNING;
        timerEndMs = System.currentTimeMillis() + seconds * 1000L;
        lastBeepSecond = -1;
        play(SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
        msg(Text.literal("Timer started: ").formatted(Formatting.GRAY)
                .append(Text.literal(formatTime(seconds * 1000L)).formatted(Formatting.WHITE))
                .append(Text.literal(" + " + VeilingConfig.INSTANCE.delaySeconds + "s stream delay").formatted(Formatting.GRAY)));
    }

    public static void stopTimer() {
        if (phase == Phase.RUNNING || phase == Phase.DELAY) phase = Phase.IDLE;
    }

    public static long remainingMs() {
        long now = System.currentTimeMillis();
        return switch (phase) {
            case RUNNING -> Math.max(0, timerEndMs - now);
            case DELAY -> Math.max(0, delayEndMs - now);
            default -> 0;
        };
    }

    public static String formatTime(long ms) {
        long s = (ms + 999) / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    /** Fresh start: forget all payments of the previous auction. */
    public static void newRound() {
        resetBids();
        phase = Phase.IDLE;
        spinStartMs = -1;
        flashMs = -1;
    }

    /** Called every client tick. */
    public static void tick() {
        if (!active) return;
        long now = System.currentTimeMillis();
        if (phase == Phase.ENDED && now - endedMs > RESULT_SHOW_MS) {
            newRound();
            msg(Text.literal("Ready for a new auction. All payments cleared.").formatted(Formatting.GRAY));
            return;
        }
        if (phase == Phase.RUNNING) {
            long rem = timerEndMs - now;
            beep(rem);
            if (rem <= 0) {
                phase = Phase.DELAY;
                delayEndMs = now + VeilingConfig.INSTANCE.delaySeconds * 1000L;
                lastBeepSecond = -1;
                play(SoundEvents.BLOCK_NOTE_BLOCK_BELL, 1f, 1.0f);
                msg(Text.literal("Timer done! Stream delay: ").formatted(Formatting.GOLD)
                        .append(Text.literal(VeilingConfig.INSTANCE.delaySeconds + "s").formatted(Formatting.WHITE))
                        .append(Text.literal(" (late payments still count)").formatted(Formatting.GRAY)));
            }
        } else if (phase == Phase.DELAY) {
            long rem = delayEndMs - now;
            beep(rem);
            if (rem <= 0) {
                phase = Phase.ENDED;
                endedMs = now;
                spinStartMs = now;
                flashMs = now;
                if (topBidder != null) {
                    play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                    msg(Text.literal("SOLD to ").formatted(Formatting.GREEN, Formatting.BOLD)
                            .append(Text.literal(topBidder).formatted(Formatting.AQUA))
                            .append(Text.literal(" for ").formatted(Formatting.GREEN))
                            .append(Text.literal(MoneyUtil.format(topBid)).formatted(Formatting.GOLD)));
                } else {
                    play(SoundEvents.ENTITY_VILLAGER_NO, 1f, 1f);
                    msg(Text.literal("Auction ended: no bid at or above the minimum. Don't sell!").formatted(Formatting.RED));
                }
            }
        }
    }

    private static void beep(long rem) {
        int sec = (int) ((rem + 999) / 1000);
        if (sec >= 1 && sec <= 5 && sec != lastBeepSecond) {
            lastBeepSecond = sec;
            play(SoundEvents.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f + (5 - sec) * 0.1f);
        }
    }

    // ---------- payments ----------

    /** Called when someone pays you. */
    public static void onPayment(String name, double amount) {
        if (!active || amount <= 0 || phase == Phase.ENDED) return;
        String key = name.toLowerCase();
        displayNames.put(key, name);
        double total = totals.merge(key, amount, Double::sum);
        long now = System.currentTimeMillis();

        boolean ok = minOk(total);
        boolean newTop = ok && total > topBid;
        if (newTop) {
            boolean wasOther = topBidder != null && !topBidder.equalsIgnoreCase(name);
            topBid = total;
            topBidder = name;
            spinStartMs = now;
            flashMs = now;
            play(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, wasOther ? 1.5f : 1.2f);
        } else {
            play(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, ok ? 1.0f : 0.6f);
        }

        feed.addFirst(new Payment(name, amount, total, now, newTop, !ok));
        while (feed.size() > 8) feed.removeLast();
    }

    /** Only players whose total is at or above the minimum. */
    public static List<Bidder> leaderboard() {
        List<Bidder> list = new ArrayList<>();
        for (Map.Entry<String, Double> e : totals.entrySet()) {
            if (!minOk(e.getValue())) continue;
            list.add(new Bidder(displayNames.getOrDefault(e.getKey(), e.getKey()), e.getValue()));
        }
        list.sort((a, b) -> Double.compare(b.total(), a.total()));
        return list;
    }

    /** Recalculate the top bid (e.g. after the minimum changed). */
    public static void recalc() {
        List<Bidder> b = leaderboard();
        if (b.isEmpty()) {
            topBidder = null;
            topBid = 0;
        } else {
            topBidder = b.get(0).name();
            topBid = b.get(0).total();
        }
    }

    public static double totalOf(String name) {
        return totals.getOrDefault(name.toLowerCase(), 0.0);
    }

    // ---------- helpers ----------

    static void msg(Text t) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("[").formatted(Formatting.DARK_GRAY)
                    .append(Text.literal("Auction").formatted(Formatting.LIGHT_PURPLE))
                    .append(Text.literal("] ").formatted(Formatting.DARK_GRAY))
                    .append(t), false);
        }
    }

    static void play(SoundEvent sound, float volume, float pitch) {
        if (!VeilingConfig.INSTANCE.sound) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.playSound(sound, volume, pitch);
    }

    static void play(RegistryEntry<SoundEvent> sound, float volume, float pitch) {
        play(sound.value(), volume, pitch);
    }
}
