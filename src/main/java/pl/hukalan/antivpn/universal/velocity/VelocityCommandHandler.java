package pl.hukalan.antivpn.universal.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import pl.hukalan.antivpn.universal.VelocityHucznyAntiVPN;
import pl.hukalan.antivpn.universal.cache.CacheEntry;
import pl.hukalan.antivpn.universal.check.IpValidator;
import pl.hukalan.antivpn.universal.check.VPNResult;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.whitelist.WhitelistEntry;

public class VelocityCommandHandler implements SimpleCommand {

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

        switch (args[0].toLowerCase()) {
            case "reload":
                plugin.loadConfigs();
                plugin.getVpnService().reload();
                msg(source, config.getMessage("reload-success"));
                break;

            case "status":
                sendStatus(source);
                break;

            case "check":
                if (args.length < 2) {
                    msg(source, config.formatMessage("commands.check.usage", "{LABEL}", "antivpn"));
                    return;
                }
                handleCheck(source, args[1]);
                break;

            case "whitelist":
                handleWhitelist(source, args);
                break;

            case "clearcache":
                if (args.length < 2) {
                    msg(source, config.formatMessage("commands.clearcache.usage", "{LABEL}", "antivpn"));
                    return;
                }
                handleClearCache(source, args[1]);
                break;

            case "cache":
                handleCacheCommand(source, args);
                break;

            case "testwebhook":
            case "webhook":
                handleWebhookTest(source, args);
                break;

            case "lang":
            case "language":
                handleLanguage(source, args);
                break;

            default:
                sendHelp(source);
                break;
        }
    }

    private void sendHelp(CommandSource source) {
        VelocityConfigManager config = plugin.getConfigManager();
        msg(source, "");
        msg(source, config.getMessage("commands.help.header"));
        msg(source, config.formatMessage("commands.help.reload", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.status", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.check", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.clearcache", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.cache-info", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.whitelist", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.webhook", "{LABEL}", "antivpn"));
        msg(source, config.formatMessage("commands.help.lang", "{LABEL}", "antivpn"));
        msg(source, config.getMessage("commands.help.footer"));
        msg(source, "");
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
        return plugin.getConfigManager().getMessage(value ? "state.enabled" : "state.disabled");
    }

    /** Localized "yes"/"no" word. */
    private String yesNo(boolean value) {
        return plugin.getConfigManager().getMessage(value ? "state.yes" : "state.no");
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
        msg(source, config.getMessage("commands.status.header"));
        msg(source, config.formatMessage("commands.status.version",
                "{VERSION}", VelocityHucznyAntiVPN.VERSION + " (Velocity)"));
        msg(source, config.formatMessage("commands.status.language",
                "{LANGUAGE}", LanguageCatalog.displayName(language) + " (" + language + ")"));
        msg(source, config.formatMessage("commands.status.storage",
                "{STORAGE}", vpnService.getStorageLabel()));
        msg(source, config.formatMessage("commands.status.cache",
                "{CACHE_SIZE}", String.valueOf(vpnService.getCacheSize()),
                "{TTL}", String.valueOf(config.getCacheHours())));
        msg(source, config.formatMessage("commands.status.checks",
                "{TOTAL_CHECKS}", String.valueOf(vpnService.getTotalChecks())));
        msg(source, config.formatMessage("commands.status.blocks",
                "{TOTAL_BLOCKS}", String.valueOf(vpnService.getTotalBlocks())));
        msg(source, config.formatMessage("commands.status.whitelist",
                "{WHITELIST_COUNT}", String.valueOf(config.getWhitelist().size())));
        msg(source, config.formatMessage("commands.status.webhooks",
                "{WEBHOOKS_STATUS}", onOff(config.isWebhooksEnabled())));
        msg(source, config.formatMessage("commands.status.notify",
                "{NOTIFY_STATUS}", yesNo(config.isNotifyStaff())));
        msg(source, config.formatMessage("commands.status.datacenter",
                "{DATACENTER_STATUS}", yesNo(config.isBlockDatacenter())));
        msg(source, config.formatMessage("commands.status.risk",
                "{RISK}", config.getBlockRisk() > 0
                        ? String.valueOf(config.getBlockRisk())
                        : config.getMessage("state.disabled")));
        msg(source, config.formatMessage("commands.status.api-key",
                "{API_STATUS}", config.getMessage(hasKey ? "state.configured" : "state.missing")));
        msg(source, config.formatMessage("commands.status.cache-hits",
                "{CACHE_HITS}", String.valueOf(vpnService.getCacheHits())));
        long apiErrors = vpnService.getApiErrors();
        msg(source, config.formatMessage("commands.status.api-errors",
                "{API_ERRORS}", (apiErrors > 0 ? "&c" : "&a") + apiErrors));
        msg(source, config.formatMessage("commands.status.last-api-status",
                "{LAST_API_STATUS}", String.valueOf(vpnService.getLastApiStatus())));
        msg(source, config.formatMessage("commands.status.fail-mode",
                "{FAIL_MODE}", config.getMessage(config.isFailClosed() ? "state.fail-closed" : "state.fail-open")));
        msg(source, config.formatMessage("commands.status.in-flight",
                "{IN_FLIGHT}", String.valueOf(vpnService.getInFlightCount())));
        msg(source, config.getMessage("commands.status.footer"));
        msg(source, "");
    }

    private void handleCheck(CommandSource source, String target) {
        VelocityConfigManager config = plugin.getConfigManager();
        String ip = resolveIp(target);
        if (!IpValidator.isValid(ip)) {
            msg(source, config.getMessage("commands.check.invalid-ip"));
            return;
        }
        msg(source, config.formatMessage("commands.check.checking", "{IP}", ip));

        plugin.getServer().getScheduler().buildTask(plugin, () -> {
            VPNResult result = plugin.getVpnService().check(ip);

            String status = config.getMessage(result.isVpn()
                    ? "commands.check.status-vpn"
                    : "commands.check.status-clean");

            msg(source, "");
            msg(source, config.getMessage("commands.check.header"));
            msg(source, config.formatMessage("commands.check.line-ip", "{IP}", ip));
            msg(source, config.formatMessage("commands.check.line-status", "{STATUS}", status));
            msg(source, config.formatMessage("commands.check.line-country", "{COUNTRY}", result.getCountry()));
            msg(source, config.formatMessage("commands.check.line-asn", "{ASN}", result.getAsn()));
            msg(source, config.getMessage("commands.check.footer"));
            msg(source, "");
        }).schedule();
    }

    private void handleWhitelist(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            msg(source, config.formatMessage("commands.whitelist.usage", "{LABEL}", "antivpn"));
            return;
        }

        if (args[1].equalsIgnoreCase("asn")) {
            handleWhitelistAsn(source, args);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "list":
                List<String> list = config.getWhitelist();
                msg(source, "");
                msg(source, config.formatMessage("commands.whitelist.list-header",
                        "{COUNT}", String.valueOf(list.size())));
                if (list.isEmpty()) {
                    msg(source, config.getMessage("commands.whitelist.list-empty"));
                } else {
                    for (String entry : list) {
                        msg(source, config.formatMessage("commands.whitelist.list-entry", "{ENTRY}", entry));
                    }
                }
                msg(source, "");
                break;

            case "add":
                if (args.length < 3) {
                    msg(source, config.formatMessage("commands.whitelist.usage", "{LABEL}", "antivpn"));
                    return;
                }
                msg(source, config.formatMessage(
                        config.addToWhitelist(args[2]).messageKey(),
                        "{ENTRY}", args[2]));
                break;

            case "remove":
                if (args.length < 3) {
                    msg(source, config.formatMessage("commands.whitelist.usage", "{LABEL}", "antivpn"));
                    return;
                }
                msg(source, config.formatMessage(
                        config.removeFromWhitelist(args[2])
                                ? "commands.whitelist.removed"
                                : "commands.whitelist.not-found",
                        "{ENTRY}", args[2]));
                break;

            default:
                msg(source, config.formatMessage("commands.whitelist.usage", "{LABEL}", "antivpn"));
                break;
        }
    }

    private void handleWhitelistAsn(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();
        if (args.length < 3) {
            msg(source, config.formatMessage("commands.whitelist.asn-usage", "{LABEL}", "antivpn"));
            return;
        }
        switch (args[2].toLowerCase()) {
            case "list":
                List<String> list = config.getWhitelistAsn();
                msg(source, "");
                msg(source, config.formatMessage("commands.whitelist.asn-list-header",
                        "{COUNT}", String.valueOf(list.size())));
                if (list.isEmpty()) {
                    msg(source, config.getMessage("commands.whitelist.asn-list-empty"));
                } else {
                    for (String asn : list) {
                        msg(source, config.formatMessage("commands.whitelist.asn-list-entry", "{ENTRY}", asn));
                    }
                }
                msg(source, "");
                break;
            case "add":
                msg(source, config.formatMessage("commands.whitelist.asn-manual",
                        "{ENTRY}", args.length >= 4 ? args[3] : "asn:AS12345"));
                return;
            case "remove":
                if (args.length < 4) {
                    msg(source, config.formatMessage("commands.whitelist.asn-usage", "{LABEL}", "antivpn"));
                    return;
                }
                msg(source, config.formatMessage(
                        config.removeFromWhitelistAsn(args[3])
                                ? "commands.whitelist.asn-removed"
                                : "commands.whitelist.asn-not-found",
                        "{ENTRY}", args[3]));
                break;
            default:
                msg(source, config.formatMessage("commands.whitelist.asn-usage", "{LABEL}", "antivpn"));
                break;
        }
    }

    private void handleClearCache(CommandSource source, String target) {
        VelocityConfigManager config = plugin.getConfigManager();
        if ("all".equalsIgnoreCase(target) || "*".equals(target)) {
            int cleared = plugin.getVpnService().clearAllCache();
            msg(source, config.formatMessage("commands.clearcache.cleared-all",
                    "{COUNT}", String.valueOf(cleared)));
        } else {
            boolean removed = plugin.getVpnService().removeCache(target);
            msg(source, config.formatMessage(
                    removed ? "commands.clearcache.cleared-single" : "commands.clearcache.not-found",
                    "{IP}", target));
        }
    }

    private void handleCacheCommand(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();
        if (args.length < 2) {
            msg(source, config.formatMessage("commands.cache.usage", "{LABEL}", "antivpn"));
            return;
        }

        switch (args[1].toLowerCase()) {
            case "clear":
                if (args.length < 3) {
                    msg(source, config.formatMessage("commands.cache.usage", "{LABEL}", "antivpn"));
                    return;
                }
                handleClearCache(source, args[2]);
                break;

            case "info":
                if (args.length < 3) {
                    msg(source, config.formatMessage("commands.cache.usage", "{LABEL}", "antivpn"));
                    return;
                }
                String ip = resolveIp(args[2].trim());
                CacheEntry entry = plugin.getVpnService().getCacheEntry(ip);
                if (entry == null) {
                    msg(source, config.formatMessage("commands.clearcache.not-found", "{IP}", ip));
                    return;
                }
                long ageMinutes = (System.currentTimeMillis() - entry.getTime()) / 60000L;
                long totalTtlMinutes = plugin.getConfigManager().getCacheHours() * 60L;
                long remainingMinutes = Math.max(0, totalTtlMinutes - ageMinutes);

                String status = config.getMessage(entry.isVpn()
                        ? "commands.cache.status-vpn"
                        : "commands.cache.status-clean");

                msg(source, "");
                msg(source, config.getMessage("commands.cache.info-header"));
                msg(source, config.formatMessage("commands.cache.info-status", "{STATUS}", status));
                msg(source, config.formatMessage("commands.cache.info-asn", "{ASN}", entry.getAsn()));
                msg(source, config.formatMessage("commands.cache.info-country",
                        "{COUNTRY}", entry.getCountry()));
                msg(source, config.formatMessage("commands.cache.info-time",
                        "{MINUTES}", String.valueOf(ageMinutes),
                        "{REMAINING}", String.valueOf(remainingMinutes)));
                msg(source, config.getMessage("commands.cache.info-footer"));
                msg(source, "");
                break;

            default:
                msg(source, config.formatMessage("commands.cache.usage", "{LABEL}", "antivpn"));
                break;
        }
    }

    private void handleWebhookTest(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();

        if (!config.isWebhooksEnabled()) {
            msg(source, config.getMessage("commands.webhook.disabled"));
            return;
        }

        String targetEvent = "test";
        if (args[0].equalsIgnoreCase("webhook") && args.length >= 2 && !args[1].equalsIgnoreCase("test")) {
            targetEvent = args[1].toLowerCase();
        } else if (args[0].equalsIgnoreCase("webhook") && args.length >= 3) {
            targetEvent = args[2].toLowerCase();
        } else if (args[0].equalsIgnoreCase("testwebhook") && args.length >= 2) {
            targetEvent = args[1].toLowerCase();
        }

        String playerName = (source instanceof Player) ? ((Player) source).getUsername() : "Console";
        msg(source, config.formatMessage("commands.webhook.sending", "{EVENT}", targetEvent));

        final String eventName = targetEvent;
        VelocityDiscordWebhook.send(eventName, playerName, "127.0.0.1", "AS15169 Google LLC", "Poland")
                .thenAccept(success -> msg(source, config.formatMessage(
                        success ? "commands.webhook.success" : "commands.webhook.failed",
                        "{EVENT}", eventName)));
    }

    private void handleLanguage(CommandSource source, String[] args) {
        VelocityConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            String current = plugin.getLanguage();
            msg(source, "");
            msg(source, config.getMessage("commands.lang.list-header"));
            for (String code : LanguageCatalog.codes()) {
                msg(source, config.formatMessage(
                        code.equals(current) ? "commands.lang.list-entry-selected" : "commands.lang.list-entry",
                        "{LANGUAGE}", LanguageCatalog.displayName(code),
                        "{CODE}", code));
            }
            msg(source, config.formatMessage("commands.lang.usage", "{LABEL}", "antivpn"));
            msg(source, config.getMessage("commands.lang.list-footer"));
            msg(source, "");
            return;
        }

        String requested = args[1];
        String code = LanguageCatalog.resolve(requested);
        if (code == null) {
            msg(source, config.formatMessage("commands.lang.invalid",
                    "{INPUT}", requested,
                    "{CODES}", String.join(", ", LanguageCatalog.codes())));
            return;
        }
        if (code.equals(plugin.getLanguage())) {
            msg(source, config.formatMessage("commands.lang.current",
                    "{LANGUAGE}", LanguageCatalog.displayName(code),
                    "{CODE}", code));
            return;
        }
        if (plugin.setLanguage(code)) {
            msg(source, plugin.getConfigManager().formatMessage("commands.lang.changed",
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
            String sub = args.length == 1 ? args[0].toLowerCase() : "";
            return Arrays.asList("reload", "status", "check", "whitelist", "clearcache", "cache",
                            "testwebhook", "webhook", "lang").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("lang")) {
            String sub = args[1].toLowerCase();
            return LanguageCatalog.codes().stream()
                    .filter(code -> code.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            String sub = args[1].toLowerCase();
            return plugin.getServer().getAllPlayers().stream()
                    .map(Player::getUsername)
                    .filter(name -> name.toLowerCase().startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("clearcache")) {
            List<String> options = new ArrayList<>();
            options.add("all");
            options.addAll(plugin.getVpnService().getCachedIps());
            String sub = args[1].toLowerCase();
            return options.stream().filter(s -> s.toLowerCase().startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("cache")) {
            String sub = args[1].toLowerCase();
            return Arrays.asList("clear", "info").stream().filter(s -> s.startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("clear")) {
            List<String> options = new ArrayList<>();
            options.add("all");
            options.addAll(plugin.getVpnService().getCachedIps());
            String sub = args[2].toLowerCase();
            return options.stream().filter(s -> s.toLowerCase().startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("info")) {
            List<String> options = new ArrayList<>(plugin.getVpnService().getCachedIps());
            for (Player p : plugin.getServer().getAllPlayers()) {
                options.add(p.getUsername());
            }
            String sub = args[2].toLowerCase();
            return options.stream().filter(s -> s.toLowerCase().startsWith(sub)).collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("webhook")) {
            String sub = args[1].toLowerCase();
            return Arrays.asList("test", "vpn-block", "vpn-allow").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("testwebhook")) {
            String sub = args[1].toLowerCase();
            return Arrays.asList("test", "vpn-block", "vpn-allow").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("webhook") && args[1].equalsIgnoreCase("test")) {
            String sub = args[2].toLowerCase();
            return Arrays.asList("test", "vpn-block", "vpn-allow").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("whitelist")) {
            String sub = args[1].toLowerCase();
            return Arrays.asList("list", "add", "remove", "asn").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("asn")) {
            String sub = args[2].toLowerCase();
            return Arrays.asList("list", "remove").stream()
                    .filter(s -> s.startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 4 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("asn")
                && args[2].equalsIgnoreCase("remove")) {
            String sub = args[3].toLowerCase();
            return plugin.getConfigManager().getWhitelistAsn().stream()
                    .filter(s -> s.toLowerCase().startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("add")) {
            String sub = args[2].toLowerCase();
            return plugin.getServer().getAllPlayers().stream()
                    .map(Player::getUsername)
                    .filter(name -> name.toLowerCase().startsWith(sub))
                    .collect(Collectors.toList());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("remove")) {
            String sub = args[2].toLowerCase();
            return WhitelistEntry.values(plugin.getConfigManager().getWhitelist()).stream()
                    .filter(s -> s.toLowerCase().startsWith(sub))
                    .collect(Collectors.toList());
        }

        return Collections.emptyList();
    }
}
