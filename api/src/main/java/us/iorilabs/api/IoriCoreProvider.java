package us.iorilabs.api;

public final class IoriCoreProvider {

    private static volatile IoriCoreApi api;

    private IoriCoreProvider() {}

    public static boolean available() {
        return api != null;
    }

    public static IoriCoreApi get() {
        IoriCoreApi current = api;
        if (current == null) throw new IllegalStateException("IoriCore is not enabled yet");
        return current;
    }

    public static void set(IoriCoreApi value) {
        api = value;
    }
}
