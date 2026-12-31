package kerosene.chatduel;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class ChatDuel implements ClientModInitializer {
    private static final int MAX_QUEUE = 20;

    private final Deque<String> queue = new ArrayDeque<>();
    private String command = "duel %s";
    private long cooldownMs = 30_000;
    private long lastSent = 0;
    private boolean auto = false;

    @Override
    public void onInitializeClient() {
        Properties config = loadConfig();
        command = config.getProperty("command", command);
        try {
            cooldownMs = Long.parseLong(config.getProperty("cooldownSeconds", "30").trim()) * 1000;
        } catch (NumberFormatException ignored) { }

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("chatduel", "main"));
        KeyMapping accept = key("accept", GLFW.GLFW_KEY_Y, category);
        KeyMapping skip = key("skip", GLFW.GLFW_KEY_K, category);
        KeyMapping toggle = key("auto", GLFW.GLFW_KEY_U, category);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (accept.consumeClick()) sendNext(mc);
            while (skip.consumeClick()) queue.poll();
            while (toggle.consumeClick()) {
                auto = !auto;
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("Auto duel: " + (auto ? "ON" : "OFF")), true);
            }
            if (auto && mc.screen == null && System.currentTimeMillis() - lastSent >= cooldownMs) sendNext(mc);
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("chatduel", "overlay"),
            (graphics, delta) -> render(graphics, accept, skip));

        String channel = config.getProperty("channel", "ttvkerosene56").trim();
        Thread thread = new Thread(new TwitchChat(channel,
            name -> Minecraft.getInstance().execute(() -> add(name))), "ChatDuel-Twitch");
        thread.setDaemon(true);
        thread.start();
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyBindingHelper.registerKeyBinding(
            new KeyMapping("key.chatduel." + name, InputConstants.Type.KEYSYM, code, category));
    }

    private void add(String name) {
        if (queue.size() < MAX_QUEUE && queue.stream().noneMatch(name::equalsIgnoreCase)) queue.add(name);
    }

    private void sendNext(Minecraft mc) {
        if (mc.player == null || queue.isEmpty()) return;
        mc.player.connection.sendCommand(command.replace("%s", queue.poll()));
        lastSent = System.currentTimeMillis();
    }

    private void render(GuiGraphics g, KeyMapping accept, KeyMapping skip) {
        if (queue.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        List<String> lines = new ArrayList<>();
        lines.add("Duel: " + queue.peek() + (auto ? "  (auto)" : ""));
        lines.add("[" + accept.getTranslatedKeyMessage().getString() + "] send  ["
            + skip.getTranslatedKeyMessage().getString() + "] skip");
        if (queue.size() > 1) lines.add("+" + (queue.size() - 1) + " waiting");

        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        g.fill(4, 4, width + 14, 10 + lines.size() * 11, 0xAA000000);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), 9, 8 + i * 11, i == 0 ? 0xFFFFAA00 : 0xFFFFFFFF, true);
        }
    }

    private static Properties loadConfig() {
        Properties p = new Properties();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("chatduel.properties");
        try {
            if (Files.notExists(file)) {
                Files.writeString(file, "channel=ttvkerosene56\ncommand=duel %s\ncooldownSeconds=30\n");
            }
            try (Reader r = Files.newBufferedReader(file)) { p.load(r); }
        } catch (IOException e) {
            System.out.println("[ChatDuel] Config error: " + e.getMessage());
        }
        return p;
    }
}
