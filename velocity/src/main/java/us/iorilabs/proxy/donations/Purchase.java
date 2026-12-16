package us.iorilabs.proxy.donations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public record Purchase(String id, String player, String pack, String price, long cents, String mode, long at) {
    public static Purchase manual(String player, String pack, String price, String mode) {
        return new Purchase(
            "manual:" + UUID.randomUUID(),
            player,
            pack,
            price,
            cents(price),
            mode,
            System.currentTimeMillis()
        );
    }

    public static long cents(String price) {
        if (price == null) return 0L;

        String number = price.replaceAll("[^0-9.,]", "").replace(',', '.');
        int point = number.lastIndexOf('.');
        boolean thousands = point >= 0 && number.length() - point - 1 == 3;
        if (point < 0 || thousands) number = number.replace(".", "");
        else number = number.substring(0, point).replace(".", "") + number.substring(point);

        try {
            return new BigDecimal(number).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (NumberFormatException | ArithmeticException ex) {
            return 0L;
        }
    }
}
