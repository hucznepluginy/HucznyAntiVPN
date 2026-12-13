package pl.hukalan.antivpn.universal.paper;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerListPingEvent;
import org.bukkit.util.CachedServerIcon;
import pl.hukalan.antivpn.universal.HucznyAntiVPN;
import pl.hukalan.antivpn.universal.check.VPNResult;
import pl.hukalan.antivpn.universal.motd.MotdFormatter;

public class PaperServerPingListener implements Listener {

    private final HucznyAntiVPN plugin;

    private volatile boolean paperResolved = false;
    private volatile Method setVersionMethod;
    private volatile Method setProtocolMethod;
    private volatile Method getPlayerSampleMethod;

    private volatile CachedServerIcon favicon;
    private volatile boolean faviconLoaded;
    private volatile boolean faviconUnsupported;

    public PaperServerPingListener(HucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onServerPing(ServerListPingEvent event) {
        FileConfiguration motdConfig = plugin.getMotdConfig();
        if (motdConfig == null || !motdConfig.getBoolean("enabled", true)) {
            return;
        }

        String ip = event.getAddress().getHostAddress();
        PaperVPNService vpnService = plugin.getVpnService();

        if (vpnService.isWhitelisted(ip, null)) {
            return;
        }

        VPNResult result = vpnService.getFromCache(ip);
        if (result == null || !result.isVpn()) {
            return;
        }

        String line1 = motdConfig.getString("description.line-1", "&c✘ &f&lSERVER &c✘");
        String line2 = motdConfig.getString("description.line-2", "&cVPN DETECTED");
        event.setMotd(MotdFormatter.render(line1, line2));

        if (motdConfig.getBoolean("players.enabled", true)) {
            int maxPlayers = motdConfig.getInt("players.max", 0);
            if (maxPlayers > 0) {
                event.setMaxPlayers(maxPlayers);
            }
        } else {
            hidePlayers(event);
        }

        if (motdConfig.getBoolean("version-name.enabled", false)) {
            String versionName = motdConfig.getString("version-name.text", "");
            if (versionName != null && !versionName.isEmpty()) {
                int protocol = motdConfig.getInt("version-name.custom-protocol", -1);
                applyVersion(event, MotdFormatter.colorize(versionName), protocol);
            }
        }

        applyFavicon(event, motdConfig);
    }

    private void hidePlayers(ServerListPingEvent event) {
        try {
            if (!paperResolved) resolvePaperMethods(event.getClass());
            if (getPlayerSampleMethod != null) {
                Object sample = getPlayerSampleMethod.invoke(event);
                if (sample instanceof List<?>) {
                    ((List<?>) sample).clear();
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            Iterator<Player> it = event.iterator();
            while (it.hasNext()) {
                it.next();
                it.remove();
            }
        } catch (UnsupportedOperationException ignored) {
        }
    }

    private void applyVersion(ServerListPingEvent event, String versionName, int customProtocol) {
        try {
            if (!paperResolved) resolvePaperMethods(event.getClass());
            if (setVersionMethod != null) setVersionMethod.invoke(event, versionName);
            if (setProtocolMethod != null) {
                setProtocolMethod.invoke(event, customProtocol > 0 ? customProtocol : -1);
            }
        } catch (Exception ignored) {
        }
    }

    /** Sends the icon from {@code plugins/HucznyAntiVPN/favicon} when configured. */
    private void applyFavicon(ServerListPingEvent event, FileConfiguration motdConfig) {
        if (faviconUnsupported || !motdConfig.getBoolean("favicon.enabled", false)) {
            return;
        }
        CachedServerIcon icon = loadFavicon(motdConfig);
        if (icon == null) {
            return;
        }
        try {
            event.setServerIcon(icon);
        } catch (UnsupportedOperationException | IllegalArgumentException ignored) {
            // Spigot and some forks do not support changing the icon per ping.
        }
    }

    private synchronized CachedServerIcon loadFavicon(FileConfiguration motdConfig) {
        if (faviconLoaded) {
            return favicon;
        }
        faviconLoaded = true;
        File folder = new File(plugin.getDataFolder(), "favicon");
        if (!folder.exists() && !folder.mkdirs()) {
            plugin.getLogger().warning("Could not create the favicon folder: " + folder.getPath());
        }
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
        if (files == null || files.length == 0) {
            plugin.getLogger().info("motd.yml: favicon.enabled is true, but " + folder.getPath()
                    + " contains no PNG file - keeping the server icon from server.properties.");
            return null;
        }
        if ("RANDOM".equalsIgnoreCase(motdConfig.getString("favicon.type", "SINGLE"))) {
            favicon = readIcon(files[(int) (Math.random() * files.length)]);
        } else {
            Arrays.sort(files, Comparator.comparing(File::getName));
            favicon = readIcon(files[0]);
        }
        return favicon;
    }

    private CachedServerIcon readIcon(File file) {
        try {
            return Bukkit.loadServerIcon(file);
        } catch (Exception e) {
            faviconUnsupported = true;
            plugin.getLogger().warning("Could not use the MOTD icon " + file.getName() + ": " + e.getMessage());
            return null;
        }
    }

    private void resolvePaperMethods(Class<?> clazz) {
        try {
            setVersionMethod = clazz.getMethod("setVersion", String.class);
            setProtocolMethod = clazz.getMethod("setProtocolVersion", int.class);
            getPlayerSampleMethod = clazz.getMethod("getPlayerSample");
        } catch (NoSuchMethodException ignored) {
        }
        paperResolved = true;
    }

}
