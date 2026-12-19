package us.iorilabs.proxy.utilities;

import java.util.concurrent.Executor;

public final class ViewerContext {

    public static final int MODERN = Integer.MAX_VALUE;

    private static final ThreadLocal<Integer> PROTOCOL = new ThreadLocal<>();

    private ViewerContext() {}

    public static int protocol() {
        Integer current = PROTOCOL.get();
        return current == null ? MODERN : current;
    }

    // ~ Texts asked for without a viewer (most command replies) follow whoever ran the command.
    public static void run(int protocol, Runnable task) {
        Integer previous = PROTOCOL.get();
        PROTOCOL.set(protocol);
        try {
            task.run();
        } finally {
            if (previous == null) PROTOCOL.remove();
            else PROTOCOL.set(previous);
        }
    }

    public static Executor carrying(Executor delegate) {
        return task -> {
            int protocol = protocol();
            delegate.execute(() -> run(protocol, task));
        };
    }
}
