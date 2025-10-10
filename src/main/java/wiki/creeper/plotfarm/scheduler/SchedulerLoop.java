package wiki.creeper.plotfarm.scheduler;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import wiki.creeper.plotfarm.service.PlotService;

public final class SchedulerLoop {

    private final JavaPlugin plugin;
    private final PlotService plotService;
    private final SchedulerClock clock;
    private final String serverId;
    private final Logger logger;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private int taskId = -1;

    public SchedulerLoop(JavaPlugin plugin, PlotService plotService, SchedulerClock clock, String serverId, Logger logger) {
        this.plugin = plugin;
        this.plotService = plotService;
        this.clock = clock;
        this.serverId = serverId;
        this.logger = logger;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        taskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, () -> {
            long now = clock.currentTimeMillis();
            try {
                plotService.processDuePlots(now, serverId);
                plotService.processEnvironmentQueue();
            } catch (Exception exception) {
                logger.log(Level.SEVERE, "Plot payout loop failed", exception);
            }
        }, 20L, 20L);
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        if (taskId != -1) {
            Bukkit.getScheduler().cancelTask(taskId);
            taskId = -1;
        }
    }
}
