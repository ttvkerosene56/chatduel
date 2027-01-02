package kerosene.chatduel;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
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

    private record Challenger(String viewer, String ign) { }

    private final Deque<Challenger> queue = new ArrayDeque<>();
    private Challenger current; // duel sent, waiting for a result
    private LawBook book;
    int hudX = 4, hudY = 4;
    private boolean openEditor;
    private boolean autoResult = true;
    private boolean wasDead, opponentWasDead;
    private String command = "duel %s";
    private long cooldownMs = 30_000;
    private long lastSent = 0;
    private boolean auto = false;

    @Override
    public void onInitializeClient() {
        Properties config = loadConfig();
        if (!Boolean.parseBoolean(config.getProperty("enabled", "true").trim())) {
            System.out.println("[ChatDuel] Mod is disabled in config/chatduel.properties.");
            return;
        }
        command = config.getProperty("command", command);
        try {
            cooldownMs = Long.parseLong(config.getProperty("cooldownSeconds", "30").trim()) * 1000;
        } catch (NumberFormatException ignored) { }

        book = new LawBook(FabricLoader.getInstance().getConfigDir().resolve("chatduel-laws.txt"));

        autoResult = Boolean.parseBoolean(config.getProperty("autoResult", "true").trim());
        hudX = number(config, "hudX", 4);
        hudY = number(config, "hudY", 4);

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("chatduel", "main"));
        KeyMapping accept = key("accept", GLFW.GLFW_KEY_Y, config.getProperty("keyAccept"), category);
        KeyMapping skip = key("skip", GLFW.GLFW_KEY_K, config.getProperty("keySkip"), category);
        KeyMapping toggle = key("auto", GLFW.GLFW_KEY_U, config.getProperty("keyAuto"), category);

        KeyMapping won = key("won", GLFW.GLFW_KEY_H, config.getProperty("keyWon"), category);
        KeyMapping lost = key("lost", GLFW.GLFW_KEY_J, config.getProperty("keyLost"), category);
        registerCommands();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (accept.consumeClick()) sendNext(mc);
            while (skip.consumeClick()) queue.poll();
            if (openEditor && mc.screen == null) { // waits for the chat screen to close
                openEditor = false;
                mc.setScreen(new HudEditor(this));
            }
            if (autoResult) checkDeaths(mc);
            while (won.consumeClick()) result(mc, true);
            while (lost.consumeClick()) result(mc, false);
            while (toggle.consumeClick()) {
                auto = !auto;
                if (mc.player != null) mc.player.displayClientMessage(Component.literal("Auto duel: " + (auto ? "ON" : "OFF")), true);
            }
            if (auto && current == null && mc.screen == null && System.currentTimeMillis() - lastSent >= cooldownMs) sendNext(mc);
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("chatduel", "overlay"),
            (graphics, delta) -> render(graphics, accept, skip));

        String channel = config.getProperty("channel", "ttvkerosene56").trim();
        Thread thread = new Thread(new TwitchChat(channel,
            (viewer, ign) -> Minecraft.getInstance().execute(() -> add(viewer, ign)),
            (viewer, text) -> Minecraft.getInstance().execute(() -> book.write(viewer, text))), "ChatDuel-Twitch");
        thread.setDaemon(true);
        thread.start();
    }

    private static KeyMapping key(String name, int fallbackCode, String configured, KeyMapping.Category category) {
        InputConstants.Key parsed = parseKey(configured, fallbackCode);
        KeyMapping mapping = KeyBindingHelper.registerKeyBinding(
            new KeyMapping("key.chatduel." + name, parsed.getType(), parsed.getValue(), category));
        if (configured != null && !configured.isBlank()) {
            mapping.setKey(parsed);
        }
        return mapping;
    }

    private static InputConstants.Key parseKey(String raw, int fallbackCode) {
        InputConstants.Key fallback = InputConstants.Type.KEYSYM.getOrCreate(fallbackCode);
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim();
        if (trimmed.equalsIgnoreCase("none") || trimmed.equalsIgnoreCase("unbound")) {
            return InputConstants.UNKNOWN;
        }
        String keyName = trimmed.startsWith("key.") ? trimmed : "key.keyboard." + normalizeKeyToken(trimmed);
        try {
            return InputConstants.getKey(keyName);
        } catch (IllegalArgumentException e) {
            System.out.println("[ChatDuel] Invalid keybind '" + trimmed + "', using default.");
            return fallback;
        }
    }

    private static String normalizeKeyToken(String token) {
        String lower = token.toLowerCase(Locale.ROOT).replace(' ', '.').replace('_', '.');
        return switch (lower) {
            case "esc" -> "escape";
            case "ctrl" -> "left.control";
            case "shift" -> "left.shift";
            case "alt" -> "left.alt";
            default -> lower;
        };
    }

    private void add(String viewer, String ign) {
        if (queue.size() < MAX_QUEUE && queue.stream().noneMatch(c -> c.ign().equalsIgnoreCase(ign))) {
            queue.add(new Challenger(viewer, ign));
        }
    }

    private void sendNext(Minecraft mc) {
        if (mc.player == null || queue.isEmpty()) return;
        current = queue.poll();
        mc.player.connection.sendCommand(command.replace("%s", current.ign()));
        lastSent = System.currentTimeMillis();
    }

    /** Your death is a loss; the opponent's death is a win. Only a fresh death after the request counts. */
    private void checkDeaths(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        boolean dead = mc.player.isDeadOrDying();
        boolean opponentDead = current != null && mc.level.players().stream().anyMatch(p ->
            p.getScoreboardName().equalsIgnoreCase(current.ign()) && p.isDeadOrDying());
        if (current != null) {
            if (dead && !wasDead) result(mc, false);
            else if (opponentDead && !opponentWasDead) result(mc, true);
        }
        wasDead = dead;
        opponentWasDead = opponentDead;
    }

    private void result(Minecraft mc, boolean streamerWon) {
        if (mc.player == null || current == null) return;
        String message;
        if (streamerWon) {
            message = book.won() ? "Burn earned: /laws burn <number>" : "Win streak: " + book.streak();
        } else {
            book.lost(current.viewer());
            message = current.viewer() + " can now type !law in chat";
        }
        current = null;
        lastSent = System.currentTimeMillis();
        mc.player.displayClientMessage(Component.literal(message), true);
    }

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
            ClientCommandManager.literal("laws")
                .then(ClientCommandManager.literal("hud").executes(ctx -> {
                    openEditor = true;
                    return 1;
                }))
                .then(removal("veto", false))
                .then(removal("burn", true))
                .then(ClientCommandManager.literal("cancel").executes(ctx -> {
                    current = null;
                    ctx.getSource().sendFeedback(Component.literal("Current duel cleared."));
                    return 1;
                }))));
    }

    private com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>
            removal(String name, boolean spendBurn) {
        return ClientCommandManager.literal(name).then(
            ClientCommandManager.argument("number", IntegerArgumentType.integer(1, LawBook.MAX_LAWS)).executes(ctx -> {
                boolean ok = book.remove(IntegerArgumentType.getInteger(ctx, "number"), spendBurn);
                ctx.getSource().sendFeedback(Component.literal(ok ? "Law removed."
                    : "Nothing removed. Check the number" + (spendBurn ? " and that you have a burn." : ".")));
                return ok ? 1 : 0;
            }));
    }

    private void render(GuiGraphics g, KeyMapping accept, KeyMapping skip) {
        if (Minecraft.getInstance().screen instanceof HudEditor) return; // the editor draws it
        List<String> lines = lines(accept.getTranslatedKeyMessage().getString(), skip.getTranslatedKeyMessage().getString());
        if (!lines.isEmpty()) draw(g, lines);
    }

    private List<String> lines(String acceptKey, String skipKey) {
        List<String> lines = new ArrayList<>();
        if (current != null) lines.add("Dueling " + current.ign());
        if (!queue.isEmpty()) {
            lines.add("Next: " + queue.peek().ign() + (auto ? "  (auto)" : ""));
            lines.add("[" + acceptKey + "] send  [" + skipKey + "] skip");
            if (queue.size() > 1) lines.add("+" + (queue.size() - 1) + " waiting");
        }
        if (book.lawmaker() != null) lines.add(book.lawmaker() + ", type !law <your law>");
        if (!book.laws().isEmpty()) {
            lines.add("Law Book" + (book.burns() > 0 ? "  (burns: " + book.burns() + ")" : ""));
            for (int i = 0; i < book.laws().size(); i++) {
                LawBook.Law law = book.laws().get(i);
                lines.add((i + 1) + ". " + law.text() + " (" + law.author() + ")");
            }
        }
        return lines;
    }

    List<String> sampleLines() {
        return List.of("Dueling Steve", "Next: Alex", "Law Book", "1. no golden apples (viewer)");
    }

    void draw(GuiGraphics g, List<String> lines) {
        var font = Minecraft.getInstance().font;
        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        int height = 6 + lines.size() * 11;
        // keep the box on screen if the window or GUI scale shrinks
        int x = Math.max(0, Math.min(hudX, g.guiWidth() - width - 10));
        int y = Math.max(0, Math.min(hudY, g.guiHeight() - height));
        g.fill(x, y, x + width + 10, y + height, 0xAA000000);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), x + 5, y + 4 + i * 11, i == 0 ? 0xFFFFAA00 : 0xFFFFFFFF, true);
        }
    }

    private static int number(Properties config, String key, int fallback) {
        try {
            return Integer.parseInt(config.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    void savePosition() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("chatduel.properties");
        try {
            List<String> out = new ArrayList<>(Files.readAllLines(file));
            out.removeIf(line -> line.startsWith("hudX") || line.startsWith("hudY"));
            out.add("hudX=" + hudX);
            out.add("hudY=" + hudY);
            Files.write(file, out);
        } catch (IOException e) {
            System.out.println("[ChatDuel] Could not save HUD position: " + e.getMessage());
        }
    }

    private static Properties loadConfig() {
        Properties p = new Properties();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("chatduel.properties");
        try {
            if (Files.notExists(file)) {
                Files.writeString(file,
                    "enabled=true\n"
                    + "channel=ttvkerosene56\n"
                    + "command=duel %s\n"
                    + "cooldownSeconds=30\n"
                    + "# Keybinds: key name (Y, K, U, F6, SPACE, NONE) or Minecraft key (key.keyboard.y, key.mouse.4)\n"
                    + "keyAccept=Y\n"
                    + "keySkip=K\n"
                    + "keyAuto=U\n"
                    + "keyWon=H\n"
                    + "keyLost=J\n");
            }
            try (Reader r = Files.newBufferedReader(file)) { p.load(r); }

            StringBuilder missing = new StringBuilder();
            if (!p.containsKey("enabled")) { p.setProperty("enabled", "true"); missing.append("enabled=true\n"); }
            if (!p.containsKey("keyAccept")) { p.setProperty("keyAccept", "Y"); missing.append("keyAccept=Y\n"); }
            if (!p.containsKey("keySkip")) { p.setProperty("keySkip", "K"); missing.append("keySkip=K\n"); }
            if (!p.containsKey("keyAuto")) { p.setProperty("keyAuto", "U"); missing.append("keyAuto=U\n"); }
            if (!p.containsKey("keyWon")) { p.setProperty("keyWon", "H"); missing.append("keyWon=H\n"); }
            if (!p.containsKey("keyLost")) { p.setProperty("keyLost", "J"); missing.append("keyLost=J\n"); }
            if (!missing.isEmpty()) {
                String existing = Files.readString(file);
                String prefix = existing.endsWith("\n") || existing.isEmpty() ? "" : "\n";
                Files.writeString(file, existing + prefix + missing, StandardOpenOption.TRUNCATE_EXISTING);
            }
        } catch (IOException e) {
            System.out.println("[ChatDuel] Config error: " + e.getMessage());
        }
        return p;
    }
}
