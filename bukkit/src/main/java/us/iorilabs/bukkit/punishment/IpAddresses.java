package us.iorilabs.bukkit.punishment;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;
import lombok.experimental.UtilityClass;
import org.bukkit.entity.Player;

@UtilityClass
public class IpAddresses {

    private static final Pattern V4 = Pattern.compile("((25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(?!$)|$)){4}");
    private static final Pattern V6 = Pattern.compile("[0-9a-fA-F:]*:[0-9a-fA-F:]*:[0-9a-fA-F:.]*");

    public static boolean valid(String input) {
        return input != null && (V4.matcher(input).matches() || V6.matcher(input).matches());
    }

    // ~ Sin reenvío de IP todos los jugadores llegan con la IP local del proxy: banearla los echaría a todos.
    public static boolean bannable(String ip) {
        if (!valid(ip)) return false;
        try {
            InetAddress address = InetAddress.getByName(ip);
            return !address.isLoopbackAddress() && !address.isAnyLocalAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    public static String of(Player player) {
        InetSocketAddress address = player == null ? null : player.getAddress();
        return address == null || address.getAddress() == null ? null : address.getAddress().getHostAddress();
    }
}
