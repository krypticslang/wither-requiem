package com.witherrequiem.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * The group's noticeboard: a small text file on the internet saying when the next night is, which attempt it is and
 * anything worth announcing. Outside an event the game stays as it was made.
 */
public final class Schedule {
    private static final ZoneOffset HOME_ZONE = ZoneOffset.of("-05:00");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd H:mm");

    private static volatile Map<String, String> board = Map.of();
    private static volatile boolean fetched;
    private static long askedAt;
    private static boolean live;

    private static Path copy() { return FMLPaths.CONFIGDIR.get().resolve("witherfall-evento.txt"); }

    /** Where the board is; only the built jar carries it. */
    private static String address() {
        try (var in = Schedule.class.getResourceAsStream("/assets/witherrequiem/evento.url")) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return "";
        }
    }

    /** The last board seen serves until the new one arrives, or when there is no internet. */
    static void start() {
        try {
            if (Files.exists(copy())) board = parse(Files.readString(copy()));
        } catch (IOException ignored) {
        }
        refresh();
    }

    static void refresh() {
        if (askedAt != 0 && Util.getMillis() - askedAt < 60_000) return;
        askedAt = Util.getMillis();
        String address = address();
        if (address.isEmpty()) return;
        Util.backgroundExecutor().execute(() -> {
            try {
                var connection = new URL(address).openConnection();
                connection.setConnectTimeout(5_000);
                connection.setReadTimeout(5_000);
                try (var in = connection.getInputStream()) {
                    String text = new String(in.readNBytes(4_096), StandardCharsets.UTF_8);
                    board = parse(text);
                    fetched = true;
                    Files.writeString(copy(), text);
                }
            } catch (IOException e) {
                com.mojang.logging.LogUtils.getLogger().info("Could not read the event board: {}", e.toString());
            }
        });
    }

    private static Map<String, String> parse(String text) {
        Map<String, String> found = new HashMap<>();
        for (String line : text.split("\n")) {
            int colon = line.indexOf(':');
            if (line.startsWith("#") || colon < 0) continue;
            found.put(line.substring(0, colon).trim().toLowerCase(java.util.Locale.ROOT), line.substring(colon + 1).trim());
        }
        return found;
    }

    private static String value(String key) { return board.getOrDefault(key, ""); }

    private static int number(String key, int otherwise) {
        try { return Integer.parseInt(value(key)); }
        catch (NumberFormatException e) { return otherwise; }
    }

    /** The event's opening time, or null when none is set. */
    private static Instant opens() {
        try { return LocalDateTime.parse(value("evento"), WHEN).toInstant(HOME_ZONE); }
        catch (java.time.format.DateTimeParseException e) { return null; }
    }

    /** True from the moment the event opens; once the show has begun it lasts until the game is closed. */
    public static boolean live() {
        if (live) return true;
        // "ahora" is only believed when it has just been read, never from an old copy.
        if (fetched && value("evento").equalsIgnoreCase("ahora")) return live = true;
        Instant opens = opens(), now = Instant.now();
        return live = opens != null && !now.isBefore(opens) && now.isBefore(opens.plus(Duration.ofHours(number("duracion", 4))));
    }

    static int attempt() { return Math.max(1, number("intento", 1)); }

    /** How long until the night opens, or null when none lies ahead. */
    static Duration left() {
        Instant opens = opens(), now = Instant.now();
        return opens != null && now.isBefore(opens) ? Duration.between(now, opens) : null;
    }

    static String announcement() { return value("anuncio"); }

    /** The exact clock: "1 d 02:03:04", or without the days on the last one. Rounded up, so zero is the moment itself. */
    static String clock(Duration left) {
        long all = (left.toMillis() + 999) / 1000, days = all / 86_400;
        String time = String.format("%02d:%02d:%02d", all / 3_600 % 24, all / 60 % 60, all % 60);
        return days > 0 ? days + " d " + time : time;
    }

    /** White while there is time, yellow inside the last hour, red inside ten minutes, blinking in the last one. */
    static int colour(Duration left) {
        long seconds = left.toSeconds();
        if (seconds >= 3_600) return 0xFFFFFF;
        if (seconds >= 600) return 0xFFE14D;
        return seconds < 60 && Util.getMillis() % 600 < 300 ? 0x8A1020 : 0xFF3040;
    }
    private Schedule() {}
}
