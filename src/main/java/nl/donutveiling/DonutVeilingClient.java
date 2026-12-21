package nl.donutveiling;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import nl.donutveiling.mixin.HandledScreenAccessor;
import org.lwjgl.glfw.GLFW;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DonutVeilingClient implements ClientModInitializer {
    public static final String MOD_ID = "donutveiling";

    private static boolean openMenuNextTick = false;
    private static boolean keyWasDown = false;
    private static boolean menuKeyWasDown = false;

    @Override
    public void onInitializeClient() {
        VeilingConfig.load();

        // Sharp 3D item renderer for the GUI
        net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry.register(ctx -> new SpinItemRenderer(ctx.vertexConsumers()));

        // Zwevend item + biedingen op je scherm
        HudElementRegistry.addLast(Identifier.of(MOD_ID, "veiling"), AuctionHud::render);

        // Betalingen uit de chat halen (alleen serverberichten, geen spelerchat)
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> handleMessage(message.getString()));

        // Item kiezen in /ah (of een andere GUI): muis op item + toets B
        ClientTickEvents.END_CLIENT_TICK.register(DonutVeilingClient::onTick);

        // Commando's
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                ClientCommandManager.literal("dauction")
                        .executes(c -> { openMenuNextTick = true; return 1; })
                        .then(ClientCommandManager.literal("menu")
                                .executes(c -> { openMenuNextTick = true; return 1; }))
                        .then(ClientCommandManager.literal("hand")
                                .executes(c -> {
                                    MinecraftClient mc = MinecraftClient.getInstance();
                                    if (mc.player == null) return 0;
                                    ItemStack hand = mc.player.getMainHandStack();
                                    if (hand.isEmpty()) {
                                        AuctionState.msg(Text.literal("You're not holding anything.").formatted(Formatting.RED));
                                        return 0;
                                    }
                                    AuctionState.start(hand);
                                    return 1;
                                }))
                        .then(ClientCommandManager.literal("stop")
                                .executes(c -> { AuctionState.stop(); return 1; }))
                        .then(ClientCommandManager.literal("reset")
                                .executes(c -> {
                                    AuctionState.resetBids();
                                    AuctionState.msg(Text.literal("Bids cleared.").formatted(Formatting.GRAY));
                                    return 1;
                                }))
                        .then(ClientCommandManager.literal("timer")
                                .executes(c -> { AuctionState.startTimer(VeilingConfig.INSTANCE.timerSeconds); return 1; })
                                .then(ClientCommandManager.argument("time", StringArgumentType.word())
                                        .executes(c -> {
                                            int sec = AuctionScreen.parseDur(StringArgumentType.getString(c, "time"));
                                            if (sec <= 0) {
                                                AuctionState.msg(Text.literal("Invalid time. Example: /dauction timer 2m").formatted(Formatting.RED));
                                                return 0;
                                            }
                                            if (!AuctionState.active) {
                                                AuctionState.msg(Text.literal("Pick an item first.").formatted(Formatting.RED));
                                                return 0;
                                            }
                                            VeilingConfig.INSTANCE.timerSeconds = sec;
                                            VeilingConfig.save();
                                            AuctionState.startTimer(sec);
                                            return 1;
                                        })))
                        .then(ClientCommandManager.literal("min")
                                .then(ClientCommandManager.argument("amount", StringArgumentType.word())
                                        .executes(c -> {
                                            double v = MoneyUtil.parse(StringArgumentType.getString(c, "amount"));
                                            if (v < 0) {
                                                AuctionState.msg(Text.literal("Invalid amount. Example: /dauction min 250k").formatted(Formatting.RED));
                                                return 0;
                                            }
                                            VeilingConfig.INSTANCE.minPrice = v;
                                            VeilingConfig.save();
                                            AuctionState.recalc();
                                            AuctionState.msg(Text.literal("Minimum set to ").formatted(Formatting.GRAY)
                                                    .append(Text.literal(v <= 0 ? "none" : MoneyUtil.format(v)).formatted(Formatting.GOLD)));
                                            return 1;
                                        })))
        ));
    }

    private static void onTick(MinecraftClient client) {
        if (openMenuNextTick) {
            openMenuNextTick = false;
            client.setScreen(new AuctionScreen(null));
        }

        AuctionState.tick();
        if (client.getWindow() == null) return;
        long win = client.getWindow().getHandle();

        // Right Shift opens/closes the menu
        boolean menuDown = GLFW.glfwGetKey(win, VeilingConfig.INSTANCE.menuKey) == GLFW.GLFW_PRESS;
        if (menuDown && !menuKeyWasDown) {
            if (client.currentScreen == null) client.setScreen(new AuctionScreen(null));
            else if (client.currentScreen instanceof AuctionScreen s && !(s.getFocused() instanceof TextFieldWidget)) s.close();
        }
        menuKeyWasDown = menuDown;

        boolean down = GLFW.glfwGetKey(win, VeilingConfig.INSTANCE.selectKey) == GLFW.GLFW_PRESS;

        if (down && !keyWasDown && client.currentScreen instanceof HandledScreen<?> screen
                && !(screen.getFocused() instanceof TextFieldWidget)) {
            Slot slot = ((HandledScreenAccessor) screen).donutveiling$getFocusedSlot();
            if (slot != null && slot.hasStack()) {
                AuctionState.start(slot.getStack());
            }
        }
        keyWasDown = down;
    }

    private static void handleMessage(String raw) {
        if (!AuctionState.active || raw == null) return;
        String text = raw.replaceAll("§.", "").trim();
        for (Pattern p : VeilingConfig.INSTANCE.patterns()) {
            Matcher m = p.matcher(text);
            if (!m.find()) continue;
            // Bescherming: als er een ':' vóór het bericht staat is het waarschijnlijk
            // een speler die nep-tekst in de chat typt ("Henk: Steve paid you $1B").
            if (text.substring(0, m.start()).contains(":")) continue;
            String name;
            String amount;
            try {
                name = m.group("name");
                amount = m.group("amount");
            } catch (IllegalArgumentException e) {
                continue;
            }
            double v = MoneyUtil.parse(amount);
            if (v > 0 && name != null) {
                AuctionState.onPayment(name, v);
                return;
            }
        }
    }
}
