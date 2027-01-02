package kerosene.chatduel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Laws written by viewers who beat the streamer. Display only: law text is never run as a command. */
final class LawBook {
    static final int MAX_LAWS = 5;
    static final int STREAK_FOR_BURN = 3;

    record Law(String author, String text) { }

    private final Path file;
    private final List<Law> laws = new ArrayList<>();
    private String lawmaker; // Twitch name allowed to write the next law
    private int streak;
    private int burns;

    LawBook(Path file) {
        this.file = file;
        if (Files.notExists(file)) return;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t", 2);
                if (parts.length == 2 && laws.size() < MAX_LAWS) laws.add(new Law(parts[0], parts[1]));
            }
        } catch (IOException e) {
            System.out.println("[ChatDuel] Could not read laws: " + e.getMessage());
        }
    }

    List<Law> laws() { return laws; }
    String lawmaker() { return lawmaker; }
    int streak() { return streak; }
    int burns() { return burns; }

    /** The streamer won. Returns true if this win earned a burn. */
    boolean won() {
        if (++streak < STREAK_FOR_BURN) return false;
        streak = 0;
        burns++;
        return true;
    }

    /** The streamer lost to this viewer. */
    void lost(String viewer) {
        streak = 0;
        lawmaker = viewer;
    }

    /** Adds a law if this viewer has earned one. A sixth law replaces the oldest. */
    boolean write(String viewer, String raw) {
        if (lawmaker == null || !lawmaker.equalsIgnoreCase(viewer)) return false;
        String text = raw.replaceAll("[\\p{Cc}\\p{Cf}\u00a7]", "").trim();
        if (text.isEmpty()) return false;
        if (text.length() > 60) text = text.substring(0, 60);
        if (laws.size() >= MAX_LAWS) laws.remove(0);
        laws.add(new Law(viewer, text));
        lawmaker = null;
        save();
        return true;
    }

    /** number is 1-based, as shown on screen. Free for vetoes; burning spends an earned burn. */
    boolean remove(int number, boolean spendBurn) {
        if (number < 1 || number > laws.size() || (spendBurn && burns == 0)) return false;
        if (spendBurn) burns--;
        laws.remove(number - 1);
        save();
        return true;
    }

    private void save() {
        try {
            Files.write(file, laws.stream().map(l -> l.author() + "\t" + l.text()).toList(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.out.println("[ChatDuel] Could not save laws: " + e.getMessage());
        }
    }
}
