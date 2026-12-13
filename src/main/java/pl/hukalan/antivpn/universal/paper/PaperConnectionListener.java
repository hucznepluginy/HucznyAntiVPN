package pl.hukalan.antivpn.universal.paper;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import pl.hukalan.antivpn.universal.HucznyAntiVPN;
import pl.hukalan.antivpn.universal.check.VPNResult;

public class PaperConnectionListener implements Listener {

    private final HucznyAntiVPN plugin;
    private final Map<UUID, PendingCheck> pendingChecks = new ConcurrentHashMap<>();

    public PaperConnectionListener(HucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        long now = System.currentTimeMillis();
        pendingChecks.entrySet().removeIf(e -> (now - e.getValue().timestamp) > 30000);

        String ip = event.getAddress().getHostAddress();
        String name = event.getName();
        UUID uuid = event.getUniqueId();
        PaperVPNService vpnService = plugin.getVpnService();
        PaperConfigManager config = plugin.getConfigManager();

        if (vpnService.isWhitelisted(ip, name)) {
            return;
        }

        VPNResult result = vpnService.resolve(ip, name);

        if (result.isDenied() || (result.isUnknown() && config.isFailClosed())) {
            pendingChecks.put(uuid, new PendingCheck(ip, name, result));
        } else {
            PaperDiscordWebhook.send("vpn-allow", name, ip, result.getAsn(), result.getCountry());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onLogin(PlayerLoginEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PendingCheck pending = pendingChecks.remove(uuid);
        if (pending == null) {
            return;
        }

        if (event.getPlayer().hasPermission("antivpn.bypass")) {
            plugin.getLogger().info("Player " + pending.name + " has the bypass permission — allowed.");
            return;
        }

        PaperConfigManager config = plugin.getConfigManager();
        String kickMsg = pending.result.isDenied()
                ? config.formatKickMessage(pending.ip, pending.result.getCountry(), pending.result.getAsn())
                : config.formatKickMessageUnverified(pending.ip);
        event.disallow(PlayerLoginEvent.Result.KICK_OTHER, kickMsg);

        if (config.isNotifyStaff()) {
            String notifyMsg = config.formatStaffNotifyMessage(
                    pending.name, pending.ip, pending.result.getCountry(), pending.result.getAsn());
            PaperScheduler scheduler = plugin.getTaskScheduler();
            for (Player staff : Bukkit.getOnlinePlayers()) {
                if (staff.hasPermission("antivpn.notify")) {
                    scheduler.forPlayer(staff, () -> staff.sendMessage(notifyMsg));
                }
            }
        }

        PaperDiscordWebhook.send("vpn-block", pending.name, pending.ip,
                pending.result.getAsn(), pending.result.getCountry());
    }

    private static class PendingCheck {
        final String ip;
        final String name;
        final VPNResult result;
        final long timestamp;

        PendingCheck(String ip, String name, VPNResult result) {
            this.ip = ip;
            this.name = name;
            this.result = result;
            this.timestamp = System.currentTimeMillis();
        }
    }
}
