package kerosene.chatduel;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.regex.*;

/** Reads Twitch chat anonymously (read-only, no login or token needed). */
final class TwitchChat implements Runnable {
    // Only valid usernames get through, so chat can't sneak extra text into the command.
    private static final Pattern DUEL = Pattern.compile(
        "^:(\\w+)!\\S+ PRIVMSG #\\S+ :!duel\\s+(\\.?[A-Za-z0-9_]{3,16})(?:\\s.*)?$", Pattern.CASE_INSENSITIVE);

    private static final Pattern LAW = Pattern.compile(
        "^:(\\w+)!\\S+ PRIVMSG #\\S+ :!law\\s+(.+)$", Pattern.CASE_INSENSITIVE);

    private final String channel;
    private final BiConsumer<String, String> onDuel; // Twitch name, IGN
    private final BiConsumer<String, String> onLaw;  // Twitch name, law text

    TwitchChat(String channel, BiConsumer<String, String> onDuel, BiConsumer<String, String> onLaw) {
        this.channel = channel.toLowerCase();
        this.onDuel = onDuel;
        this.onLaw = onLaw;
    }

    @Override
    public void run() {
        while (true) {
            try (Socket socket = new Socket("irc.chat.twitch.tv", 6667)) {
                socket.setSoTimeout(360_000); // Twitch pings about every 5 minutes
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                Writer out = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);
                send(out, "NICK justinfan" + ThreadLocalRandom.current().nextInt(10000, 99999));
                send(out, "JOIN #" + channel);

                String line;
                while ((line = in.readLine()) != null) {
                    if (line.startsWith("PING")) {
                        send(out, "PONG" + line.substring(4));
                        continue;
                    }
                    Matcher m = DUEL.matcher(line);
                    if (m.find()) onDuel.accept(m.group(1), m.group(2));
                    Matcher law = LAW.matcher(line);
                    if (law.find()) onLaw.accept(law.group(1), law.group(2));
                }
            } catch (IOException e) {
                System.out.println("[ChatDuel] Twitch connection lost: " + e.getMessage());
            }
            try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
        }
    }

    private static void send(Writer out, String s) throws IOException {
        out.write(s + "\r\n");
        out.flush();
    }
}
