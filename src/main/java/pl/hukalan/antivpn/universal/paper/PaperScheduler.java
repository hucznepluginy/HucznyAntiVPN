package pl.hukalan.antivpn.universal.paper;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import pl.hukalan.antivpn.universal.HucznyAntiVPN;
import pl.hukalan.antivpn.universal.platform.Scheduler;

/**
 * Scheduler adapter for Paper, Spigot and Folia.
 *
 * <p>Folia removed {@code BukkitScheduler} and ticks every world region in
 * parallel, so all work has to go through the regionised schedulers
 * ({@code AsyncScheduler}, {@code GlobalRegionScheduler} and the per-entity
 * scheduler). Those APIs exist on Paper as well, but they are missing on Spigot
 * - they are therefore looked up through reflection, which keeps the same JAR
 * working everywhere (Spigot then falls back to the classic
 * {@code BukkitScheduler}).</p>
 */
public class PaperScheduler implements Scheduler {

    /** Class that only exists on Folia - the same probe bStats uses. */
    private static final String FOLIA_MARKER = "io.papermc.paper.threadedregions.RegionizedServer";
    private static final String ASYNC_SCHEDULER = "io.papermc.paper.threadedregions.scheduler.AsyncScheduler";
    private static final String GLOBAL_SCHEDULER = "io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler";

    private final HucznyAntiVPN plugin;
    private final boolean folia;
    private Object asyncScheduler;
    private Method asyncRunNow;
    private Method asyncRunAtFixedRate;
    private Object globalScheduler;
    private Method globalExecute;

    public PaperScheduler(HucznyAntiVPN plugin) {
        this.plugin = plugin;
        this.folia = classExists(FOLIA_MARKER);
        initRegionSchedulers();
    }

    /** True when the plugin runs on Folia (regionised threads). */
    public boolean isFolia() {
        return folia;
    }

    @Override
    public void async(Runnable task) {
        if (!usesRegionSchedulers()) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
            return;
        }
        try {
            asyncRunNow.invoke(asyncScheduler, plugin, (Consumer<Object>) ignored -> task.run());
        } catch (ReflectiveOperationException | RuntimeException exception) {
            plugin.getLogger().warning("Could not schedule an async task: " + exception.getMessage());
        }
    }

    @Override
    public void repeatAsync(Runnable task, long seconds) {
        long delay = Math.max(1, seconds);
        if (!usesRegionSchedulers()) {
            long ticks = delay * 20L;
            Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, task, ticks, ticks);
            return;
        }
        try {
            asyncRunAtFixedRate.invoke(asyncScheduler, plugin, (Consumer<Object>) ignored -> task.run(),
                    delay, delay, TimeUnit.SECONDS);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            plugin.getLogger().warning("Could not schedule a repeating task: " + exception.getMessage());
        }
    }

    @Override
    public void sync(Runnable task) {
        if (usesRegionSchedulers()) {
            try {
                globalExecute.invoke(globalScheduler, plugin, task);
                return;
            } catch (ReflectiveOperationException | RuntimeException exception) {
                plugin.getLogger().warning("Could not schedule a global region task: " + exception.getMessage());
            }
        }
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    /**
     * Runs the task on the thread that owns the player. On Folia that is the
     * player's own region (the task follows the entity), everywhere else the
     * task simply lands on the main thread.
     */
    public void forPlayer(Player player, Runnable task) {
        if (!folia || player == null || !player.isOnline()) {
            sync(task);
            return;
        }
        // Kept in a separate class so Spigot never has to load the Folia API.
        FoliaEntityTasks.run(plugin, player, task, () -> sync(task));
    }

    private boolean usesRegionSchedulers() {
        return asyncScheduler != null && asyncRunNow != null && asyncRunAtFixedRate != null
                && globalScheduler != null && globalExecute != null;
    }

    /** Resolves the Paper/Folia schedulers; on Spigot they simply do not exist. */
    private void initRegionSchedulers() {
        try {
            Class<?> server = Class.forName("org.bukkit.Server");
            Method getAsyncScheduler = methodOrNull(server, "getAsyncScheduler");
            Method getGlobalRegionScheduler = methodOrNull(server, "getGlobalRegionScheduler");
            if (getAsyncScheduler == null || getGlobalRegionScheduler == null) {
                return;
            }
            Object async = getAsyncScheduler.invoke(Bukkit.getServer());
            Object global = getGlobalRegionScheduler.invoke(Bukkit.getServer());

            Method runNow = methodOrNull(Class.forName(ASYNC_SCHEDULER),
                    "runNow", Plugin.class, Consumer.class);
            Method runAtFixedRate = methodOrNull(Class.forName(ASYNC_SCHEDULER),
                    "runAtFixedRate", Plugin.class, Consumer.class, long.class, long.class, TimeUnit.class);
            Method execute = methodOrNull(Class.forName(GLOBAL_SCHEDULER),
                    "execute", Plugin.class, Runnable.class);
            if (runNow == null || runAtFixedRate == null || execute == null) {
                return;
            }

            this.asyncScheduler = async;
            this.asyncRunNow = runNow;
            this.asyncRunAtFixedRate = runAtFixedRate;
            this.globalScheduler = global;
            this.globalExecute = execute;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            plugin.getLogger().fine("Regionised schedulers unavailable, falling back to BukkitScheduler: "
                    + exception);
        }
    }

    private static Method methodOrNull(Class<?> owner, String name, Class<?>... parameters) {
        try {
            return owner.getMethod(name, parameters);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }
}

