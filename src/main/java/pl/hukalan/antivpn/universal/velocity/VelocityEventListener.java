package pl.hukalan.antivpn.universal.velocity;

import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.ServerPing;
import com.velocitypowered.api.util.Favicon;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import pl.hukalan.antivpn.universal.VelocityHucznyAntiVPN;
import pl.hukalan.antivpn.universal.check.VPNResult;
import pl.hukalan.antivpn.universal.motd.MotdFormatter;

public class VelocityEventListener {

    private final VelocityHucznyAntiVPN plugin;

    private volatile Favicon favicon;
    private volatile boolean faviconLoaded;

    public VelocityEventListener(VelocityHucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    @Subscribe
    public EventTask onPreLogin(PreLoginEvent event) {
        return EventTask.async(() -> {
            String ip = event.getConnection().getRemoteAddress().getAddress().getHostAddress();
            String name = event.getUsername();
            VelocityVPNService vpnService = plugin.getVpnService();
            VelocityConfigManager config = plugin.getConfigManager();

            if (vpnService.isWhitelisted(ip, name)) {
                return;
            }

            try {
                VPNResult result = vpnService.resolve(ip, name);

                if (result.isDenied() || (result.isUnknown() && config.isFailClosed())) {
                    Component kickComp = result.isDenied()
                            ? config.formatKickComponent(ip, result.getCountry(), result.getAsn())
                            : config.formatKickComponentUnverified(ip);
                    event.setResult(PreLoginEvent.PreLoginComponentResult.denied(kickComp));

                    if (config.isNotifyStaff()) {
                        Component notifyComp = config.formatStaffNotifyComponent(name, ip, result.getCountry(), result.getAsn());
                        for (Player staff : plugin.getServer().getAllPlayers()) {
                            if (staff.hasPermission("antivpn.notify")) {
                                staff.sendMessage(notifyComp);
                            }
                        }
                    }

                    VelocityDiscordWebhook.send("vpn-block", name, ip, result.getAsn(), result.getCountry());
                } else {
                    VelocityDiscordWebhook.send("vpn-allow", name, ip, result.getAsn(), result.getCountry());
                }
            } catch (Exception e) {
                plugin.getLogger().warn("Error while checking player " + name + " (" + ip + "): " + e.getMessage());
            }
        });
    }

    @Subscribe
    public void onProxyPing(ProxyPingEvent event) {
        Map<String, Object> motdMap = plugin.getConfigManager().getMotdMap();
        if (motdMap == null || Boolean.FALSE.equals(motdMap.get("enabled"))) {
            return;
        }

        String ip = event.getConnection().getRemoteAddress().getAddress().getHostAddress();
        VelocityVPNService vpnService = plugin.getVpnService();

        if (vpnService.isWhitelisted(ip, null)) {
            return;
        }

        VPNResult result = vpnService.getFromCache(ip);
        if (result == null || !result.isVpn()) {
            return;
        }

        ServerPing.Builder builder = event.getPing().asBuilder();

        String line1 = nestedString(motdMap, "description.line-1", "&c✘ &f&lYOUR NETWORK &c✘");
        String line2 = nestedString(motdMap, "description.line-2",
                "&cOUR SYSTEM DETECTED A VPN CONNECTION.");
        builder.description(LegacyComponentSerializer.legacySection()
                .deserialize(MotdFormatter.render(line1, line2)));

        applyPlayers(builder, motdMap);
        applyVersion(builder, motdMap);
        applyHover(builder, motdMap);
        applyFavicon(builder, motdMap);
        event.setPing(builder.build());
    }

    /** Player count / sample list controlled by the {@code players} section. */
    private void applyPlayers(ServerPing.Builder builder, Map<String, Object> motdMap) {
        if (!flag(motdMap, "players.enabled", true)) {
            builder.clearSamplePlayers();
            builder.nullPlayers();
            return;
        }
        int online = number(motdMap, "players.online", -1);
        if (online >= 0) {
            builder.onlinePlayers(online);
        }
        int max = number(motdMap, "players.max", -1);
        if (max > 0) {
            builder.maximumPlayers(max);
        }
    }

    private void applyVersion(ServerPing.Builder builder, Map<String, Object> motdMap) {
        if (!flag(motdMap, "version-name.enabled", false)) {
            return;
        }
        String text = nestedString(motdMap, "version-name.text", "");
        if (text.isEmpty()) {
            return;
        }
        int protocol = number(motdMap, "version-name.custom-protocol", -1);
        builder.version(new ServerPing.Version(protocol > 0 ? protocol : -1,
                MotdFormatter.colorize(text)));
    }

    /** Hover text of the player counter; only Velocity can show custom text there. */
    private void applyHover(ServerPing.Builder builder, Map<String, Object> motdMap) {
        String type = nestedString(motdMap, "hover.type", "VANILLA");
        if ("HIDE".equalsIgnoreCase(type)) {
            builder.clearSamplePlayers();
        } else if ("CUSTOM".equalsIgnoreCase(type)) {
            String text = nestedString(motdMap, "hover.text", "");
            if (text.isEmpty()) {
                return;
            }
            List<ServerPing.SamplePlayer> sample = new ArrayList<>();
            sample.add(new ServerPing.SamplePlayer(MotdFormatter.colorize(text), new UUID(0, 0)));
            builder.clearSamplePlayers();
            builder.samplePlayers(sample.toArray(new ServerPing.SamplePlayer[0]));
        }
    }

    /** Uses an icon from {@code plugins/HucznyAntiVPN/favicon} when configured. */
    private void applyFavicon(ServerPing.Builder builder, Map<String, Object> motdMap) {
        if (!flag(motdMap, "favicon.enabled", false)) {
            return;
        }
        Favicon icon = loadFavicon(motdMap);
        if (icon != null) {
            builder.favicon(icon);
        }
    }

    private synchronized Favicon loadFavicon(Map<String, Object> motdMap) {
        if (faviconLoaded) {
            return favicon;
        }
        faviconLoaded = true;
        Path folder = plugin.getDataDirectory().resolve("favicon");
        List<Path> files;
        try {
            Files.createDirectories(folder);
            try (Stream<Path> stream = Files.list(folder)) {
                files = stream
                        .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".png"))
                        .sorted()
                        .collect(Collectors.toList());
            }
        } catch (IOException e) {
            plugin.getLogger().info("motd.yml: favicon.enabled is true, but " + folder
                    + " does not exist - keeping the proxy icon.");
            return null;
        }
        if (files.isEmpty()) {
            plugin.getLogger().info("motd.yml: favicon.enabled is true, but " + folder
                    + " contains no PNG file - keeping the proxy icon.");
            return null;
        }
        Path chosen = "RANDOM".equalsIgnoreCase(nestedString(motdMap, "favicon.type", "SINGLE"))
                ? files.get(ThreadLocalRandom.current().nextInt(files.size()))
                : files.get(0);
        try {
            favicon = Favicon.create(chosen);
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().warn("Could not read the MOTD icon " + chosen.getFileName()
                    + " (it has to be a 64x64 PNG): " + e.getMessage());
        }
        return favicon;
    }

    private static boolean flag(Map<String, Object> map, String path, boolean def) {
        Object value = getNested(map, path);
        return value instanceof Boolean ? (Boolean) value : def;
    }

    private static int number(Map<String, Object> map, String path, int def) {
        Object value = getNested(map, path);
        return value instanceof Number ? ((Number) value).intValue() : def;
    }

    private static String nestedString(Map<String, Object> map, String path, String def) {
        Object value = getNested(map, path);
        return value != null ? value.toString() : def;
    }

    private static Object getNested(Map<String, Object> map, String path) {
        if (map == null) {
            return null;
        }
        Object current = map;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?>)) {
                return null;
            }
            current = ((Map<?, ?>) current).get(part);
            if (current == null) {
                return null;
            }
        }
        return current;
    }
}
