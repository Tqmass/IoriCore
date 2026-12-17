package us.iorilabs.proxy.discord.community;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

// ~ Conversación del ticket en un solo archivo HTML, con las fotos dentro: los enlaces de Discord caducan.
final class TicketTranscript {

    private static final int MAX_MESSAGES = 1_000;
    private static final long IMAGE_BUDGET = 6_000_000L;
    private static final int DOWNLOAD_SECONDS = 20;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String HEAD = """
    <!DOCTYPE html><html lang="es"><head><meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1"><title>%s</title><style>
    body{margin:0;background:#1e1f22;color:#dbdee1;font:15px/1.5 system-ui,sans-serif}
    main{max-width:860px;margin:auto;padding:24px 16px}
    header{background:#2b2d31;border-radius:12px;padding:18px 22px;margin-bottom:20px}
    h1{margin:0 0 10px;font-size:22px;color:#fff}
    dl{display:grid;grid-template-columns:max-content 1fr;gap:4px 16px;margin:0}
    dt{color:#949ba4}dd{margin:0;overflow-wrap:anywhere}
    article{display:flex;gap:14px;padding:8px 0}
    article>img{width:40px;height:40px;border-radius:50%%}
    article>div{min-width:0;flex:1}
    b{color:#fff}time{color:#949ba4;font-size:12px;margin-left:8px}
    p{margin:2px 0;white-space:pre-wrap;overflow-wrap:anywhere}
    blockquote{margin:6px 0;padding:8px 12px;border-left:4px solid #5865f2;background:#2b2d31;border-radius:4px}
    .photo{display:block;max-width:100%%;max-height:480px;border-radius:8px;margin-top:6px}a{color:#00a8fc}
    </style></head><body><main>
    """;

    private final StringBuilder out = new StringBuilder();
    private long budget = IMAGE_BUDGET;

    static byte[] render(TextChannel channel, String title, Map<String, String> details) {
        return new TicketTranscript().build(channel, title, details).getBytes(StandardCharsets.UTF_8);
    }

    private String build(TextChannel channel, String title, Map<String, String> details) {
        out.append(HEAD.formatted(escape(title)));
        out.append("<header><h1>").append(escape(title)).append("</h1><dl>");
        details.forEach((label, value) ->
            out.append("<dt>").append(escape(label)).append("</dt><dd>").append(escape(value)).append("</dd>")
        );
        out.append("</dl></header>");

        List<Message> messages = channel.getIterableHistory().takeAsync(MAX_MESSAGES).join();
        for (int i = messages.size() - 1; i >= 0; i--) append(messages.get(i));
        return out.append("</main></body></html>").toString();
    }

    private void append(Message message) {
        out.append("<article><img src=\"")
            .append(escape(message.getAuthor().getEffectiveAvatarUrl()))
            .append("\" alt=\"\"><div><b>")
            .append(escape(message.getAuthor().getEffectiveName()))
            .append("</b><time>")
            .append(message.getTimeCreated().format(TIME))
            .append(" UTC</time>");
        if (!message.getContentDisplay().isBlank()) {
            out.append("<p>").append(escape(message.getContentDisplay())).append("</p>");
        }
        for (MessageEmbed embed : message.getEmbeds()) append(embed);
        for (Message.Attachment attachment : message.getAttachments()) append(attachment);
        out.append("</div></article>");
    }

    private void append(MessageEmbed embed) {
        if (embed.getTitle() == null && embed.getDescription() == null) return;
        out.append("<blockquote>");
        if (embed.getTitle() != null) out.append("<b>").append(escape(embed.getTitle())).append("</b>");
        if (embed.getDescription() != null) out.append("<p>").append(escape(embed.getDescription())).append("</p>");
        out.append("</blockquote>");
    }

    private void append(Message.Attachment attachment) {
        if (attachment.isImage() && attachment.getSize() <= budget) {
            try (InputStream input = attachment.getProxy().download().get(DOWNLOAD_SECONDS, TimeUnit.SECONDS)) {
                byte[] image = input.readNBytes((int) Math.min(budget, Integer.MAX_VALUE));
                budget -= image.length;
                String type = attachment.getContentType() == null ? "image/png" : attachment.getContentType();
                out.append("<img class=\"photo\" alt=\"")
                    .append(escape(attachment.getFileName()))
                    .append("\" src=\"data:")
                    .append(escape(type))
                    .append(";base64,")
                    .append(Base64.getEncoder().encodeToString(image))
                    .append("\">");
                return;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (Exception ignored) {
                // Queda el enlace de abajo.
            }
        }
        out.append("<p>📎 <a href=\"")
            .append(escape(attachment.getUrl()))
            .append("\">")
            .append(escape(attachment.getFileName()))
            .append("</a></p>");
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
