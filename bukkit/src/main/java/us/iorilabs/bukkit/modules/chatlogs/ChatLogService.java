package us.iorilabs.bukkit.modules.chatlogs;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.language.CoreLanguage;
import us.iorilabs.bukkit.storage.StoragePaths;

public final class ChatLogService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Pattern DATE_IN_NAME = Pattern.compile("(\\d{4}-\\d{2}-\\d{2})");
    private static final int MAX_TRACKED = 512;

    private final IoriCorePlugin plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "ioricore-chat-logs");
        thread.setDaemon(true);
        return thread;
    });

    // ~ Solo lo toca el hilo de logs.
    private final Map<File, LogFile> tracked = new HashMap<>();

    private File logsRoot;
    private String serverId = "server";
    private boolean useUuidFolder;
    private int maxLines = 100_000;
    private int purgeDays = 60;
    private Set<String> redactedCommands = new HashSet<>();

    public ChatLogService(IoriCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void load(FileConfiguration settings) {
        serverId = settings.getString("SETTINGS.SERVER-NAME", "server");
        useUuidFolder = "UUID".equalsIgnoreCase(settings.getString("CHAT-LOGS.PLAYER-FOLDER", "NAME"));
        maxLines = Math.max(100, settings.getInt("CHAT-LOGS.MAX-LINES", 100_000));
        purgeDays = Math.max(0, settings.getInt("CHAT-LOGS.PURGE-DAYS", 60));
        redactedCommands = new HashSet<>();
        for (String entry : settings.getStringList("CHAT-LOGS.REDACT-COMMANDS")) {
            if (entry != null && !entry.trim().isEmpty()) redactedCommands.add(entry.trim().toLowerCase(Locale.ROOT));
        }
        logsRoot = StoragePaths.logs(plugin);
        executor.execute(this::purge);
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    public void logChat(Player player, String message) {
        if (player == null || message == null) return;

        Author author = author(player);
        LocalDateTime now = LocalDateTime.now();
        String line = line(now, author, message);
        executor.execute(() -> append(playerFile(author, "chat", now), playerHeader(author, now), "Messages", line));
    }

    public void logCommand(Player player, String command, boolean blocked) {
        if (player == null || command == null) return;

        Author author = author(player);
        LocalDateTime now = LocalDateTime.now();
        String typed = redact(command.startsWith("/") ? command : "/" + command);
        String line = line(now, author, typed) + (blocked ? " [! BLOCKED]" : " [✓ ALLOWED]");
        executor.execute(() -> {
            append(playerFile(author, "commands", now), playerHeader(author, now), "Commands", line);
            append(serverFile("commands", now), serverHeader(now), "Commands", line);
        });
    }

    private Author author(Player player) {
        String folder = useUuidFolder ? player.getUniqueId().toString() : player.getName();
        return new Author(folder, player.getName(), player.getUniqueId().toString(), rankOf(player));
    }

    private String rankOf(Player player) {
        CoreLanguage language = plugin.language();
        if (player.hasPermission("ioricore.rank.owner") || player.isOp()) return language.plain("CHAT-LOGS.RANK.OWNER");
        if (player.hasPermission("ioricore.staff") || player.hasPermission("ioricore.rank.staff")) {
            return language.plain("CHAT-LOGS.RANK.STAFF");
        }
        if (player.hasPermission("ioricore.logs.donor") || player.hasPermission("ioricore.rank.donor")) {
            return language.plain("CHAT-LOGS.RANK.DONOR");
        }
        return language.plain("CHAT-LOGS.RANK.PLAYER");
    }

    private String line(LocalDateTime when, Author author, String body) {
        return "[" + TIME.format(when) + "] (" + serverId + ") [" + author.rank() + "] " + author.name() + ": " + body;
    }

    private File playerFile(Author author, String kind, LocalDateTime when) {
        return new File(logsRoot, "players/" + author.folder() + "/" + kind + "-" + DATE.format(when) + ".log");
    }

    private File serverFile(String kind, LocalDateTime when) {
        return new File(logsRoot, "server/" + kind + "-" + DATE.format(when) + ".log");
    }

    private List<String> playerHeader(Author author, LocalDateTime when) {
        return List.of(
            "Player: " + author.name(),
            "UUID: " + author.uuid(),
            "Rank: " + author.rank(),
            "Server: " + serverId,
            "Date: " + DATE.format(when)
        );
    }

    private List<String> serverHeader(LocalDateTime when) {
        return List.of("Server: " + serverId, "Date: " + DATE.format(when));
    }

    private void append(File file, List<String> header, String counted, String line) {
        try {
            LogFile log = tracked.get(file);
            if (log == null) {
                if (tracked.size() >= MAX_TRACKED) tracked.clear();
                log = file.exists() ? LogFile.open(file) : LogFile.create(file, header, counted);
                tracked.put(file, log);
            }
            log.append(line);
            if (log.lines() > maxLines) {
                log.keepLast(maxLines - maxLines / 10);
                tracked.remove(file);
            }
        } catch (IOException ex) {
            tracked.remove(file);
            plugin.getLogger().log(Level.WARNING, "Failed to write log " + file.getName(), ex);
        }
    }

    private String redact(String command) {
        String[] parts = command.substring(1).trim().split("\\s+");
        if (parts.length < 2) return command;
        String label = parts[0].toLowerCase(Locale.ROOT);
        int namespace = label.indexOf(':');
        if (namespace >= 0) label = label.substring(namespace + 1);
        String sub = parts[1].toLowerCase(Locale.ROOT);
        if (redactedCommands.contains(label)) return "/" + parts[0] + " ***";
        if (redactedCommands.contains(label + " " + sub)) return "/" + parts[0] + " " + parts[1] + " ***";
        return command;
    }

    private void purge() {
        if (logsRoot == null || !logsRoot.exists() || purgeDays <= 0) return;

        LocalDate cutoff = LocalDate.now(ZoneId.systemDefault()).minusDays(purgeDays);
        int deleted = purge(logsRoot, cutoff);
        if (deleted > 0) {
            plugin.getLogger().info("Chat-logs purge · removed " + deleted + " file(s) older than " + purgeDays + "d");
        }
    }

    private int purge(File dir, LocalDate cutoff) {
        File[] children = dir.listFiles();
        if (children == null) return 0;

        int deleted = 0;
        for (File child : children) {
            if (child.isDirectory()) {
                deleted += purge(child, cutoff);
                File[] left = child.listFiles();
                if (left != null && left.length == 0) child.delete();
                continue;
            }
            LocalDate written = dateOf(child.getName());
            if (written != null && written.isBefore(cutoff) && child.delete()) deleted++;
        }
        return deleted;
    }

    private static LocalDate dateOf(String fileName) {
        Matcher matcher = DATE_IN_NAME.matcher(fileName);
        if (!fileName.endsWith(".log") || !matcher.find()) return null;
        try {
            return LocalDate.parse(matcher.group(1), DATE);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private record Author(String folder, String name, String uuid, String rank) {}
}
