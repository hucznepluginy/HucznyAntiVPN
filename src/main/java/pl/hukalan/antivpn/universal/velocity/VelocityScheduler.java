package pl.hukalan.antivpn.universal.velocity;

import java.util.concurrent.TimeUnit;
import pl.hukalan.antivpn.universal.VelocityHucznyAntiVPN;
import pl.hukalan.antivpn.universal.platform.Scheduler;

public class VelocityScheduler implements Scheduler {

    private final VelocityHucznyAntiVPN plugin;

    public VelocityScheduler(VelocityHucznyAntiVPN plugin) {
        this.plugin = plugin;
    }

    @Override
    public void async(Runnable task) {
        plugin.getServer().getScheduler().buildTask(plugin, task).schedule();
    }

    @Override
    public void repeatAsync(Runnable task, long seconds) {
        plugin.getServer().getScheduler().buildTask(plugin, task)
                .repeat(Math.max(1, seconds), TimeUnit.SECONDS)
                .schedule();
    }

    @Override
    public void sync(Runnable task) {
        plugin.getServer().getScheduler().buildTask(plugin, task).schedule();
    }
}
