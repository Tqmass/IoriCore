package us.iorilabs.proxy.staffreg;

import com.google.gson.JsonObject;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import us.iorilabs.api.messaging.PluginMessageType;
import us.iorilabs.api.redis.NetworkEventKeys;
import us.iorilabs.proxy.config.DiscordConfig;
import us.iorilabs.proxy.config.StaffRegConfig;
import us.iorilabs.proxy.database.StorageService;
import us.iorilabs.proxy.database.StorageType;
import us.iorilabs.proxy.discord.DiscordBotService;
import us.iorilabs.proxy.discord.enums.DiscordChannelKey;
import us.iorilabs.proxy.discord.link.DiscordLinkService;
import us.iorilabs.proxy.language.LanguageManager;
import us.iorilabs.proxy.logging.ProxyLogger;
import us.iorilabs.proxy.platform.ProxyPlatform;
import us.iorilabs.proxy.player.ProfileLookup;
import us.iorilabs.proxy.player.ProxyPlayer;
import us.iorilabs.proxy.redis.ProxyEventType;
import us.iorilabs.proxy.redis.RedisEvent;
import us.iorilabs.proxy.redis.RedisService;
import us.iorilabs.proxy.staff.StaffGroups;
import us.iorilabs.proxy.webhooks.WebhookRegistry;
import us.iorilabs.staffreg.AuditEntry;
import us.iorilabs.staffreg.Challenge;
import us.iorilabs.staffreg.DiscordButtonDto;
import us.iorilabs.staffreg.DiscordEmbedDto;
import us.iorilabs.staffreg.DiscordMessageRequest;
import us.iorilabs.staffreg.StaffAccount;
import us.iorilabs.staffreg.StaffRegEnums.AccountStatus;
import us.iorilabs.staffreg.StaffRegEnums.AuthMode;
import us.iorilabs.staffreg.StaffRegEnums.ButtonAction;
import us.iorilabs.staffreg.StaffRegEnums.ChallengeKind;
import us.iorilabs.staffreg.StaffRegEnums.ChallengeStatus;
import us.iorilabs.staffreg.StaffRegEnums.LinkStatus;
import us.iorilabs.staffreg.crypto.ButtonIdSigner;
import us.iorilabs.staffreg.crypto.OtcGenerator;
import us.iorilabs.staffreg.crypto.StaffPasswordHasher;

public final class StaffRegService {

    private static final Set<String> CORE_LOGIN_ARGUMENTS = Set.of("login", "register", "password");
    private static final String STYLE_CODES =
        "</?(?:gradient|rainbow|color|bold|italic|reset|#)[^>]*>|&#[0-9A-Fa-f]{6}|&[0-9A-Fa-fK-Ok-oRr]";
    private static final String TICK_TASK = "staff-auth-tick";

    private final ProxyPlatform platform;
    private final ProxyLogger logger;
    private final LanguageManager language;
    private final StaffGroups staffGroups;
    private final StaffRegRepositories repos;
    private final StaffDeviceTrust trust;
    private final StaffRegFailCounter failCounter;
    private final ProfileLookup profiles;
    private final StorageService storage;
    private final RedisService redis;
    private final String proxyId;
    private final Map<UUID, StaffLoginSession> sessions = new ConcurrentHashMap<>();
    private volatile Set<String> loginCommands = Set.of("staffauth");
    private volatile StaffRegConfig config;
    private volatile StaffRegDiscordPort discord;
    private volatile DiscordConfig discordConfig;
    private volatile DiscordLinkService discordLinks;
    private volatile WebhookRegistry webhooks;
    private volatile Predicate<String> safeServer = server -> false;

    public StaffRegService(
        ProxyPlatform platform,
        ProxyLogger logger,
        LanguageManager language,
        StaffGroups staffGroups,
        StaffRegConfig config,
        StorageService storage,
        RedisService redis,
        String proxyId
    ) {
        this.platform = platform;
        this.logger = logger;
        this.language = language;
        this.staffGroups = staffGroups;
        this.config = config;
        this.storage = storage;
        this.repos = new StaffRegRepositories(storage, logger);
        this.trust = new StaffDeviceTrust(repos.devices(), IpPepper.load(platform.dataDirectory(), logger));
        this.failCounter = new StaffRegFailCounter(redis, redis == null ? "" : redis.keyPrefix(), config);
        this.profiles = new ProfileLookup(storage, logger);
        this.redis = redis;
        this.proxyId = proxyId == null ? "" : proxyId;
        if (storage == null || storage.type() != StorageType.MYSQL) {
            logger.warn("STAFF-AUTH needs MYSQL: without it, staff accounts are lost on restart");
        }
        if (redis != null) {
            redis.subscribe(ProxyEventType.STAFF_AUTH_RESPONSE.id(), this::onRemoteResponse);
            redis.subscribe(ProxyEventType.STAFFREG_CONSOLE.id(), this::onConsoleRequest);
        }
        platform.runTimer(this::tick, 5_000L, 1_000L, TICK_TASK);
    }

    public void bindDiscord(
        DiscordBotService bot,
        DiscordConfig discordConfig,
        DiscordLinkService links,
        String bridgeSecret
    ) {
        this.discordLinks = links;
        this.discordConfig = discordConfig;
        this.discord = new StaffRegDiscordPort(bot, discordConfig, redis, logger, bridgeSecret);
    }

    public void bindWebhooks(WebhookRegistry webhooks) {
        this.webhooks = webhooks;
    }

    public void bindLoginAliases(Collection<String> aliases) {
        Set<String> labels = new HashSet<>(aliases);
        labels.add("staffauth");
        this.loginCommands = Set.copyOf(labels);
    }

    public void bindSafeServers(Predicate<String> safeServer) {
        if (safeServer != null) this.safeServer = safeServer;
    }

    public void reload(StaffRegConfig config) {
        if (config == null) return;
        this.config = config;
        failCounter.reload(config);
    }

    public void onStaffJoin(ProxyPlayer player, String ip) {
        if (player == null) return;
        UUID uuid = player.uuid();
        StaffGate.release(uuid);

        boolean staff = staffGroups.isStaff(player);
        StaffLoginSession session = new StaffLoginSession(
            uuid,
            player.name(),
            trust.hash(ip),
            StaffDeviceTrust.mask(ip),
            staff
        );
        session.quietUntil(System.currentTimeMillis() + config.promptDelaySeconds() * 1000L);
        sessions.put(uuid, session);
        if (staff) StaffGate.hold(uuid);

        if (staff && storageDown()) {
            onStorageDown(session);
            return;
        }
        repos
            .accounts()
            .findByUuid(uuid)
            .whenCompleteAsync((account, error) -> {
                if (sessions.get(uuid) != session) return;
                if (error != null) {
                    logger.warn("Staff account load failed for " + session.name() + ": " + error.getMessage());
                    onStorageDown(session);
                    return;
                }
                evaluate(session, account);
            }, platform.asyncExecutor());
    }

    public void onQuit(UUID uuid) {
        if (uuid == null) return;
        sessions.remove(uuid);
        StaffGate.release(uuid);
    }

    public boolean isRestricted(UUID uuid) {
        return StaffGate.held(uuid);
    }

    public Optional<Boolean> sessionState(UUID uuid) {
        StaffLoginSession session = uuid == null ? null : sessions.get(uuid);
        if (session == null || !session.loaded() || !(session.staff() || session.account())) return Optional.empty();
        return Optional.of(!StaffGate.held(uuid));
    }

    public boolean allowServerSwitch(UUID uuid, String currentServer, String target) {
        if (!StaffGate.held(uuid)) return true;
        return currentServer == null || currentServer.isBlank() || safeServer.test(target);
    }

    public boolean allowCommand(ProxyPlayer player, String commandLine) {
        if (player == null || commandLine == null) return true;
        String[] parts = split(commandLine);
        if (parts[0].isEmpty()) return true;

        if (StaffGate.held(player.uuid())) {
            return loginCommands.contains(parts[0]) || ("staff".equals(parts[0]) && coreLogin(parts[1]));
        }
        StaffLoginSession session = sessions.get(player.uuid());
        if (session == null || !session.account() || !config.stepUpEnabled()) return true;
        return !config.stepUpCommands().contains(parts[0]) || session.stepUpFresh();
    }

    public void onCommandDenied(ProxyPlayer player) {
        StaffLoginSession session = player == null ? null : sessions.get(player.uuid());
        if (session == null) return;
        if (StaffGate.held(player.uuid())) {
            remind(session);
            return;
        }
        startStepUp(session);
    }

    public boolean stepUpFresh(UUID uuid) {
        if (uuid == null) return true;
        StaffLoginSession session = sessions.get(uuid);
        return session != null && session.account() && session.verified() && session.stepUpFresh();
    }

    public void requestAgain(ProxyPlayer player) {
        StaffLoginSession session = sessions.get(player.uuid());
        if (session == null || !session.account()) {
            send(player.uuid(), "staff-auth.no-account");
            return;
        }
        if (session.verified() && session.stepUpFresh()) {
            send(player.uuid(), "staff-auth.already");
            return;
        }
        if (!session.loaded() || (!session.verified() && session.pending() == null)) {
            remind(session);
            return;
        }
        ChallengeKind kind = session.verified() ? ChallengeKind.STEP_UP : ChallengeKind.LOCATION_CHANGE;
        platform.asyncExecutor().execute(() -> begin(session, kind));
    }

    public void login(ProxyPlayer player, String password) {
        withAccount(player, (session, account) -> {
            if (session.verified() && session.stepUpFresh()) {
                send(session.uuid(), "staff-auth.already");
                return;
            }
            if (!config.method().acceptsPassword(session.linked(), config.passwordWhenUnlinked())) {
                send(session.uuid(), "staff-auth.use-discord");
                return;
            }
            if (!checkPassword(session, account, password)) return;
            if (account.mustChangePassword()) {
                send(session.uuid(), "staff-auth.must-change");
                return;
            }
            if (session.verified() && session.pending() == null) session.resetFactors(ChallengeKind.STEP_UP);
            session.passwordOk(true);
            advance(session);
        });
    }

    public void changePassword(ProxyPlayer player, String current, String next) {
        withAccount(player, (session, account) -> {
            if (!session.verified() && !account.mustChangePassword()) {
                send(session.uuid(), "staff-auth.login-first");
                return;
            }
            if (next.length() < config.passwordMinLength()) {
                send(session.uuid(), "staff-auth.password-short", Map.of("min", "" + config.passwordMinLength()));
                return;
            }
            if (next.equals(current)) {
                send(session.uuid(), "staff-auth.password-same");
                return;
            }
            if (!checkPassword(session, account, current)) return;

            account.passwordHash(StaffPasswordHasher.hash(next)).mustChangePassword(false).updatedAt(Instant.now());
            repos.accounts().save(account).join();
            audit("STAFF_PASSWORD_CHANGED", session.uuid(), session.uuid(), "");
            send(session.uuid(), "staff-auth.password-changed");
            session.mustChange(false);
            if (session.verified()) return;
            session.passwordOk(true);
            advance(session);
        });
    }

    public void logout(ProxyPlayer player) {
        StaffLoginSession session = sessions.get(player.uuid());
        if (session == null || !session.account() || !session.verified()) {
            send(player.uuid(), "staff-auth.no-account");
            return;
        }
        session.stepUpUntil(0L);
        trust.forget(session.uuid()).thenRunAsync(() -> {
            audit("STAFF_LOGOUT", session.uuid(), session.uuid(), "");
            send(session.uuid(), "staff-auth.logged-out");
        }, platform.asyncExecutor());
    }

    public CompletableFuture<ActionResult> create(String username, String password, UUID actor) {
        return manage(actor, username, known -> {
            if (password.length() < config.passwordMinLength()) return tooShort();
            Optional<StaffAccount> existing = repos.accounts().findByUuid(known.uuid()).join();
            if (existing.isPresent() && existing.get().accountStatus() != AccountStatus.REVOKED) {
                return ActionResult.of("staffreg.already-registered");
            }
            Instant now = Instant.now();
            StaffAccount account = new StaffAccount()
                .uuid(known.uuid())
                .username(known.name())
                .passwordHash(StaffPasswordHasher.hash(password))
                .mustChangePassword(config.mustChangeOnFirstLogin())
                .linkStatus(LinkStatus.UNLINKED)
                .accountStatus(AccountStatus.ACTIVE)
                .preferredAuthMode(AuthMode.DISCORD)
                .createdAt(now)
                .updatedAt(now)
                .createdBy(actor);
            repos.accounts().save(account).join();
            audit("STAFF_CREATED", actor, known.uuid(), "");
            notify("staff-reg", DiscordChannelKey.STAFF_AUTH, account, "");
            respond(known.uuid(), null);
            return ActionResult.of("staffreg.create-ok");
        });
    }

    public CompletableFuture<ActionResult> reset(String username, String password, UUID actor) {
        return manage(actor, username, known -> {
            if (password.length() < config.passwordMinLength()) return tooShort();
            return mutate(known, account -> {
                account
                    .passwordHash(StaffPasswordHasher.hash(password))
                    .mustChangePassword(true)
                    .accountStatus(AccountStatus.ACTIVE);
                trust.forget(account.uuid()).join();
                failCounter.clear(account.uuid());
                audit("STAFF_RESET", actor, account.uuid(), "");
                return "staffreg.reset-ok";
            });
        });
    }

    public CompletableFuture<ActionResult> lock(String username, UUID actor) {
        return manage(actor, username, known ->
            mutate(known, account -> {
                account.accountStatus(AccountStatus.LOCKED);
                trust.forget(account.uuid()).join();
                audit("STAFF_LOCKED", actor, account.uuid(), "");
                return "staffreg.lock-ok";
            })
        );
    }

    // ~ La cuenta queda revocada: se trata como si no existiera y se puede volver a crear.
    public CompletableFuture<ActionResult> remove(String username, UUID actor) {
        return manage(actor, username, known ->
            mutate(known, account -> {
                account.accountStatus(AccountStatus.REVOKED);
                trust.forget(account.uuid()).join();
                failCounter.clear(account.uuid());
                audit("STAFF_REMOVED", actor, account.uuid(), "");
                return "staffreg.remove-ok";
            })
        );
    }

    // ~ /staffreg escrito en la consola de un servidor: llega por Redis y se responde por Redis.
    private void onConsoleRequest(RedisEvent event) {
        JsonObject data = event.data();
        if (data == null || !data.has("request") || !data.has("args")) return;

        String request = data.get("request").getAsString();
        String[] args = data.get("args").getAsString().trim().split(" +");
        console(args).thenAccept(result -> {
            List<String> lines = language.rawList(result.messageKey(), result.placeholders());
            JsonObject reply = new JsonObject();
            reply.addProperty("request", request);
            reply.addProperty("lines", String.join("\n", lines).replaceAll(STYLE_CODES, ""));
            redis.publish(new RedisEvent(ProxyEventType.STAFFREG_CONSOLE_REPLY.id(), proxyId, reply));
        });
    }

    private CompletableFuture<ActionResult> console(String[] args) {
        String action = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (args.length == 3 && action.equals("create")) return create(args[1], args[2], null);
        if (args.length == 3 && action.equals("reset")) return reset(args[1], args[2], null);
        if (args.length == 2) {
            switch (action) {
                case "lock":
                    return lock(args[1], null);
                case "unlock":
                    return unlock(args[1], null);
                case "remove":
                    return remove(args[1], null);
                case "info":
                    return info(args[1]);
                default:
                    break;
            }
        }
        return CompletableFuture.completedFuture(ActionResult.of("staffreg.usage"));
    }

    public CompletableFuture<ActionResult> unlock(String username, UUID actor) {
        return manage(actor, username, known ->
            mutate(known, account -> {
                account.accountStatus(AccountStatus.ACTIVE);
                failCounter.clear(account.uuid());
                audit("STAFF_UNLOCKED", actor, account.uuid(), "");
                return "staffreg.unlock-ok";
            })
        );
    }

    public CompletableFuture<ActionResult> info(String username) {
        return lookup(username, known -> {
            Optional<StaffAccount> found = repos.accounts().findByUuid(known.uuid()).join();
            if (found.isEmpty()) return ActionResult.of("staffreg.not-registered");

            StaffAccount account = found.get();
            Map<String, String> ph = new HashMap<>();
            ph.put("status", account.accountStatus().name());
            ph.put(
                "discord",
                discordId(known.uuid())
                    .map(id -> "✔")
                    .orElse("✘")
            );
            ph.put("devices", String.valueOf(trust.count(known.uuid(), config).join()));
            ph.put("must_change", account.mustChangePassword() ? "✔" : "✘");
            return new ActionResult("staffreg.info", ph);
        });
    }

    public CompletableFuture<String> onButton(StaffButtonId button, String discordUserId) {
        return CompletableFuture.supplyAsync(() -> {
            Optional<Challenge> found = repos.challenges().findById(button.challengeId()).join();
            if (found.isEmpty()) return "AUTH-EXPIRED";

            Challenge challenge = found.get();
            UUID uuid = challenge.accountUuid();
            if (discordLinks != null) discordLinks.evict(uuid);
            if (!discordId(uuid).filter(discordUserId::equals).isPresent()) return "AUTH-NOT-YOURS";
            String token = ButtonIdSigner.hashToken(button.token());
            if (!repos.challenges().consumeToken(challenge.id(), token).join()) return "AUTH-EXPIRED";

            if (button.action() == ButtonAction.APPROVE) {
                audit("STAFF_APPROVED", uuid, uuid, challenge.kind().name());
                respond(uuid, challenge.id());
                return "AUTH-APPROVED";
            }
            challenge.status(ChallengeStatus.REPORTED_NOT_ME).resolvedAt(Instant.now());
            repos.challenges().save(challenge).join();
            repos
                .accounts()
                .findByUuid(uuid)
                .join()
                .ifPresent(account -> lockAccount(account, false));
            return "AUTH-REPORTED";
        }, platform.asyncExecutor()).exceptionally(error -> {
            logger.warn("Staff approval failed: " + error.getMessage());
            return "ERROR";
        });
    }

    private void evaluate(StaffLoginSession session, Optional<StaffAccount> found) {
        if (found.isEmpty() || found.get().accountStatus() == AccountStatus.REVOKED) {
            if (!session.staff()) {
                sessions.remove(session.uuid(), session);
                return;
            }
            session.loaded(true);
            if (config.requireAccount()) {
                hold(session, "staff-auth.account-required");
                return;
            }
            session.verified(true);
            StaffGate.release(session.uuid());
            pushSession(session);
            return;
        }

        StaffAccount account = found.get();
        session.account(true);
        StaffGate.hold(session.uuid());
        if (locked(account)) {
            kick(session.uuid(), "staff-auth.kick-locked");
            return;
        }
        session.mustChange(account.mustChangePassword());
        if (!session.mustChange() && trust.trusted(session.uuid(), session.ipHash(), config).join()) {
            complete(session);
            return;
        }
        session.loaded(true);
        session.deadline(System.currentTimeMillis() + config.loginTimeoutSeconds() * 1000L);
        pushSession(session);
        begin(session, ChallengeKind.LOCATION_CHANGE);
    }

    private void hold(StaffLoginSession session, String key) {
        session.promptKey(key);
        session.deadline(System.currentTimeMillis() + config.loginTimeoutSeconds() * 1000L);
        pushSession(session);
        remind(session);
    }

    private void onStorageDown(StaffLoginSession session) {
        session.loaded(true);
        if (session.staff() && config.failClosed()) {
            hold(session, "staff-auth.unavailable");
            return;
        }
        session.verified(true);
        StaffGate.release(session.uuid());
        pushSession(session);
    }

    private void startStepUp(StaffLoginSession session) {
        long now = System.currentTimeMillis();
        if (session.pending() == ChallengeKind.STEP_UP && session.challengeUntil() > now) {
            remind(session);
            return;
        }
        platform.asyncExecutor().execute(() -> begin(session, ChallengeKind.STEP_UP));
    }

    private void begin(StaffLoginSession session, ChallengeKind kind) {
        long now = System.currentTimeMillis();
        if (session.pending() == kind && session.challengeUntil() > now && session.challengeId() != null) {
            remind(session);
            return;
        }
        boolean passwordOk = session.passwordOk() && session.pending() == kind;
        session.resetFactors(kind);
        session.passwordOk(passwordOk);
        session.challengeUntil(now + config.challengeTtlSeconds() * 1000L);

        if (discordLinks != null) discordLinks.evict(session.uuid());
        Optional<String> discordId = discordId(session.uuid());
        session.linked(discordId.isPresent());

        // ~ Con contraseña temporal lo único que vale es cambiarla: ni botón de Discord ni login normal.
        if (session.mustChange()) {
            session.promptKey("staff-auth.prompt-change");
            remind(session);
            return;
        }

        boolean asksDiscord = false;
        StaffRegDiscordPort port = discord;
        if (config.method().usesDiscord() && discordId.isPresent() && port != null && port.available()) {
            sendChallenge(session, discordId.get(), kind, port);
            asksDiscord = true;
        }
        boolean asksPassword = config.method().acceptsPassword(session.linked(), config.passwordWhenUnlinked());
        session.promptKey(promptKey(asksDiscord, asksPassword));
        remind(session);
    }

    private String promptKey(boolean asksDiscord, boolean asksPassword) {
        if (asksDiscord && asksPassword) {
            return switch (config.method()) {
                case BOTH -> "staff-auth.prompt-both";
                default -> "staff-auth.prompt-any";
            };
        }
        if (asksDiscord) return "staff-auth.prompt-discord";
        return asksPassword ? "staff-auth.prompt-password" : "staff-auth.unavailable";
    }

    private void sendChallenge(
        StaffLoginSession session,
        String discordId,
        ChallengeKind kind,
        StaffRegDiscordPort port
    ) {
        String token = OtcGenerator.generate(16);
        Challenge challenge = new Challenge()
            .id(UUID.randomUUID())
            .accountUuid(session.uuid())
            .kind(kind)
            .status(ChallengeStatus.PENDING)
            .tokenHash(ButtonIdSigner.hashToken(token))
            .createdAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(config.challengeTtlSeconds()));
        repos.challenges().save(challenge).join();
        session.challengeId(challenge.id());

        Map<String, String> ph = new HashMap<>();
        ph.put("player", session.name());
        ph.put("uuid", session.uuid().toString());
        ph.put("ip", session.maskedIp());
        ph.put("seconds", String.valueOf(config.challengeTtlSeconds()));
        port.sendDirectMessage(
            new DiscordMessageRequest()
                .discordUserId(discordId)
                .embed(
                    new DiscordEmbedDto()
                        .templateKey(kind == ChallengeKind.STEP_UP ? "staff-step-up" : "staff-auth")
                        .placeholders(ph)
                )
                .buttons(
                    List.of(
                        button(ButtonAction.APPROVE, "AUTH-BUTTON-APPROVE", "SUCCESS", challenge.id(), token),
                        button(ButtonAction.NOT_ME, "AUTH-BUTTON-DENY", "DANGER", challenge.id(), token)
                    )
                )
        );
    }

    private DiscordButtonDto button(ButtonAction action, String label, String style, UUID challenge, String token) {
        DiscordConfig current = discordConfig;
        return new DiscordButtonDto()
            .action(action)
            .label(current == null ? action.name() : current.reply(label, Map.of()))
            .style(style)
            .signedCustomId(new StaffButtonId(action, challenge, token).encode());
    }

    private void advance(StaffLoginSession session) {
        if (
            !config
                .method()
                .satisfied(session.linked(), session.passwordOk(), session.discordOk(), config.passwordWhenUnlinked())
        ) {
            session.promptKey(session.passwordOk() ? "staff-auth.prompt-discord" : "staff-auth.prompt-password");
            remind(session);
            return;
        }
        if (!session.verified()) {
            complete(session);
            return;
        }
        session.resetFactors(null);
        session.stepUpUntil(System.currentTimeMillis() + config.stepUpTtlSeconds() * 1000L);
        audit("STAFF_STEP_UP", session.uuid(), session.uuid(), "");
        send(session.uuid(), "staff-auth.step-up-ok", Map.of("minutes", "" + minutes(config.stepUpTtlSeconds())));
    }

    private void complete(StaffLoginSession session) {
        boolean prompted = session.pending() != null;
        if (sessions.get(session.uuid()) != session) return;

        session.resetFactors(null);
        session.promptKey(null);
        session.loaded(true);
        session.verified(true);
        // ~ Entrar ya cuenta como confirmación reciente, también desde una IP recordada.
        session.stepUpUntil(System.currentTimeMillis() + config.stepUpTtlSeconds() * 1000L);
        StaffGate.release(session.uuid());
        pushSession(session);
        trust.remember(session.uuid(), session.ipHash()).exceptionally(error -> {
            logger.warn("Staff device save failed: " + error.getMessage());
            return null;
        });
        if (prompted) {
            audit("STAFF_LOGIN", session.uuid(), session.uuid(), session.maskedIp());
            send(session.uuid(), "staff-auth.verified");
        }
        if (config.unlinkedNoticeOnJoin() && discordLinks != null && discordId(session.uuid()).isEmpty()) {
            send(session.uuid(), "staff-auth.unlinked-notice");
        }
    }

    private boolean checkPassword(StaffLoginSession session, StaffAccount account, String password) {
        if (StaffPasswordHasher.verify(password, account.passwordHash())) {
            failCounter.clear(account.uuid());
            return true;
        }
        int fails = failCounter.recordFail(account.uuid());
        if (fails >= config.maxFails()) {
            failCounter.clear(account.uuid());
            lockAccount(account, true);
            return false;
        }
        audit("STAFF_LOGIN_FAIL", account.uuid(), account.uuid(), session.maskedIp());
        send(session.uuid(), "staff-auth.wrong-password", Map.of("left", "" + (config.maxFails() - fails)));
        return false;
    }

    private void lockAccount(StaffAccount account, boolean passwordFails) {
        account
            .accountStatus(passwordFails ? AccountStatus.BANNED_SECURITY : AccountStatus.LOCKED)
            .updatedAt(Instant.now());
        repos.accounts().save(account).join();
        trust.forget(account.uuid()).join();
        audit(passwordFails ? "STAFF_FAILS_LOCK" : "STAFF_NOT_ME", account.uuid(), account.uuid(), "");

        String reason = text(passwordFails ? "AUTH-REASON-FAILS" : "AUTH-REASON-NOT-ME");
        notify("security", DiscordChannelKey.SECURITY, account, reason);
        WebhookRegistry hooks = webhooks;
        if (hooks != null) {
            hooks.send(
                "staff-auth",
                Map.of("player", account.username(), "uuid", account.uuid().toString(), "reason", reason)
            );
        }
        respond(account.uuid(), null);
    }

    private boolean locked(StaffAccount account) {
        if (account.accountStatus() == AccountStatus.ACTIVE) return false;
        if (account.accountStatus() != AccountStatus.BANNED_SECURITY || config.failLockMinutes() <= 0) return true;

        Instant until = account.updatedAt().plus(Duration.ofMinutes(config.failLockMinutes()));
        if (until.isAfter(Instant.now())) return true;
        account.accountStatus(AccountStatus.ACTIVE).updatedAt(Instant.now());
        repos.accounts().save(account).join();
        return false;
    }

    private void respond(UUID uuid, UUID challengeId) {
        platform.asyncExecutor().execute(() -> applyResponse(uuid, challengeId));
        if (redis == null || !redis.isConnected()) return;

        JsonObject data = new JsonObject();
        data.addProperty(NetworkEventKeys.UUID, uuid.toString());
        if (challengeId != null) data.addProperty(NetworkEventKeys.TOKEN, challengeId.toString());
        redis.publish(new RedisEvent(ProxyEventType.STAFF_AUTH_RESPONSE.id(), proxyId, data));
    }

    private void onRemoteResponse(RedisEvent event) {
        if (event == null || event.data() == null || !event.data().has(NetworkEventKeys.UUID)) return;
        try {
            UUID uuid = UUID.fromString(event.data().get(NetworkEventKeys.UUID).getAsString());
            UUID challenge = event.data().has(NetworkEventKeys.TOKEN)
                ? UUID.fromString(event.data().get(NetworkEventKeys.TOKEN).getAsString())
                : null;
            platform.asyncExecutor().execute(() -> applyResponse(uuid, challenge));
        } catch (IllegalArgumentException | IllegalStateException ignored) {}
    }

    private void applyResponse(UUID uuid, UUID challengeId) {
        try {
            if (challengeId == null) {
                refresh(uuid);
                return;
            }
            StaffLoginSession session = sessions.get(uuid);
            if (session == null || !challengeId.equals(session.challengeId())) return;

            Optional<Challenge> found = repos.challenges().findById(challengeId).join();
            if (found.isEmpty() || !uuid.equals(found.get().accountUuid())) return;
            if (found.get().status() != ChallengeStatus.APPROVED) return;
            session.discordOk(true);
            advance(session);
        } catch (RuntimeException ex) {
            logger.warn("Staff approval check failed: " + ex.getMessage());
        }
    }

    private void refresh(UUID uuid) {
        if (platform.findPlayerByUuid(uuid).isEmpty()) return;
        Optional<StaffAccount> found = repos.accounts().findByUuid(uuid).join();
        if (found.isEmpty()) return;

        if (locked(found.get())) kick(uuid, "staff-auth.kick-locked");
        else kick(uuid, found.get().mustChangePassword() ? "staff-auth.kick-password" : "staff-auth.kick-changed");
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (StaffLoginSession session : sessions.values()) {
            if (!StaffGate.held(session.uuid()) || session.deadline() <= 0L) continue;
            if (session.deadline() <= now) {
                kick(session.uuid(), "staff-auth.kick-timeout");
                continue;
            }
            if (session.nextReminder() <= now) remind(session);
        }
    }

    private void remind(StaffLoginSession session) {
        long now = System.currentTimeMillis();
        if (session.quietUntil() > now) {
            session.nextReminder(session.quietUntil());
            return;
        }
        session.nextReminder(now + config.reminderSeconds() * 1000L);
        String key = session.promptKey();
        if (key == null) return;
        platform.findPlayerByUuid(session.uuid()).ifPresent(player -> {
            for (String line : language.rawList(key, player.protocolVersion())) player.sendMessage(line);
        });
    }

    private void pushSession(StaffLoginSession session) {
        byte approved = (byte) (StaffGate.held(session.uuid()) ? 0 : 1);
        platform.sendBackendPluginMessage(session.uuid(), new byte[] {
            PluginMessageType.STAFF_AUTH_SESSION.id(),
            approved,
        });
    }

    private void withAccount(ProxyPlayer player, BiConsumer<StaffLoginSession, StaffAccount> action) {
        StaffLoginSession session = sessions.get(player.uuid());
        if (session == null || !session.loaded() || !session.account()) {
            send(player.uuid(), "staff-auth.no-account");
            return;
        }
        if (!session.busy().compareAndSet(false, true)) return;
        platform.asyncExecutor().execute(() -> {
            try {
                Optional<StaffAccount> account = repos.accounts().findByUuid(session.uuid()).join();
                if (account.isEmpty()) send(session.uuid(), "staff-auth.no-account");
                else if (locked(account.get())) kick(session.uuid(), "staff-auth.kick-locked");
                else action.accept(session, account.get());
            } catch (RuntimeException ex) {
                logger.warn("Staff login failed for " + session.name() + ": " + ex.getMessage());
                send(session.uuid(), "staff-auth.unavailable");
            } finally {
                session.busy().set(false);
            }
        });
    }

    private CompletableFuture<ActionResult> manage(UUID actor, String username, AccountAction action) {
        if (config.requireStepUpOnCreate() && !stepUpFresh(actor)) {
            StaffLoginSession session = sessions.get(actor);
            if (session != null && session.account()) {
                startStepUp(session);
                return CompletableFuture.completedFuture(ActionResult.of("staffreg.step-up-required"));
            }
            return CompletableFuture.completedFuture(ActionResult.of("staffreg.console-only"));
        }
        return lookup(username, action);
    }

    private CompletableFuture<ActionResult> lookup(String username, AccountAction action) {
        return CompletableFuture.supplyAsync(() -> {
            Optional<ProfileLookup.Known> known = platform
                .findPlayerByName(username)
                .map(player -> new ProfileLookup.Known(player.uuid(), player.name()))
                .or(() -> profiles.findByName(username));
            if (known.isEmpty()) return ActionResult.of("staffreg.player-never-joined");

            ActionResult result = action.apply(known.get());
            Map<String, String> ph = new HashMap<>(result.placeholders());
            ph.put("player", known.get().name());
            return new ActionResult(result.messageKey(), ph);
        }, platform.asyncExecutor()).exceptionally(error -> {
            logger.warn("Staff account action failed: " + error.getMessage());
            return ActionResult.of("staff-auth.unavailable");
        });
    }

    private ActionResult mutate(ProfileLookup.Known known, AccountChange change) {
        Optional<StaffAccount> found = repos.accounts().findByUuid(known.uuid()).join();
        if (found.isEmpty()) return ActionResult.of("staffreg.not-registered");

        StaffAccount account = found.get();
        String key = change.apply(account);
        repos.accounts().save(account.updatedAt(Instant.now())).join();
        respond(account.uuid(), null);
        return ActionResult.of(key);
    }

    private ActionResult tooShort() {
        return new ActionResult("staffreg.password-too-short", Map.of("min", "" + config.passwordMinLength()));
    }

    private Optional<String> discordId(UUID uuid) {
        DiscordLinkService links = discordLinks;
        return links == null ? Optional.empty() : links.discordId(uuid);
    }

    private void notify(String template, DiscordChannelKey channel, StaffAccount account, String reason) {
        StaffRegDiscordPort port = discord;
        DiscordConfig current = discordConfig;
        if (port == null || current == null) return;

        Map<String, String> ph = new HashMap<>();
        ph.put("player", account.username());
        ph.put("uuid", account.uuid().toString());
        ph.put("reason", reason);
        port.sendChannelMessage(
            new DiscordMessageRequest()
                .channelId(current.channel(channel.id()))
                .embed(new DiscordEmbedDto().templateKey(template).placeholders(ph))
        );
    }

    private String text(String reply) {
        DiscordConfig current = discordConfig;
        return current == null ? reply : current.reply(reply, Map.of());
    }

    private void audit(String action, UUID actor, UUID target, String summary) {
        repos
            .audit()
            .append(
                new AuditEntry()
                    .id(UUID.randomUUID())
                    .action(action)
                    .actorUuid(actor)
                    .targetUuid(target)
                    .summary(summary)
                    .at(Instant.now())
            );
    }

    private void send(UUID uuid, String key) {
        send(uuid, key, Map.of());
    }

    private void send(UUID uuid, String key, Map<String, String> placeholders) {
        platform
            .findPlayerByUuid(uuid)
            .ifPresent(player -> player.sendMessage(language.rawFor(player, key, placeholders)));
    }

    private void kick(UUID uuid, String key) {
        platform
            .findPlayerByUuid(uuid)
            .ifPresent(player ->
                platform.kickPlayer(uuid, String.join("\n", language.rawList(key, player.protocolVersion())))
            );
    }

    private boolean storageDown() {
        return storage != null && storage.type() == StorageType.MYSQL && !storage.isConnected();
    }

    private static int minutes(int seconds) {
        return Math.max(1, seconds / 60);
    }

    private static boolean coreLogin(String argument) {
        return CORE_LOGIN_ARGUMENTS.contains(argument);
    }

    private static String[] split(String commandLine) {
        String line = commandLine.trim();
        if (line.startsWith("/")) line = line.substring(1);
        String[] words = line.toLowerCase(Locale.ROOT).split("\\s+", 3);
        String root = words[0].substring(words[0].indexOf(':') + 1);
        return new String[] { root, words.length > 1 ? words[1] : "" };
    }

    @FunctionalInterface
    private interface AccountAction {
        ActionResult apply(ProfileLookup.Known known);
    }

    @FunctionalInterface
    private interface AccountChange {
        String apply(StaffAccount account);
    }

    public record ActionResult(String messageKey, Map<String, String> placeholders) {
        static ActionResult of(String key) {
            return new ActionResult(key, Map.of());
        }
    }
}
