package us.iorilabs.proxy.config;

import java.util.List;
import java.util.Locale;
import lombok.Getter;
import lombok.experimental.Accessors;
import us.iorilabs.proxy.staffreg.enums.StaffAuthMethod;

@Getter
@Accessors(fluent = true)
public final class StaffRegConfig {

    private final String createPermission;
    private final boolean requireStepUpOnCreate;
    private final int passwordMinLength;
    private final boolean mustChangeOnFirstLogin;
    private final boolean unlinkedNoticeOnJoin;
    private final StaffAuthMethod method;
    private final boolean requireAccount;
    private final boolean passwordWhenUnlinked;
    private final boolean failClosed;
    private final int loginTimeoutSeconds;
    private final int reminderSeconds;
    private final int promptDelaySeconds;
    private final int challengeTtlSeconds;
    private final boolean trustEnabled;
    private final int trustExpireDays;
    private final int maxFails;
    private final int failWindowSeconds;
    private final int failLockMinutes;
    private final boolean stepUpEnabled;
    private final int stepUpTtlSeconds;
    private final List<String> stepUpCommands;

    public StaffRegConfig(YamlConfig discordYaml) {
        YamlConfig staffreg = discordYaml.section("STAFFREG");
        YamlConfig auth = discordYaml.section("AUTH");
        YamlConfig trust = auth.section("TRUST");
        YamlConfig fails = discordYaml.section("FAILS");
        YamlConfig stepUp = discordYaml.section("STEP-UP");

        this.createPermission = staffreg.section("CREATE").getString("PERMISSION", "royalnetwork.staffreg.create");
        this.requireStepUpOnCreate = staffreg.section("CREATE").getBoolean("REQUIRE-STEP-UP", true);
        this.passwordMinLength = Math.max(4, staffreg.section("PASSWORD").getInt("MIN-LENGTH", 6));
        this.mustChangeOnFirstLogin = staffreg.section("PASSWORD").getBoolean("MUST-CHANGE-ON-FIRST-LOGIN", true);
        this.unlinkedNoticeOnJoin = staffreg.section("UNLINKED").getBoolean("NOTICE-ON-JOIN", true);

        this.method = StaffAuthMethod.from(auth.getString("METHOD", "ANY"));
        this.requireAccount = auth.getBoolean("REQUIRE-ACCOUNT", false);
        this.passwordWhenUnlinked = auth.getBoolean("PASSWORD-WHEN-UNLINKED", true);
        this.failClosed = auth.getBoolean("FAIL-CLOSED", true);
        this.loginTimeoutSeconds = Math.max(30, auth.getInt("LOGIN-TIMEOUT-SECONDS", 180));
        this.reminderSeconds = Math.max(5, auth.getInt("REMINDER-SECONDS", 20));
        this.promptDelaySeconds = Math.max(0, auth.getInt("PROMPT-DELAY-SECONDS", 4));
        this.challengeTtlSeconds = Math.max(30, auth.getInt("CHALLENGE-TTL-SECONDS", 120));
        this.trustEnabled = trust.getBoolean("ENABLED", true);
        this.trustExpireDays = Math.max(0, trust.getInt("EXPIRE-DAYS", 14));

        this.maxFails = Math.max(1, fails.getInt("MAX-FAILS", 3));
        this.failWindowSeconds = Math.max(30, fails.getInt("WINDOW-SECONDS", 900));
        this.failLockMinutes = Math.max(0, fails.getInt("LOCK-MINUTES", 60));

        this.stepUpEnabled = stepUp.getBoolean("ENABLED", true);
        this.stepUpTtlSeconds = Math.max(30, stepUp.getInt("TTL-SECONDS", 300));
        this.stepUpCommands = stepUp
            .getStringList("COMMANDS")
            .stream()
            .map(command -> command.trim().toLowerCase(Locale.ROOT))
            .filter(command -> !command.isEmpty())
            .toList();
    }
}
