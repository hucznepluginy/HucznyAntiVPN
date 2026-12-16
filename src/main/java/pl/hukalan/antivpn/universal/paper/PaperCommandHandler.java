package pl.hukalan.antivpn.universal.paper;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;
import pl.hukalan.antivpn.universal.HucznyAntiVPN;
import pl.hukalan.antivpn.universal.cache.CacheEntry;
import pl.hukalan.antivpn.universal.check.IpValidator;
import pl.hukalan.antivpn.universal.check.VPNResult;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.platform.WebhooksConfigUpdater;
import pl.hukalan.antivpn.universal.whitelist.WhitelistEntry;

public class PaperCommandHandler implements CommandExecutor, TabCompleter {

    private final HucznyAntiVPN plugin;

    public PaperCommandHandler(HucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();

        if (!sender.hasPermission("antivpn.admin")) {
            sender.sendMessage(config.getMessage("messages.permission.cant-use"));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload":
                plugin.loadDatabaseFile();
                plugin.loadWhitelistFile();
                plugin.loadLanguageFiles();
                config.load();
                plugin.loadWebhooksFile();
                plugin.loadMotdFile();
                plugin.getVpnService().reload();
                sender.sendMessage(config.getMessage("messages.reload.success"));
                break;

            case "status":
                sendStatus(sender);
                break;

            case "check":
                if (args.length < 2) {
                    sender.sendMessage(config.formatMessage("messages.check.usage", "{LABEL}", label));
                    return true;
                }
                handleCheck(sender, label, args[1]);
                break;

            case "whitelist":
                handleWhitelist(sender, label, args);
                break;

            case "cache":
                handleCache(sender, label, args);
                break;

            case "webhook":
                handleWebhook(sender, label, args);
                break;

            case "lang":
            case "language":
                handleLanguage(sender, label, args);
                break;

            case "help":
                sendHelp(sender, label);
                break;

            default:
                sender.sendMessage(config.formatMessage("messages.usage.unknown-argument",
                        "{INPUT}", args[0], "{LABEL}", label));
                sendHelp(sender, label);
                break;
        }

        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        PaperConfigManager config = plugin.getConfigManager();
        for (String line : config.formatMessageList("messages.help", "{LABEL}", label)) {
            sender.sendMessage(line);
        }
    }

    private String resolveIp(String target) {
        if (target == null || target.isEmpty()) {
            return target;
        }
        org.bukkit.entity.Player player = plugin.getServer().getPlayerExact(target);
        if (player == null) {
            player = plugin.getServer().getPlayer(target);
        }
        if (player != null && player.isOnline() && player.getAddress() != null) {
            return player.getAddress().getAddress().getHostAddress();
        }
        return target;
    }

    /** Localized "enabled"/"disabled" word. */
    private String onOff(boolean value) {
        return plugin.getConfigManager().getMessage(value ? "messages.state.enabled" : "messages.state.disabled");
    }

    /** Localized "yes"/"no" word. */
    private String yesNo(boolean value) {
        return plugin.getConfigManager().getMessage(value ? "messages.state.yes" : "messages.state.no");
    }

    private void sendStatus(CommandSender sender) {
        PaperVPNService vpnService = plugin.getVpnService();
        PaperConfigManager config = plugin.getConfigManager();
        String language = plugin.getLanguage();

        String apiKey = config.getApiKey();
        boolean hasKey = apiKey != null && !apiKey.isEmpty()
                && !apiKey.equals("YOUR_API_KEY") && !apiKey.equals("API_KEY")
                && !apiKey.toLowerCase().contains("wklej")
                && !apiKey.toLowerCase().contains("klucz");

        sender.sendMessage("");
        sender.sendMessage(config.formatMessage("messages.status.version",
                "{VERSION}", plugin.getDescription().getVersion() + " (" + plugin.getPlatformLabel() + ")"));
        sender.sendMessage(config.formatMessage("messages.status.language",
                "{LANGUAGE}", LanguageCatalog.displayName(language) + " (" + language + ")"));
        sender.sendMessage(config.formatMessage("messages.status.storage",
                "{STORAGE}", vpnService.getStorageLabel()));
        sender.sendMessage(config.formatMessage("messages.status.cache",
                "{CACHE_SIZE}", String.valueOf(vpnService.getCacheSize()),
                "{TTL}", String.valueOf(config.getCacheHours())));
        sender.sendMessage(config.formatMessage("messages.status.checks",
                "{TOTAL_CHECKS}", String.valueOf(vpnService.getTotalChecks())));
        sender.sendMessage(config.formatMessage("messages.status.blocks",
                "{TOTAL_BLOCKS}", String.valueOf(vpnService.getTotalBlocks())));
        sender.sendMessage(config.formatMessage("messages.status.whitelist",
                "{WHITELIST_COUNT}", String.valueOf(config.getWhitelist().size())));
        sender.sendMessage(config.formatMessage("messages.status.webhooks",
                "{WEBHOOKS_STATUS}", onOff(config.isWebhooksEnabled())));
        sender.sendMessage(config.formatMessage("messages.status.notify",
                "{NOTIFY_STATUS}", yesNo(config.isNotifyStaff())));
        sender.sendMessage(config.formatMessage("messages.status.datacenter",
                "{DATACENTER_STATUS}", yesNo(config.isBlockDatacenter())));
        sender.sendMessage(config.formatMessage("messages.status.risk",
                "{RISK}", config.getBlockRisk() > 0
                        ? String.valueOf(config.getBlockRisk())
                        : config.getMessage("messages.state.disabled")));
        sender.sendMessage(config.formatMessage("messages.status.api-key",
                "{API_STATUS}", config.getMessage(hasKey ? "messages.state.configured" : "messages.state.missing")));
        sender.sendMessage(config.formatMessage("messages.status.cache-hits",
                "{CACHE_HITS}", String.valueOf(vpnService.getCacheHits())));
        long apiErrors = vpnService.getApiErrors();
        sender.sendMessage(config.formatMessage("messages.status.api-errors",
                "{API_ERRORS}", (apiErrors > 0 ? "&c" : "&a") + apiErrors));
        sender.sendMessage(config.formatMessage("messages.status.last-api-status",
                "{LAST_API_STATUS}", String.valueOf(vpnService.getLastApiStatus())));
        sender.sendMessage(config.formatMessage("messages.status.fail-mode",
                "{FAIL_MODE}", config.getMessage(config.isFailClosed()
                        ? "messages.state.fail-closed"
                        : "messages.state.fail-open")));
        sender.sendMessage(config.formatMessage("messages.status.in-flight",
                "{IN_FLIGHT}", String.valueOf(vpnService.getInFlightCount())));
        sender.sendMessage("");
    }

    private void handleCheck(CommandSender sender, String label, String target) {
        PaperConfigManager config = plugin.getConfigManager();
        String ip = resolveIp(target);
        if (!IpValidator.isValid(ip)) {
            sender.sendMessage(config.getMessage("messages.check.invalid-ip"));
            return;
        }
        sender.sendMessage(config.formatMessage("messages.check.checking", "{IP}", ip));

        PaperScheduler scheduler = plugin.getTaskScheduler();
        scheduler.async(() -> {
            VPNResult result = plugin.getVpnService().check(ip);

            reply(sender, () -> {
                String status = config.getMessage(result.isVpn()
                        ? "messages.check.status-vpn"
                        : "messages.check.status-clean");

                sender.sendMessage("");
                sender.sendMessage(config.formatMessage("messages.check.line-ip", "{IP}", ip));
                sender.sendMessage(config.formatMessage("messages.check.line-status", "{STATUS}", status));
                sender.sendMessage(config.formatMessage("messages.check.line-country",
                        "{COUNTRY}", result.getCountry()));
                sender.sendMessage(config.formatMessage("messages.check.line-asn", "{ASN}", result.getAsn()));
                sender.sendMessage("");
            });
        });
    }

    /**
     * Replies on a thread that is allowed to touch the sender: on Folia the
     * player's own region, otherwise the main thread/event loop.
     */
    private void reply(CommandSender sender, Runnable task) {
        PaperScheduler scheduler = plugin.getTaskScheduler();
        if (sender instanceof Player player) {
            scheduler.forPlayer(player, task);
        } else {
            scheduler.sync(task);
        }
    }

    private void handleWhitelist(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            sender.sendMessage(config.formatMessage("messages.whitelist.usage", "{LABEL}", label));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list":
                sendWhitelist(sender);
                break;

            case "add":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("messages.whitelist.usage", "{LABEL}", label));
                    return;
                }
                sender.sendMessage(config.formatMessage(
                        config.addToWhitelist(args[2]).messageKey(),
                        "{ENTRY}", whitelistEntryDisplay(args[2])));
                break;

            case "remove":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("messages.whitelist.usage", "{LABEL}", label));
                    return;
                }
                sender.sendMessage(config.formatMessage(
                        config.removeFromWhitelist(args[2])
                                ? "messages.whitelist.removed"
                                : "messages.whitelist.not-found",
                        "{ENTRY}", whitelistEntryDisplay(args[2])));
                break;

            default:
                sender.sendMessage(config.formatMessage("messages.whitelist.usage", "{LABEL}", label));
                break;
        }
    }

    /** The whole whitelist grouped by type: IP addresses, then players, then ASNs. */
    private void sendWhitelist(CommandSender sender) {
        PaperConfigManager config = plugin.getConfigManager();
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

        sender.sendMessage("");
        sender.sendMessage(config.formatMessage("messages.whitelist.list.header",
                "{COUNT}", String.valueOf(entries.size())));
        if (ips.isEmpty() && players.isEmpty() && asns.isEmpty()) {
            sender.sendMessage(config.getMessage("messages.whitelist.list.empty"));
        } else {
            sendWhitelistGroup(sender, "messages.whitelist.list.ip", ips);
            sendWhitelistGroup(sender, "messages.whitelist.list.player", players);
            sendWhitelistGroup(sender, "messages.whitelist.list.asn", asns);
        }
        sender.sendMessage("");
    }

    private void sendWhitelistGroup(CommandSender sender, String headerKey, Set<String> values) {
        if (values.isEmpty()) {
            return;
        }
        PaperConfigManager config = plugin.getConfigManager();
        sender.sendMessage(config.getMessage(headerKey));
        for (String value : values) {
            sender.sendMessage(config.formatMessage("messages.whitelist.list.entry", "{ENTRY}", value));
        }
    }

    /** Entry value as shown in messages: {@code ip:1.2.3.4} -> {@code 1.2.3.4}, {@code asn:as5617} -> {@code AS5617}. */
    private static String whitelistEntryDisplay(String input) {
        WhitelistEntry entry = WhitelistEntry.parseCommandInput(input);
        return entry != null ? entry.getValue() : input;
    }

    private void handleCache(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();
        if (args.length < 2) {
            sender.sendMessage(config.formatMessage("messages.cache.usage", "{LABEL}", label));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "clear":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("messages.cache.usage", "{LABEL}", label));
                    return;
                }
                clearCache(sender, args[2]);
                break;

            case "info":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("messages.cache.usage", "{LABEL}", label));
                    return;
                }
                sendCacheInfo(sender, args[2].trim());
                break;

            default:
                sender.sendMessage(config.formatMessage("messages.cache.usage", "{LABEL}", label));
                break;
        }
    }

    private void clearCache(CommandSender sender, String target) {
        PaperConfigManager config = plugin.getConfigManager();
        if ("*".equals(target) || "all".equalsIgnoreCase(target)) {
            int cleared = plugin.getVpnService().clearAllCache();
            sender.sendMessage(config.formatMessage("messages.cache.clear.all",
                    "{COUNT}", String.valueOf(cleared)));
        } else {
            boolean removed = plugin.getVpnService().removeCache(target);
            sender.sendMessage(config.formatMessage(
                    removed ? "messages.cache.clear.single" : "messages.cache.not-found",
                    "{IP}", target));
        }
    }

    private void sendCacheInfo(CommandSender sender, String target) {
        PaperConfigManager config = plugin.getConfigManager();
        String ip = resolveIp(target);
        CacheEntry entry = plugin.getVpnService().getCacheEntry(ip);
        if (entry == null) {
            sender.sendMessage(config.formatMessage("messages.cache.not-found", "{IP}", ip));
            return;
        }
        long ageMinutes = (System.currentTimeMillis() - entry.getTime()) / 60000L;
        long totalTtlMinutes = plugin.getConfigManager().getCacheHours() * 60L;
        long remainingMinutes = Math.max(0, totalTtlMinutes - ageMinutes);

        String status = config.getMessage(entry.isVpn()
                ? "messages.cache.info.status-vpn"
                : "messages.cache.info.status-clean");

        sender.sendMessage("");
        sender.sendMessage(config.formatMessage("messages.cache.info.status", "{STATUS}", status));
        sender.sendMessage(config.formatMessage("messages.cache.info.asn", "{ASN}", entry.getAsn()));
        sender.sendMessage(config.formatMessage("messages.cache.info.country",
                "{COUNTRY}", entry.getCountry()));
        sender.sendMessage(config.formatMessage("messages.cache.info.time",
                "{MINUTES}", String.valueOf(ageMinutes),
                "{REMAINING}", String.valueOf(remainingMinutes)));
        sender.sendMessage("");
    }

    private void handleWebhook(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();
        if (args.length < 2) {
            sender.sendMessage(config.formatMessage("messages.webhook.usage", "{LABEL}", label));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "toggle":
                toggleWebhooks(sender);
                break;

            case "test":
                handleWebhookTest(sender, label, args);
                break;

            default:
                sender.sendMessage(config.formatMessage("messages.webhook.usage", "{LABEL}", label));
                break;
        }
    }

    /** Flips the root {@code enabled:} switch in webhooks.yml, keeping every comment. */
    private void toggleWebhooks(CommandSender sender) {
        PaperConfigManager config = plugin.getConfigManager();
        boolean target = !config.isWebhooksEnabled();
        File file = new File(plugin.getDataFolder(), "webhooks.yml");
        if (!file.isFile()) {
            plugin.loadWebhooksFile();
        }
        if (!WebhooksConfigUpdater.write(file.toPath(), target)) {
            sender.sendMessage(config.getMessage("messages.webhook.save-failed"));
            return;
        }
        plugin.loadWebhooksFile();
        sender.sendMessage(config.formatMessage("messages.webhook.toggled",
                "{STATUS}", onOff(config.isWebhooksEnabled())));
    }

    private void handleWebhookTest(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();

        String requested = args.length >= 3 ? args[2] : "";
        String targetEvent = resolveTestEvent(requested);
        if (targetEvent == null) {
            sender.sendMessage(config.formatMessage("messages.usage.unknown-argument",
                    "{INPUT}", requested, "{LABEL}", label));
            return;
        }

        if (!config.isWebhooksEnabled()) {
            sender.sendMessage(config.getMessage("messages.webhook.disabled"));
            return;
        }

        String playerName = sender.getName();
        sender.sendMessage(config.formatMessage("messages.webhook.sending", "{EVENT}", targetEvent));

        final String eventName = targetEvent;
        PaperDiscordWebhook.send(eventName, playerName, "127.0.0.1", "AS15169 Google LLC", "Poland", true)
                .thenAccept(success -> reply(sender, () -> sender.sendMessage(config.formatMessage(
                        success ? "messages.webhook.success" : "messages.webhook.failed",
                        "{EVENT}", eventName))));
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

    private void handleLanguage(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            String current = plugin.getLanguage();
            sender.sendMessage("");
            sender.sendMessage(config.getMessage("messages.lang.list-header"));
            for (String code : LanguageCatalog.codes()) {
                sender.sendMessage(config.formatMessage(
                        code.equals(current) ? "messages.lang.list-entry-selected" : "messages.lang.list-entry",
                        "{LANGUAGE}", LanguageCatalog.displayName(code),
                        "{CODE}", code));
            }
            sender.sendMessage(config.formatMessage("messages.lang.usage", "{LABEL}", label));
            sender.sendMessage("");
            return;
        }

        String requested = args[1];
        String code = LanguageCatalog.resolve(requested);
        if (code == null) {
            sender.sendMessage(config.formatMessage("messages.lang.invalid",
                    "{INPUT}", requested,
                    "{CODES}", String.join(", ", LanguageCatalog.codes())));
            return;
        }
        if (code.equals(plugin.getLanguage())) {
            sender.sendMessage(config.formatMessage("messages.lang.current",
                    "{LANGUAGE}", LanguageCatalog.displayName(code),
                    "{CODE}", code));
            return;
        }
        if (plugin.setLanguage(code)) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("messages.lang.changed",
                    "{LANGUAGE}", LanguageCatalog.displayName(code),
                    "{CODE}", code));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("antivpn.admin")) {
            return Collections.emptyList();
        }

        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            StringUtil.copyPartialMatches(args[0],
                    Arrays.asList("reload", "status", "check", "whitelist", "cache", "webhook", "lang", "help"),
                    completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("lang")) {
            StringUtil.copyPartialMatches(args[1], LanguageCatalog.codes(), completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            List<String> options = new ArrayList<>();
            for (org.bukkit.entity.Player p : plugin.getServer().getOnlinePlayers()) {
                options.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[1], options, completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("cache")) {
            StringUtil.copyPartialMatches(args[1], Arrays.asList("clear", "info"), completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("clear")) {
            List<String> options = new ArrayList<>();
            options.add("*");
            options.addAll(plugin.getVpnService().getCachedIps());
            StringUtil.copyPartialMatches(args[2], options, completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("info")) {
            List<String> options = new ArrayList<>(plugin.getVpnService().getCachedIps());
            for (org.bukkit.entity.Player p : plugin.getServer().getOnlinePlayers()) {
                options.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[2], options, completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("webhook")) {
            StringUtil.copyPartialMatches(args[1], Arrays.asList("toggle", "test"), completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("webhook") && args[1].equalsIgnoreCase("test")) {
            StringUtil.copyPartialMatches(args[2], Arrays.asList("allowed", "blocked"), completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("whitelist")) {
            StringUtil.copyPartialMatches(args[1], Arrays.asList("list", "add", "remove"), completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("add")) {
            List<String> options = new ArrayList<>();
            for (org.bukkit.entity.Player p : plugin.getServer().getOnlinePlayers()) {
                options.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[2], options, completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("remove")) {
            StringUtil.copyPartialMatches(args[2],
                    WhitelistEntry.values(plugin.getConfigManager().getWhitelist()), completions);
        }

        Collections.sort(completions);
        return completions;
    }
}
