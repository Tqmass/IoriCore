package us.iorilabs.bukkit.modules.core.command;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import us.iorilabs.bukkit.IoriCorePlugin;
import us.iorilabs.bukkit.modules.chatformat.ChatText;
import us.iorilabs.bukkit.modules.core.EssentialsPlayers;
import us.iorilabs.bukkit.modules.core.notes.NoteService;
import us.iorilabs.bukkit.modules.core.notes.PlayerNote;
import us.iorilabs.proxy.commands.CommandSource;

public final class NoteCommand extends EssentialsCommand {

    private static final int MAX_LENGTH = 200;
    private static final Pattern NAME = Pattern.compile("[\\w.*-]{1,20}");
    private static final List<String> ACTIONS = Arrays.asList("add", "list", "remove");

    private final NoteService notes;

    public NoteCommand(IoriCorePlugin plugin, NoteService notes) {
        super(plugin, "note", Arrays.asList("notes", "nota"), NoteService.PERMISSION);
        this.notes = notes;
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (deny(source, NoteService.PERMISSION)) return;
        if (args.length == 0) {
            sendUsage(source);
            return;
        }
        if (!NAME.matcher(args[0]).matches()) {
            send(source, "ESSENTIALS.PLAYER-NOT-FOUND", Map.of("player", args[0]));
            return;
        }

        Player online = Bukkit.getPlayerExact(args[0]);
        String target = online == null ? args[0] : online.getName();
        switch (args.length == 1 ? "list" : args[1].toLowerCase(Locale.ROOT)) {
            case "add" -> add(source, target, args);
            case "list" -> list(source, target);
            case "remove" -> remove(source, target, args);
            default -> sendUsage(source);
        }
    }

    private void add(CommandSource source, String target, String[] args) {
        if (args.length < 3) {
            sendUsage(source);
            return;
        }
        String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
        if (text.isEmpty()) {
            sendUsage(source);
            return;
        }
        if (text.length() > MAX_LENGTH) {
            send(source, "ESSENTIALS.NOTE.TOO-LONG", Map.of("max", String.valueOf(MAX_LENGTH)));
            return;
        }
        if (!notes.add(target, new PlayerNote(source.name(), System.currentTimeMillis(), text))) {
            send(source, "ESSENTIALS.NOTE.TOO-MANY", Map.of("max", String.valueOf(NoteService.MAX_NOTES)));
            return;
        }
        send(source, "ESSENTIALS.NOTE.ADDED", Map.of("player", target, "count", count(target)));
    }

    private void list(CommandSource source, String target) {
        List<PlayerNote> entries = notes.list(target);
        if (entries.isEmpty()) {
            send(source, "ESSENTIALS.NOTE.EMPTY", Map.of("player", target));
            return;
        }

        Map<String, String> frame = Map.of(
            "player",
            target,
            "count",
            String.valueOf(entries.size()),
            "max",
            String.valueOf(NoteService.MAX_NOTES)
        );
        for (String line : language.list(source, "ESSENTIALS.NOTE.HEADER", frame)) {
            source.sendMessage(line);
        }
        DateTimeFormatter dates = dates(source);
        int number = 1;
        for (PlayerNote note : entries) {
            String line = language.raw(
                source,
                "ESSENTIALS.NOTE.ENTRY",
                Map.of(
                    "number",
                    String.valueOf(number++),
                    "author",
                    note.author(),
                    "date",
                    dates.format(Instant.ofEpochMilli(note.at())),
                    "text",
                    ChatText.SLOT
                )
            );
            source.sendMessage(ChatText.inject(line, note.text()));
        }
        for (String line : language.list(source, "ESSENTIALS.NOTE.FOOTER", frame)) {
            source.sendMessage(line);
        }
    }

    private void remove(CommandSource source, String target, String[] args) {
        if (args.length < 3) {
            sendUsage(source);
            return;
        }
        int number = number(args[2]);
        if (notes.remove(target, number) == null) {
            send(source, "ESSENTIALS.NOTE.INVALID-NUMBER", Map.of("player", target, "count", count(target)));
            return;
        }
        send(
            source,
            "ESSENTIALS.NOTE.REMOVED",
            Map.of("player", target, "number", String.valueOf(number), "count", count(target))
        );
    }

    private String count(String target) {
        return String.valueOf(notes.list(target).size());
    }

    private int number(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private DateTimeFormatter dates(CommandSource source) {
        DateTimeFormatter format;
        try {
            format = DateTimeFormatter.ofPattern(language.raw(source, "ESSENTIALS.NOTE.DATE-FORMAT"));
        } catch (IllegalArgumentException ex) {
            format = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
        }
        return format.withZone(ZoneId.systemDefault());
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length <= 1) return EssentialsPlayers.suggestOnline(source, args.length == 0 ? "" : args[0]);
        if (args.length > 2) return Collections.emptyList();
        String typed = args[1].toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String action : ACTIONS) {
            if (action.startsWith(typed)) matches.add(action);
        }
        return matches;
    }

    @Override
    protected void sendUsage(CommandSource source) {
        sendUsageLines(source, "ESSENTIALS.NOTE.USAGE");
    }
}
