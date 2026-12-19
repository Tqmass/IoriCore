package us.iorilabs.proxy.commands;

import us.iorilabs.proxy.IoriProxy;
import us.iorilabs.proxy.commands.argument.StaffRegAccountArgument;
import us.iorilabs.proxy.staffreg.StaffRegService;

public final class StaffRegCommand extends CommandParent {

    private final IoriProxy proxy;

    public StaffRegCommand(IoriProxy proxy) {
        super(
            "staffreg",
            proxy.configs().commands().aliases("staffreg"),
            proxy.configs().staffReg().createPermission()
        );
        this.proxy = proxy;
        StaffRegService staff = proxy.staffReg();
        register(
            new StaffRegAccountArgument(proxy, "create", 2, (args, actor) -> staff.create(args[0], args[1], actor))
        );
        register(new StaffRegAccountArgument(proxy, "reset", 2, (args, actor) -> staff.reset(args[0], args[1], actor)));
        register(new StaffRegAccountArgument(proxy, "lock", 1, (args, actor) -> staff.lock(args[0], actor)));
        register(new StaffRegAccountArgument(proxy, "unlock", 1, (args, actor) -> staff.unlock(args[0], actor)));
        register(new StaffRegAccountArgument(proxy, "remove", 1, (args, actor) -> staff.remove(args[0], actor)));
        register(new StaffRegAccountArgument(proxy, "info", 1, (args, actor) -> staff.info(args[0])));
    }

    @Override
    protected void sendUsage(CommandSource source) {
        proxy.language().rawList("staffreg.usage").forEach(source::sendMessage);
    }

    @Override
    protected String noPermissionMessage() {
        return proxy.language().raw("general.no_permission");
    }
}
