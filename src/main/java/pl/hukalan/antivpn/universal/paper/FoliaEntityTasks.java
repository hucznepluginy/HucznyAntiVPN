package pl.hukalan.antivpn.universal.paper;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Entity scheduling for Folia - the only place that touches the Folia API
 * directly. {@link PaperScheduler} loads this class lazily and only when Folia
 * was detected, so Spigot never resolves {@code Entity#getScheduler()}.
 */
final class FoliaEntityTasks {

    private FoliaEntityTasks() {
    }

    /**
     * Runs the task on the region that currently owns the player.
     *
     * @param fallback task used when the player is retired before the scheduled
     *                 task could run (or when scheduling is rejected)
     */
    static void run(Plugin plugin, Player player, Runnable task, Runnable fallback) {
        ScheduledTask scheduled = player.getScheduler().run(plugin, ignored -> task.run(), fallback);
        if (scheduled == null) {
            fallback.run();
        }
    }
}
