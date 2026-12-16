package pl.hukalan.antivpn.universal.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import pl.hukalan.antivpn.universal.VelocityHucznyAntiVPN;
import pl.hukalan.antivpn.universal.cache.CacheEntry;
import pl.hukalan.antivpn.universal.check.IpValidator;
import pl.hukalan.antivpn.universal.check.VPNResult;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.platform.WebhooksConfigUpdater;
import pl.hukalan.antivpn.universal.whitelist.WhitelistEntry;

public class VelocityCommandHandler implements SimpleCommand {

    /** Velocity has no Bukkit label, so every message uses the command name. */
    private static final String LABEL = "antivpn";

    private final VelocityHucznyAntiVPN plugin;

    public VelocityCommandHandler(VelocityHucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean hasPermission(Invocation invocation) {
        return invocation.source().hasPermission("antivpn.admin");
    }

    @Override
    public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        String[] args = invocation.arguments();
        VelocityConfigManager config = plugin.getConfigManager();

        if (args.length == 0) {
            sendHelp(source);
            return;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload":
                plugin.loadConfigs();
                plugin.getVpnService().reload();
                msg(source, config.getMessage("messages.reload.success"));
                break;

            case "status":
                sendStatus(source);
                break;

            case "check":
                if (args.length < 2) {
                    msg(source, config.formatMessage("messages.check.usage", "{LABEL}", LABEL));
                    return;
                }
                handleCheck(source, args[1]);
                break;

            case "whitelist":
                handleWhitelist(source, args);
                break;

            case "cache":
                handleCache(source, args);
                break;

            case "webhook":
                handleWebhook(source, args);
                break;

            case "lang":
            case "language":
                handleLanguage(source, args);
                break;

            case "help":
                sendHelp(source);
                break;

            default:
                msg(source, config.formatMessage("messages.usage.unknown-argument",
                        "{INPUT}", args[0], "{LABEL}", LABEL));
                sendHelp(source);
                break;
        }
    }

    private void sendHelp(CommandSource source) {
        for (String line : plugin.getConfigManager().formatMessageList("messages.help", "{LABEL}", LABEL)) {
            msg(source, line);
        }
    }

    private String resolveIp(String target) {
        if (target == null || target.isEmpty()) {
            return target;
        }
        return plugin.getServer().getPlayer(target)
                .map(p -> p.getRemoteAddress().getAddress().getHostAddress())
                .orElse(target);
    }

    /** Localized "enabled"/"disabled" word. */
    private String onOff(boolean value) {
        return plugin.getConfigManager().getMessage(value ? "messages.state.enabled" : "messages.state.disabled");
    }

    /** Localized "yes"/"no" word. */
    private String yesNo(boolean value) {
        return plugin.getConfigManager().getMessage(value ? "messages.state.yes" : "messages.state.no");
    }

    private void sendStatus(CommandSource source) {
        VelocityVPNService vpnService = plugin.getVpnService();
        VelocityConfigManager config = plugin.getConfigManager();
        String language = plugin.getLanguage();

        String apiKey = config.getApiKey();
        boolean hasKey = apiKey != null && !apiKey.isEmpty()
                && !apiKey.equals("YOUR_API_KEY") && !apiKey.equals("API_KEY")
                && !apiKey.toLowerCase().contains("wklej")
                && !apiKey.toLowerCase().contains("klucz");

        msg(source, "");
        msg(source, config.formatMessage("messages.status.version",
                "{VERSION}", VelocityHucznyAntiVPN.VERSION + " (Velocity)"));
        msg(source, config.formatMessage("messages.status.language",
                "{LANGUAGE}", LanguageCatalog.displayName(language) + " (" + language + ")"));
        msg(source, config.formatMessage("messages.status.storage",
                "{STORAGE}", vpnService.getStorageLabel()));
        msg(source, config.formatMessage("messages.status.cache",
                "{CACHE_SIZE}", String.valueOf(vpnService.getCacheSize()),
                "{TTL}", String.valueOf(config.getCacheHours())));
        msg(source, config.formatMessage("messages.status.checks",
                "{TOTAL_CHECKS}", String.valueOf(vpnService.getTotalChecks())));
        msg(source, config.formatMessage("messages.status.blocks",
                "{TOTAL_BLOCKS}", String.valueOf(vpnService.getTotalBlocks())));
        msg(source, config.formatMessage("messages.status.whitelist",
                "{WHITELIST_COUNT}", String.valueOf(config.getWhitelist().size())));
        msg(source, config.formatMessage("messages.status.webhooks",
                "{WEBHOOKS_STATUS}", onOff(config.isWebhooksEnabled())));
        msg(source, config.formatMessage("messages.status.notify",
                "{NOTIFY_STATUS}", yesNo(config.isNotifyStaff())));
        msg(source, config.formatMessage("messages.status.datacenter",
                "{DATACENTER_STATUS}", yesNo(config.isBlockDatacenter())));
        msg(source, config.formatMessage("messages.status.risk",
                "{RISK}", config.getBlockRisk() > 0
                        ? String.valueOf(config.getBlockRisk())
                        : config.getMessage("messages.state.disabled")));
        msg(source, config.formatMessage("messages.status.api-key",
                "{API_STATUS}", config.getMessage(hasKey ? "messages.state.configured" : "messages.state.missing")));
        msg(source, config.formatMessage("messages.status.cache-hits",
                "{CACHE_HITS}", String.valueOf(vpnService.getCacheHits())));
        long apiErrors = vpnService.getApiErrors();
        msg(source, config.formatMessage("messages.status.api-errors",
                "{API_ERRORS}", (apiErrors > 0 ? "&c" : "&a") + apiErrors));
        msg(source, config.formatMessage("messages.status.last-api-status",
                "{LAST_API_STATUS}", String.valueOf(vpnService.getLastApiStatus())));
        msg(source, config.formatMessage("messages.status.fail-mode",
                "{FAIL_MODE}", config.getMessage(config.isFailClosed()
                        ? "messages.state.fail-closed"
                        : "messages.state.fail-open")));
        msg(source, config.formatMessage("messages.status.in-flight",
                "{IN_FLIGHT}", String.valueOf(vpnService.getInFlightCount())));
        msg(source, "");
    }

    private void handleCheck(CommandSource source, String target) {
        VelocityConfigManager config = plugin.getConfigManager();
        String ip = resolveIp(target);
        if (!IpValidator.isValid(ip)) {
            msg(source, config.getMessage("messages.check.invalid-ip"));
            return;
        }
        msg(source, config.formatMessage("messages.check.checking", "{IP}", ip));

        plugin.getServer().getScheduler().buildTask(plugin, () -> {
            VPNResult result = plugin.getVpnService().check(ip);

            String status = config.getMessage(result.isVpn()
                    ? "messages.check.status-vpn"
                    : "messages.check.status-clean");

            msg(source, "");
            msg(source, config.formatMessage("messages.check.line-ip", "{IP}", ip));
            msg(source, config.formatMessage("messages.check.line-status", "{STATUS}", status));
            msg(source, config.formatMessage("messages.check.line-country", "{COUNTRY}", result.getCountry()));
            msg(source, config.formatMessage("messages.check.line-asn", "{ASN}", result.getAsn()));
            msg(source, "");
        }).schedule();
    }

    private void handleWhitelist(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            msg(source, config.formatMessage("messages.whitelist.usage", "{LABEL}", LABEL));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list":
                sendWhitelist(source);
                break;

            case "add":
                if (args.length < 3) {
                    msg(source, config.formatMessage("messages.whitelist.usage", "{LABEL}", LABEL));
                    return;
                }
                msg(source, config.formatMessage(
                        config.addToWhitelist(args[2]).messageKey(),
                        "{ENTRY}", whitelistEntryDisplay(args[2])));
                break;

            case "remove":
                if (args.length < 3) {
                    msg(source, config.formatMessage("messages.whitelist.usage", "{LABEL}", LABEL));
                    return;
                }
                msg(source, config.formatMessage(
                        config.removeFromWhitelist(args[2])
                                ? "messages.whitelist.removed"
                                : "messages.whitelist.not-found",
                        "{ENTRY}", whitelistEntryDisplay(args[2])));
                break;

            default:
                msg(source, config.formatMessage("messages.whitelist.usage", "{LABEL}", LABEL));
                break;
        }
    }

    /** The whole whitelist grouped by type: IP addresses, then players, then ASNs. */
    private void sendWhitelist(CommandSource source) {
        VelocityConfigManager config = plugin.getConfigManager();
        List<String> entries = config.getWhitelist();
        Set<String> ips = new LinkedHashSet<>();
        Set<String> players = new LinkedHashSet<>();
        Set<String> asns = new LinkedHashSet<>();
        for (String raw : entries) {
            WhitelistEntry entry = WhitelistEntry.fromFile(raw);
            if (entry == null) {
                continue;
            }
            switch (entry.getType()) {
                case IP:
                    ips.add(entry.getValue());
                    break;
                case PLAYER:
                    players.add(entry.getValue());
                    break;
                case ASN:
                default:
                    asns.add(entry.getValue());
                    break;
            }
        }

        msg(source, "");
        msg(source, config.formatMessage("messages.whitelist.list.header",
                "{COUNT}", String.valueOf(entries.size())));
        if (ips.isEmpty() && players.isEmpty() && asns.isEmpty()) {
            msg(source, config.getMessage("messages.whitelist.list.empty"));
        } else {
            sendWhitelistGroup(source, "messages.whitelist.list.ip", ips);
            sendWhitelistGroup(source, "messages.whitelist.list.player", players);
            sendWhitelistGroup(source, "messages.whitelist.list.asn", asns);
        }
        msg(source, "");
    }

    private void sendWhitelistGroup(CommandSource source, String headerKey, Set<String> values) {
        if (values.isEmpty()) {
            return;
        }
        VelocityConfigManager config = plugin.getConfigManager();
        msg(source, config.getMessage(headerKey));
        for (String value : values) {
            msg(source, config.formatMessage("messages.whitelist.list.entry", "{ENTRY}", value));
        }
    }

    /** Entry value as shown in messages: {@code ip:1.2.3.4} -> {@code 1.2.3.4}, {@code asn:as5617} -> {@code AS5617}. */
    private static String whitelistEntryDisplay(String input) {
        WhitelistEntry entry = WhitelistEntry.parseCommandInput(input);
        return entry != null ? entry.getValue() : input;
    }

    private void handleCache(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();
        if (args.length < 2) {
            msg(source, config.formatMessage("messages.cache.usage", "{LABEL}", LABEL));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "clear":
                if (args.length < 3) {
                    msg(source, config.formatMessage("messages.cache.usage", "{LABEL}", LABEL));
                    return;
                }
                clearCache(source, args[2]);
                break;

            case "info":
                if (args.length < 3) {
                    msg(source, config.formatMessage("messages.cache.usage", "{LABEL}", LABEL));
                    return;
                }
                sendCacheInfo(source, args[2].trim());
                break;

            default:
                msg(source, config.formatMessage("messages.cache.usage", "{LABEL}", LABEL));
                break;
        }
    }

    private void clearCache(CommandSource source, String target) {
        VelocityConfigManager config = plugin.getConfigManager();
        if ("*".equals(target) || "all".equalsIgnoreCase(target)) {
            int cleared = plugin.getVpnService().clearAllCache();
            msg(source, config.formatMessage("messages.cache.clear.all",
                    "{COUNT}", String.valueOf(cleared)));
        } else {
            boolean removed = plugin.getVpnService().removeCache(target);
            msg(source, config.formatMessage(
                    removed ? "messages.cache.clear.single" : "messages.cache.not-found",
                    "{IP}", target));
        }
    }

    private void sendCacheInfo(CommandSource source, String target) {
        VelocityConfigManager config = plugin.getConfigManager();
        String ip = resolveIp(target);
        CacheEntry entry = plugin.getVpnService().getCacheEntry(ip);
        if (entry == null) {
            msg(source, config.formatMessage("messages.cache.not-found", "{IP}", ip));
            return;
        }
        long ageMinutes = (System.currentTimeMillis() - entry.getTime()) / 60000L;
        long totalTtlMinutes = plugin.getConfigManager().getCacheHours() * 60L;
        long remainingMinutes = Math.max(0, totalTtlMinutes - ageMinutes);

        String status = config.getMessage(entry.isVpn()
                ? "messages.cache.info.status-vpn"
                : "messages.cache.info.status-clean");

        msg(source, "");
        msg(source, config.formatMessage("messages.cache.info.status", "{STATUS}", status));
        msg(source, config.formatMessage("messages.cache.info.asn", "{ASN}", entry.getAsn()));
        msg(source, config.formatMessage("messages.cache.info.country",
                "{COUNTRY}", entry.getCountry()));
        msg(source, config.formatMessage("messages.cache.info.time",
                "{MINUTES}", String.valueOf(ageMinutes),
                "{REMAINING}", String.valueOf(remainingMinutes)));
        msg(source, "");
    }

    private void handleWebhook(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();
        if (args.length < 2) {
            msg(source, config.formatMessage("messages.webhook.usage", "{LABEL}", LABEL));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "toggle":
                toggleWebhooks(source);
                break;

            case "test":
                handleWebhookTest(source, args);
                break;

            default:
                msg(source, config.formatMessage("messages.webhook.usage", "{LABEL}", LABEL));
                break;
        }
    }

    /** Flips the root {@code enabled:} switch in webhooks.yml, keeping every comment. */
    private void toggleWebhooks(CommandSource source) {
        VelocityConfigManager config = plugin.getConfigManager();
        boolean target = !config.isWebhooksEnabled();
        Path file = plugin.getDataDirectory().resolve("webhooks.yml");
        if (!WebhooksConfigUpdater.write(file, target)) {
            msg(source, config.getMessage("messages.webhook.save-failed"));
            return;
        }
        config.reloadWebhooks();
        msg(source, config.formatMessage("messages.webhook.toggled",
                "{STATUS}", onOff(config.isWebhooksEnabled())));
    }

    private void handleWebhookTest(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();

        String requested = args.length >= 3 ? args[2] : "";
        String targetEvent = resolveTestEvent(requested);
        if (targetEvent == null) {
            msg(source, config.formatMessage("messages.usage.unknown-argument",
                    "{INPUT}", requested, "{LABEL}", LABEL));
            return;
        }

        if (!config.isWebhooksEnabled()) {
            msg(source, config.getMessage("messages.webhook.disabled"));
            return;
        }

        String playerName = (source instanceof Player) ? ((Player) source).getUsername() : "Console";
        msg(source, config.formatMessage("messages.webhook.sending", "{EVENT}", targetEvent));

        final String eventName = targetEvent;
        VelocityDiscordWebhook.send(eventName, playerName, "127.0.0.1", "AS15169 Google LLC", "Poland", true)
                .thenAccept(success -> msg(source, config.formatMessage(
                        success ? "messages.webhook.success" : "messages.webhook.failed",
                        "{EVENT}", eventName)));
    }

    /**
     * Maps {@code /antivpn webhook test [allowed|blocked]} to the webhooks.yml
     * event name: no argument means the {@code test} embed, {@code allowed} is
     * {@code vpn-allow} and {@code blocked} is {@code vpn-block}.
     *
     * @return the event name, or {@code null} when the argument is unknown
     */
    private static String resolveTestEvent(String input) {
        if (input == null || input.trim().isEmpty()) {
            return "test";
        }
        switch (input.trim().toLowerCase(Locale.ROOT)) {
            case "test":
                return "test";
            case "allowed":
            case "allow":
            case "vpn-allow":
                return "vpn-allow";
            case "blocked":
            case "block":
            case "vpn-block":
                return "vpn-block";
            default:
                return null;
        }
    }

    private void handleLanguage(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            String current = plugin.getLanguage();
            msg(source, "");
            msg(source, config.getMessage("messages.lang.list-header"));
            for (String code : LanguageCatalog.codes()) {
                msg(source, config.formatMessage(
                        code.equals(current) ? "messages.lang.list-entry-selected" : "messages.lang.list-entry",
                        "{LANGUAGE}", LanguageCatalog.displayName(code),
                        "{CODE}", code));
            }
            msg(source, config.formatMessage("messages.lang.usage", "{LABEL}", LABEL));
            msg(source, "");
            return;
        }

        String requested = args[1];
        String code = LanguageCatalog.resolve(requested);
        if (code == null) {
            msg(source, config.formatMessage("messages.lang.invalid",
                    "{INPUT}", requested,
                    "{CODES}", String.join(", ", LanguageCatalog.codes())));
            return;
        }
        if (code.equals(plugin.getLanguage())) {
            msg(source, config.formatMessage("messages.lang.current",
                    "{LANGUAGE}", LanguageCatalog.displayName(code),
                    "{CODE}", code));
            return;
        }
        if (plugin.setLanguage(code)) {
            msg(source, plugin.getConfigManager().formatMessage("messages.lang.changed",
                    "{LANGUAGE}", LanguageCatalog.displayName(code),
                    "{CODE}", code));
        }
    }

    private void msg(CommandSource source, String legacyText) {
        source.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(legacyText));
    }

    @Override
    public List<String> suggest(Invocation invocation) {
        String[] args = invocation.arguments();

        if (args.length == 0 || args.length == 1) {
            String sub = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
            return Arrays.asList("reload", "status", "check", "whitelist", "cache", "webhook", "lang", "help")
                    .stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("lang")) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            return LanguageCatalog.codes().stream()
                    .filter(code -> code.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            return plugin.getServer().getAllPlayers().stream()
                    .map(Player::getUsername)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("cache")) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            return Arrays.asList("clear", "info").stream().filter(s -> s.startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("clear")) {
            List<String> options = new ArrayList<>();
            options.add("*");
            options.addAll(plugin.getVpnService().getCachedIps());
            String sub = args[2].toLowerCase(Locale.ROOT);
            return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("info")) {
            List<String> options = new ArrayList<>(plugin.getVpnService().getCachedIps());
            for (Player p : plugin.getServer().getAllPlayers()) {
                options.add(p.getUsername());
            }
            String sub = args[2].toLowerCase(Locale.ROOT);
            return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("webhook")) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            return Arrays.asList("toggle", "test").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("webhook") && args[1].equalsIgnoreCase("test")) {
            String sub = args[2].toLowerCase(Locale.ROOT);
            return Arrays.asList("allowed", "blocked").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("whitelist")) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            return Arrays.asList("list", "add", "remove").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("add")) {
            String sub = args[2].toLowerCase(Locale.ROOT);
            return plugin.getServer().getAllPlayers().stream()
                    .map(Player::getUsername)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("remove")) {
            String sub = args[2].toLowerCase(Locale.ROOT);
            return WhitelistEntry.values(plugin.getConfigManager().getWhitelist()).stream()
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(sub))
                    .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }
}
