package us.iorilabs.bukkit.modules.chatlogs;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.experimental.Accessors;

// ~ Un archivo de log con cabecera. El contador de la cabecera tiene ancho fijo para reescribirlo sin tocar el resto.
@Getter
@Accessors(fluent = true)
final class LogFile {

    private static final String RULE = "────────────────────────────────────────";
    private static final String COUNT_MARK = " count: ";
    private static final int COUNT_WIDTH = 10;
    private static final int HEADER_SCAN = 2048;

    private final File file;
    private final long countOffset;
    private int lines;

    private LogFile(File file, long countOffset, int lines) {
        this.file = file;
        this.countOffset = countOffset;
        this.lines = lines;
    }

    static LogFile create(File file, List<String> fields, String counted) throws IOException {
        StringBuilder head = new StringBuilder(RULE).append('\n');
        for (String field : fields) head.append("# ").append(field).append('\n');
        head.append("# ").append(counted).append(COUNT_MARK);
        long offset = head.toString().getBytes(StandardCharsets.UTF_8).length;
        head.append(padded(0)).append('\n').append(RULE).append("\n\n");

        File parent = file.getParentFile();
        if (parent != null) Files.createDirectories(parent.toPath());
        Files.write(file.toPath(), head.toString().getBytes(StandardCharsets.UTF_8));
        return new LogFile(file, offset, 0);
    }

    static LogFile open(File file) throws IOException {
        String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        int lines = text.startsWith("[") ? 1 : 0;
        for (int at = text.indexOf("\n["); at >= 0; at = text.indexOf("\n[", at + 1)) lines++;

        String head = text.substring(0, Math.min(text.length(), HEADER_SCAN));
        int mark = head.indexOf(COUNT_MARK);
        boolean fixedWidth = mark >= 0 && head.indexOf('\n', mark) == mark + COUNT_MARK.length() + COUNT_WIDTH;
        long offset = fixedWidth
            ? head.substring(0, mark + COUNT_MARK.length()).getBytes(StandardCharsets.UTF_8).length
            : -1L;
        return new LogFile(file, offset, lines);
    }

    void append(String line) throws IOException {
        Files.write(file.toPath(), (line + '\n').getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        lines++;
        writeCount();
    }

    void keepLast(int kept) throws IOException {
        List<String> head = new ArrayList<>();
        List<String> body = new ArrayList<>();
        for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
            if (body.isEmpty() && !line.startsWith("[")) head.add(line);
            else body.add(line);
        }
        if (body.size() <= kept) return;

        StringBuilder out = new StringBuilder();
        for (String line : head) out.append(line).append('\n');
        for (String line : body.subList(body.size() - kept, body.size())) out.append(line).append('\n');
        Files.write(file.toPath(), out.toString().getBytes(StandardCharsets.UTF_8));
        lines = kept;
        writeCount();
    }

    private void writeCount() throws IOException {
        if (countOffset < 0) return;
        try (RandomAccessFile access = new RandomAccessFile(file, "rw")) {
            access.seek(countOffset);
            access.write(padded(lines).getBytes(StandardCharsets.US_ASCII));
        }
    }

    private static String padded(int count) {
        return String.format("%-" + COUNT_WIDTH + "d", count);
    }
}
