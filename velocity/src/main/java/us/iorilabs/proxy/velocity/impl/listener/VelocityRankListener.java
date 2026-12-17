package us.iorilabs.proxy.velocity.impl.listener;

import com.velocitypowered.api.event.PostOrder;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.permission.PermissionsSetupEvent;
import com.velocitypowered.api.permission.PermissionFunction;
import com.velocitypowered.api.permission.PermissionProvider;
import com.velocitypowered.api.permission.Tristate;
import com.velocitypowered.api.proxy.Player;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import us.iorilabs.proxy.ranks.NetworkRankService;

@RequiredArgsConstructor
public final class VelocityRankListener {

    private final NetworkRankService ranks;

    @Subscribe(order = PostOrder.LAST)
    public void onPermissions(PermissionsSetupEvent event) {
        if (!(event.getSubject() instanceof Player player)) return;

        UUID playerId = player.getUniqueId();
        ranks.load(playerId);
        PermissionProvider previous = event.getProvider();
        event.setProvider(subject -> {
            PermissionFunction base = previous.createFunction(subject);
            return permission -> {
                Tristate value = base.getPermissionValue(permission);
                if (value != Tristate.UNDEFINED) return value;
                return ranks.permission(playerId, permission).map(Tristate::fromBoolean).orElse(Tristate.UNDEFINED);
            };
        });
    }

    @Subscribe(order = PostOrder.LAST)
    public void onDisconnect(DisconnectEvent event) {
        if (event.getLoginStatus() != DisconnectEvent.LoginStatus.CONFLICTING_LOGIN) {
            ranks.forget(event.getPlayer().getUniqueId());
        }
    }
}
