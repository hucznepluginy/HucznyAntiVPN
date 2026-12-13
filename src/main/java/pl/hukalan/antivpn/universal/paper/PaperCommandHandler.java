package pl.hukalan.antivpn.universal.paper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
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
            sender.sendMessage(config.getMessage("no-permission"));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload":
                plugin.loadDatabaseFile();
                plugin.loadWhitelistFile();
                plugin.loadLanguageFiles();
                config.load();
                plugin.loadWebhooksFile();
                plugin.loadMotdFile();
                plugin.getVpnService().reload();
                sender.sendMessage(config.getMessage("reload-success"));
                break;

            case "status":
                sendStatus(sender);
                break;

            case "check":
                if (args.length < 2) {
                    sender.sendMessage(config.formatMessage("commands.check.usage", "{LABEL}", label));
                    return true;
                }
                handleCheck(sender, label, args[1]);
                break;

            case "whitelist":
                handleWhitelist(sender, label, args);
                break;

            case "clearcache":
                if (args.length < 2) {
                    sender.sendMessage(config.formatMessage("commands.clearcache.usage", "{LABEL}", label));
                    return true;
                }
                handleClearCache(sender, args[1]);
                break;

            case "cache":
                handleCacheCommand(sender, label, args);
                break;

            case "testwebhook":
            case "webhook":
                handleWebhookTest(sender, args);
                break;

            case "lang":
            case "language":
                handleLanguage(sender, label, args);
                break;

            default:
                sendHelp(sender, label);
                break;
        }

        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        PaperConfigManager config = plugin.getConfigManager();
        sender.sendMessage("");
        sender.sendMessage(config.getMessage("commands.help.header"));
        sender.sendMessage(config.formatMessage("commands.help.reload", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.status", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.check", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.clearcache", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.cache-info", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.whitelist", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.webhook", "{LABEL}", label));
        sender.sendMessage(config.formatMessage("commands.help.lang", "{LABEL}", label));
        sender.sendMessage(config.getMessage("commands.help.footer"));
        sender.sendMessage("");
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
        return plugin.getConfigManager().getMessage(value ? "state.enabled" : "state.disabled");
    }

    /** Localized "yes"/"no" word. */
    private String yesNo(boolean value) {
        return plugin.getConfigManager().getMessage(value ? "state.yes" : "state.no");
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
        sender.sendMessage(config.getMessage("commands.status.header"));
        sender.sendMessage(config.formatMessage("commands.status.version",
                "{VERSION}", plugin.getDescription().getVersion() + " (" + plugin.getPlatformLabel() + ")"));
        sender.sendMessage(config.formatMessage("commands.status.language",
                "{LANGUAGE}", LanguageCatalog.displayName(language) + " (" + language + ")"));
        sender.sendMessage(config.formatMessage("commands.status.storage",
                "{STORAGE}", vpnService.getStorageLabel()));
        sender.sendMessage(config.formatMessage("commands.status.cache",
                "{CACHE_SIZE}", String.valueOf(vpnService.getCacheSize()),
                "{TTL}", String.valueOf(config.getCacheHours())));
        sender.sendMessage(config.formatMessage("commands.status.checks",
                "{TOTAL_CHECKS}", String.valueOf(vpnService.getTotalChecks())));
        sender.sendMessage(config.formatMessage("commands.status.blocks",
                "{TOTAL_BLOCKS}", String.valueOf(vpnService.getTotalBlocks())));
        sender.sendMessage(config.formatMessage("commands.status.whitelist",
                "{WHITELIST_COUNT}", String.valueOf(config.getWhitelist().size())));
        sender.sendMessage(config.formatMessage("commands.status.webhooks",
                "{WEBHOOKS_STATUS}", onOff(config.isWebhooksEnabled())));
        sender.sendMessage(config.formatMessage("commands.status.notify",
                "{NOTIFY_STATUS}", yesNo(config.isNotifyStaff())));
        sender.sendMessage(config.formatMessage("commands.status.datacenter",
                "{DATACENTER_STATUS}", yesNo(config.isBlockDatacenter())));
        sender.sendMessage(config.formatMessage("commands.status.risk",
                "{RISK}", config.getBlockRisk() > 0
                        ? String.valueOf(config.getBlockRisk())
                        : config.getMessage("state.disabled")));
        sender.sendMessage(config.formatMessage("commands.status.api-key",
                "{API_STATUS}", config.getMessage(hasKey ? "state.configured" : "state.missing")));
        sender.sendMessage(config.formatMessage("commands.status.cache-hits",
                "{CACHE_HITS}", String.valueOf(vpnService.getCacheHits())));
        long apiErrors = vpnService.getApiErrors();
        sender.sendMessage(config.formatMessage("commands.status.api-errors",
                "{API_ERRORS}", (apiErrors > 0 ? "&c" : "&a") + apiErrors));
        sender.sendMessage(config.formatMessage("commands.status.last-api-status",
                "{LAST_API_STATUS}", String.valueOf(vpnService.getLastApiStatus())));
        sender.sendMessage(config.formatMessage("commands.status.fail-mode",
                "{FAIL_MODE}", config.getMessage(config.isFailClosed() ? "state.fail-closed" : "state.fail-open")));
        sender.sendMessage(config.formatMessage("commands.status.in-flight",
                "{IN_FLIGHT}", String.valueOf(vpnService.getInFlightCount())));
        sender.sendMessage(config.getMessage("commands.status.footer"));
        sender.sendMessage("");
    }

    private void handleCheck(CommandSender sender, String label, String target) {
        PaperConfigManager config = plugin.getConfigManager();
        String ip = resolveIp(target);
        if (!IpValidator.isValid(ip)) {
            sender.sendMessage(config.getMessage("commands.check.invalid-ip"));
            return;
        }
        sender.sendMessage(config.formatMessage("commands.check.checking", "{IP}", ip));

        PaperScheduler scheduler = plugin.getTaskScheduler();
        scheduler.async(() -> {
            VPNResult result = plugin.getVpnService().check(ip);

            reply(sender, () -> {
                String status = config.getMessage(result.isVpn()
                        ? "commands.check.status-vpn"
                        : "commands.check.status-clean");

                sender.sendMessage("");
                sender.sendMessage(config.getMessage("commands.check.header"));
                sender.sendMessage(config.formatMessage("commands.check.line-ip", "{IP}", ip));
                sender.sendMessage(config.formatMessage("commands.check.line-status", "{STATUS}", status));
                sender.sendMessage(config.formatMessage("commands.check.line-country",
                        "{COUNTRY}", result.getCountry()));
                sender.sendMessage(config.formatMessage("commands.check.line-asn", "{ASN}", result.getAsn()));
                sender.sendMessage(config.getMessage("commands.check.footer"));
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
            sender.sendMessage(config.formatMessage("commands.whitelist.usage", "{LABEL}", label));
            return;
        }

        if (args[1].equalsIgnoreCase("asn")) {
            handleWhitelistAsn(sender, label, args);
            return;
        }

        switch (args[1].toLowerCase()) {
            case "list":
                List<String> list = config.getWhitelist();
                sender.sendMessage("");
                sender.sendMessage(config.formatMessage("commands.whitelist.list-header",
                        "{COUNT}", String.valueOf(list.size())));
                if (list.isEmpty()) {
                    sender.sendMessage(config.getMessage("commands.whitelist.list-empty"));
                } else {
                    for (String entry : list) {
                        sender.sendMessage(config.formatMessage("commands.whitelist.list-entry",
                                "{ENTRY}", entry));
                    }
                }
                sender.sendMessage("");
                break;

            case "add":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("commands.whitelist.usage", "{LABEL}", label));
                    return;
                }
                sender.sendMessage(config.formatMessage(
                        config.addToWhitelist(args[2]).messageKey(),
                        "{ENTRY}", args[2]));
                break;

            case "remove":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("commands.whitelist.usage", "{LABEL}", label));
                    return;
                }
                sender.sendMessage(config.formatMessage(
                        config.removeFromWhitelist(args[2])
                                ? "commands.whitelist.removed"
                                : "commands.whitelist.not-found",
                        "{ENTRY}", args[2]));
                break;

            default:
                sender.sendMessage(config.formatMessage("commands.whitelist.usage", "{LABEL}", label));
                break;
        }
    }

    private void handleWhitelistAsn(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();
        if (args.length < 3) {
            sender.sendMessage(config.formatMessage("commands.whitelist.asn-usage", "{LABEL}", label));
            return;
        }
        switch (args[2].toLowerCase()) {
            case "list":
                List<String> list = config.getWhitelistAsn();
                sender.sendMessage("");
                sender.sendMessage(config.formatMessage("commands.whitelist.asn-list-header",
                        "{COUNT}", String.valueOf(list.size())));
                if (list.isEmpty()) {
                    sender.sendMessage(config.getMessage("commands.whitelist.asn-list-empty"));
                } else {
                    for (String asn : list) {
                        sender.sendMessage(config.formatMessage("commands.whitelist.asn-list-entry",
                                "{ENTRY}", asn));
                    }
                }
                sender.sendMessage("");
                break;
            case "add":
                sender.sendMessage(config.formatMessage("commands.whitelist.asn-manual",
                        "{ENTRY}", args.length >= 4 ? args[3] : "asn:AS12345"));
                return;
            case "remove":
                if (args.length < 4) {
                    sender.sendMessage(config.formatMessage("commands.whitelist.asn-usage", "{LABEL}", label));
                    return;
                }
                sender.sendMessage(config.formatMessage(
                        config.removeFromWhitelistAsn(args[3])
                                ? "commands.whitelist.asn-removed"
                                : "commands.whitelist.asn-not-found",
                        "{ENTRY}", args[3]));
                break;
            default:
                sender.sendMessage(config.formatMessage("commands.whitelist.asn-usage", "{LABEL}", label));
                break;
        }
    }

    private void handleClearCache(CommandSender sender, String target) {
        PaperConfigManager config = plugin.getConfigManager();
        if ("all".equalsIgnoreCase(target) || "*".equals(target)) {
            int cleared = plugin.getVpnService().clearAllCache();
            sender.sendMessage(config.formatMessage("commands.clearcache.cleared-all",
                    "{COUNT}", String.valueOf(cleared)));
        } else {
            boolean removed = plugin.getVpnService().removeCache(target);
            sender.sendMessage(config.formatMessage(
                    removed ? "commands.clearcache.cleared-single" : "commands.clearcache.not-found",
                    "{IP}", target));
        }
    }

    private void handleCacheCommand(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();
        if (args.length < 2) {
            sender.sendMessage(config.formatMessage("commands.cache.usage", "{LABEL}", label));
            return;
        }

        switch (args[1].toLowerCase()) {
            case "clear":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("commands.cache.usage", "{LABEL}", label));
                    return;
                }
                handleClearCache(sender, args[2]);
                break;

            case "info":
                if (args.length < 3) {
                    sender.sendMessage(config.formatMessage("commands.cache.usage", "{LABEL}", label));
                    return;
                }
                String ip = resolveIp(args[2].trim());
                CacheEntry entry = plugin.getVpnService().getCacheEntry(ip);
                if (entry == null) {
                    sender.sendMessage(config.formatMessage("commands.clearcache.not-found", "{IP}", ip));
                    return;
                }
                long ageMinutes = (System.currentTimeMillis() - entry.getTime()) / 60000L;
                long totalTtlMinutes = plugin.getConfigManager().getCacheHours() * 60L;
                long remainingMinutes = Math.max(0, totalTtlMinutes - ageMinutes);

                String status = config.getMessage(entry.isVpn()
                        ? "commands.cache.status-vpn"
                        : "commands.cache.status-clean");

                sender.sendMessage("");
                sender.sendMessage(config.getMessage("commands.cache.info-header"));
                sender.sendMessage(config.formatMessage("commands.cache.info-status", "{STATUS}", status));
                sender.sendMessage(config.formatMessage("commands.cache.info-asn", "{ASN}", entry.getAsn()));
                sender.sendMessage(config.formatMessage("commands.cache.info-country",
                        "{COUNTRY}", entry.getCountry()));
                sender.sendMessage(config.formatMessage("commands.cache.info-time",
                        "{MINUTES}", String.valueOf(ageMinutes),
                        "{REMAINING}", String.valueOf(remainingMinutes)));
                sender.sendMessage(config.getMessage("commands.cache.info-footer"));
                sender.sendMessage("");
                break;

            default:
                sender.sendMessage(config.formatMessage("commands.cache.usage", "{LABEL}", label));
                break;
        }
    }

    private void handleWebhookTest(CommandSender sender, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();

        if (!config.isWebhooksEnabled()) {
            sender.sendMessage(config.getMessage("commands.webhook.disabled"));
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

        String playerName = sender.getName();
        sender.sendMessage(config.formatMessage("commands.webhook.sending", "{EVENT}", targetEvent));

        final String eventName = targetEvent;
        PaperDiscordWebhook.send(eventName, playerName, "127.0.0.1", "AS15169 Google LLC", "Poland")
                .thenAccept(success -> reply(sender, () -> sender.sendMessage(config.formatMessage(
                        success ? "commands.webhook.success" : "commands.webhook.failed",
                        "{EVENT}", eventName))));
    }

    private void handleLanguage(CommandSender sender, String label, String[] args) {
        PaperConfigManager config = plugin.getConfigManager();

        if (args.length < 2) {
            String current = plugin.getLanguage();
            sender.sendMessage("");
            sender.sendMessage(config.getMessage("commands.lang.list-header"));
            for (String code : LanguageCatalog.codes()) {
                sender.sendMessage(config.formatMessage(
                        code.equals(current) ? "commands.lang.list-entry-selected" : "commands.lang.list-entry",
                        "{LANGUAGE}", LanguageCatalog.displayName(code),
                        "{CODE}", code));
            }
            sender.sendMessage(config.formatMessage("commands.lang.usage", "{LABEL}", label));
            sender.sendMessage(config.getMessage("commands.lang.list-footer"));
            sender.sendMessage("");
            return;
        }

        String requested = args[1];
        String code = LanguageCatalog.resolve(requested);
        if (code == null) {
            sender.sendMessage(config.formatMessage("commands.lang.invalid",
                    "{INPUT}", requested,
                    "{CODES}", String.join(", ", LanguageCatalog.codes())));
            return;
        }
        if (code.equals(plugin.getLanguage())) {
            sender.sendMessage(config.formatMessage("commands.lang.current",
                    "{LANGUAGE}", LanguageCatalog.displayName(code),
                    "{CODE}", code));
            return;
        }
        if (plugin.setLanguage(code)) {
            sender.sendMessage(plugin.getConfigManager().formatMessage("commands.lang.changed",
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
                    Arrays.asList("reload", "status", "check", "whitelist", "clearcache", "cache",
                            "testwebhook", "webhook", "lang"),
                    completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("lang")) {
            StringUtil.copyPartialMatches(args[1], LanguageCatalog.codes(), completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            List<String> options = new ArrayList<>();
            for (org.bukkit.entity.Player p : plugin.getServer().getOnlinePlayers()) {
                options.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[1], options, completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("clearcache")) {
            List<String> options = new ArrayList<>();
            options.add("all");
            options.addAll(plugin.getVpnService().getCachedIps());
            StringUtil.copyPartialMatches(args[1], options, completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("cache")) {
            StringUtil.copyPartialMatches(args[1], Arrays.asList("clear", "info"), completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("clear")) {
            List<String> options = new ArrayList<>();
            options.add("all");
            options.addAll(plugin.getVpnService().getCachedIps());
            StringUtil.copyPartialMatches(args[2], options, completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cache") && args[1].equalsIgnoreCase("info")) {
            List<String> options = new ArrayList<>(plugin.getVpnService().getCachedIps());
            for (org.bukkit.entity.Player p : plugin.getServer().getOnlinePlayers()) {
                options.add(p.getName());
            }
            StringUtil.copyPartialMatches(args[2], options, completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("webhook")) {
            StringUtil.copyPartialMatches(args[1],
                    Arrays.asList("test", "vpn-block", "vpn-allow"), completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("testwebhook")) {
            StringUtil.copyPartialMatches(args[1],
                    Arrays.asList("test", "vpn-block", "vpn-allow"), completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("webhook") && args[1].equalsIgnoreCase("test")) {
            StringUtil.copyPartialMatches(args[2],
                    Arrays.asList("test", "vpn-block", "vpn-allow"), completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("whitelist")) {
            StringUtil.copyPartialMatches(args[1],
                    Arrays.asList("list", "add", "remove", "asn"), completions);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("asn")) {
            StringUtil.copyPartialMatches(args[2],
                    Arrays.asList("list", "remove"), completions);
        } else if (args.length == 4 && args[0].equalsIgnoreCase("whitelist") && args[1].equalsIgnoreCase("asn")
                && args[2].equalsIgnoreCase("remove")) {
            StringUtil.copyPartialMatches(args[3],
                    plugin.getConfigManager().getWhitelistAsn(), completions);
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
