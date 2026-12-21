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

/** Houdt de huidige veiling bij: item, biedingen, hoogste bod en animatie-momenten. */
public final class AuctionState {
    private AuctionState() {}

    public record Payment(String name, double amount, double total, long timeMs, boolean newTop) {}
    public record Bidder(String name, double total) {}

    public static ItemStack item = ItemStack.EMPTY;
    public static boolean active = false;

    /** Totaal betaald per speler (zelfde speler 2x betalen = bod verhoogd). */
    private static final Map<String, Double> totals = new LinkedHashMap<>();
    private static final Map<String, String> displayNames = new HashMap<>();
    public static final ArrayDeque<Payment> feed = new ArrayDeque<>();

    public static String topBidder = null;
    public static double topBid = 0;

    public static long startMs = 0;
    public static long spinStartMs = -1;
    public static long flashMs = -1;
    public static boolean minReached = false;

    public static void start(ItemStack stack) {
        item = stack.copy();
        item.setCount(1);
        active = true;
        totals.clear();
        displayNames.clear();
        feed.clear();
        topBidder = null;
        topBid = 0;
        minReached = false;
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
        if (topBidder != null) {
            boolean ok = minOk(topBid);
            msg(Text.literal("Auction stopped. Highest bid: ").formatted(Formatting.GRAY)
                    .append(Text.literal(MoneyUtil.format(topBid)).formatted(Formatting.GOLD))
                    .append(Text.literal(" from ").formatted(Formatting.GRAY))
                    .append(Text.literal(topBidder).formatted(Formatting.AQUA))
                    .append(ok ? Text.literal("  ✔ above minimum").formatted(Formatting.GREEN)
                               : Text.literal("  ✘ below minimum, don't sell!").formatted(Formatting.RED)));
        } else {
            msg(Text.literal("Auction stopped. There were no bids.").formatted(Formatting.GRAY));
        }
    }

    public static void resetBids() {
        totals.clear();
        displayNames.clear();
        feed.clear();
        topBidder = null;
        topBid = 0;
        minReached = false;
    }

    public static boolean minOk(double amount) {
        double min = VeilingConfig.INSTANCE.minPrice;
        return min <= 0 || amount >= min;
    }

    /** Wordt aangeroepen als iemand jou betaalt. */
    public static void onPayment(String name, double amount) {
        if (!active || amount <= 0) return;
        String key = name.toLowerCase();
        displayNames.put(key, name);
        double total = totals.merge(key, amount, Double::sum);
        long now = System.currentTimeMillis();

        boolean newTop = total > topBid;
        if (newTop) {
            boolean wasOther = topBidder != null && !topBidder.equalsIgnoreCase(name);
            topBid = total;
            topBidder = name;
            spinStartMs = now;
            flashMs = now;

            boolean ok = minOk(total);
            if (ok && !minReached && VeilingConfig.INSTANCE.minPrice > 0) {
                minReached = true;
                play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.0f);
            } else if (ok) {
                play(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, wasOther ? 1.5f : 1.2f);
            } else {
                // Overboden, maar nog onder het minimum: zachter geluidje
                play(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 0.8f);
            }
        } else {
            play(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 1.0f);
        }

        feed.addFirst(new Payment(name, amount, total, now, newTop));
        while (feed.size() > 8) feed.removeLast();
    }

    public static List<Bidder> leaderboard() {
        List<Bidder> list = new ArrayList<>();
        for (Map.Entry<String, Double> e : totals.entrySet()) {
            list.add(new Bidder(displayNames.getOrDefault(e.getKey(), e.getKey()), e.getValue()));
        }
        list.sort((a, b) -> Double.compare(b.total(), a.total()));
        return list;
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
