package us.iorilabs.proxy.commands;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.donations.DonationService;
import us.iorilabs.proxy.donations.Purchase;

public final class DonationCommand implements ProxyCommand {

    private final IoriProxy proxy;
    private final DonationService donationService;

    public DonationCommand(IoriProxy proxy, DonationService donationService) {
        this.proxy = proxy;
        this.donationService = donationService;
    }

    @Override
    public String name() {
        return "donation";
    }

    @Override
    public String permission() {
        return proxy.configs().commands().permission("donations");
    }

    @Override
    public void execute(CommandSource source, String label, String[] args) {
        if (!donationService.enabled()) {
            source.sendMessage(proxy.language().raw("general.feature_disabled"));
            return;
        }

        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("goal")) {
            proxy
                .platform()
                .asyncExecutor()
                .execute(() -> source.sendMessage(proxy.language().raw("donations.goal", donationService.goal())));
            return;
        }
        if (action.equals("test") && args.length >= 4) {
            proxy
                .platform()
                .asyncExecutor()
                .execute(() -> donationService.announce("test", args[1], args[2], args[3]));
            source.sendMessage(proxy.language().raw("donations.test_ok", Map.of("player", args[1])));
            return;
        }
        if (action.equals("announce") && args.length >= 5) {
            String pack = String.join(" ", Arrays.copyOfRange(args, 4, args.length));
            Purchase purchase = Purchase.manual(args[1], pack, args[3], args[2]);
            proxy
                .platform()
                .asyncExecutor()
                .execute(() -> donationService.purchase(purchase));
            source.sendMessage(proxy.language().raw("donations.announce_ok", Map.of("player", args[1])));
            return;
        }
        proxy.language().rawList("donations.usage").forEach(source::sendMessage);
    }

    @Override
    public List<String> suggest(CommandSource source, String label, String[] args) {
        if (args.length == 1) return List.of("announce", "goal", "test");

        if (args.length == 2 && !args[0].equalsIgnoreCase("goal")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            proxy
                .platform()
                .onlinePlayers()
                .forEach(p -> {
                    if (p.name().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        out.add(p.name());
                    }
                });
            return out;
        }

        return List.of();
    }
}
