package us.iorilabs.proxy.hook.luckperms;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Function;

public final class LuckPermsHook {

    private Object userManager;
    private Method getUser;
    private Method getCachedData;
    private Method getMetaData;
    private Method getPrefix;
    private Method getPrimaryGroup;
    private Function<UUID, String> fallbackPrefix = uuid -> "";

    public LuckPermsHook() {
        try {
            Object luckPerms = Class.forName("net.luckperms.api.LuckPermsProvider").getMethod("get").invoke(null);
            userManager = Class.forName("net.luckperms.api.LuckPerms").getMethod("getUserManager").invoke(luckPerms);
            getUser = Class.forName("net.luckperms.api.model.user.UserManager").getMethod("getUser", UUID.class);
            getPrimaryGroup = Class.forName("net.luckperms.api.model.user.User").getMethod("getPrimaryGroup");
            getCachedData = Class.forName("net.luckperms.api.model.user.User").getMethod("getCachedData");
            getMetaData = Class.forName("net.luckperms.api.cacheddata.CachedDataManager").getMethod("getMetaData");
            getPrefix = Class.forName("net.luckperms.api.cacheddata.CachedMetaData").getMethod("getPrefix");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            userManager = null;
        }
    }

    public boolean isPresent() {
        return userManager != null;
    }

    public LuckPermsHook fallbackPrefix(Function<UUID, String> fallback) {
        this.fallbackPrefix = fallback;
        return this;
    }

    public String getPrefix(UUID uuid) {
        if (uuid == null) return "";
        String prefix = luckPermsPrefix(uuid);
        return prefix.isEmpty() ? fallbackPrefix.apply(uuid) : prefix;
    }

    private String luckPermsPrefix(UUID uuid) {
        if (userManager == null) return "";

        try {
            Object user = getUser.invoke(userManager, uuid);
            if (user == null) return "";

            Object prefix = getPrefix.invoke(getMetaData.invoke(getCachedData.invoke(user)));
            return prefix == null ? "" : String.valueOf(prefix);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return "";
        }
    }

    public String getPrimaryGroup(UUID uuid) {
        if (userManager == null || uuid == null) return "";

        try {
            Object user = getUser.invoke(userManager, uuid);
            Object group = user == null ? null : getPrimaryGroup.invoke(user);
            return group == null ? "" : String.valueOf(group);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return "";
        }
    }
}
