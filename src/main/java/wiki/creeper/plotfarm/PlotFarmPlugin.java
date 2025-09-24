package wiki.creeper.plotfarm;

import java.util.Objects;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import wiki.creeper.plotfarm.api.PlotFarmAPI;
import wiki.creeper.plotfarm.command.PlotFarmCommand;
import wiki.creeper.plotfarm.config.DatabaseSettings;
import wiki.creeper.plotfarm.config.PlotFarmConfiguration;
import wiki.creeper.plotfarm.config.RedisSettings;
import wiki.creeper.plotfarm.gui.PlotGuiListener;
import wiki.creeper.plotfarm.gui.PlotGuiManager;
import wiki.creeper.plotfarm.listener.IslandEventListener;
import wiki.creeper.plotfarm.listener.EnvironmentChangeListener;
import wiki.creeper.plotfarm.listener.PlotListeners;
import wiki.creeper.plotfarm.listener.FarmWorldProtectionListener;
import wiki.creeper.plotfarm.listener.FarmWorldMovementListener;
import wiki.creeper.plotfarm.listener.PlotSessionListener;
import wiki.creeper.plotfarm.message.PlotMessages;
import wiki.creeper.plotfarm.scheduler.SchedulerClock;
import wiki.creeper.plotfarm.scheduler.SchedulerLoop;
import wiki.creeper.plotfarm.scheduler.SystemSchedulerClock;
import wiki.creeper.plotfarm.scan.PlotScanner;
import wiki.creeper.plotfarm.service.PlotService;
import wiki.creeper.plotfarm.storage.DatabaseManager;
import wiki.creeper.plotfarm.storage.RedisLockManager;
import wiki.creeper.plotfarm.storage.RedisManager;
import wiki.creeper.plotfarm.storage.dao.IslandProfileDao;
import wiki.creeper.plotfarm.storage.dao.MySqlIslandProfileDao;
import wiki.creeper.plotfarm.storage.dao.MySqlPayoutDao;
import wiki.creeper.plotfarm.storage.dao.MySqlPlotDao;
import wiki.creeper.plotfarm.storage.dao.MySqlScanSnapshotDao;
import wiki.creeper.plotfarm.storage.dao.PayoutDao;
import wiki.creeper.plotfarm.storage.dao.PlotDao;
import wiki.creeper.plotfarm.storage.dao.ScanSnapshotDao;
import wiki.creeper.plotfarm.storage.cache.RedisPlotCache;
import wiki.creeper.plotfarm.util.EconomyBridge;
import wiki.creeper.plotfarm.util.PlotKeys;
import wiki.creeper.plotfarm.world.PlotWorldManager;

public final class PlotFarmPlugin extends JavaPlugin {

    private DatabaseManager databaseManager;
    private RedisManager redisManager;
    private SchedulerLoop schedulerLoop;
    private PlotService plotService;
    private PlotMessages messages;
    private PlotGuiManager guiManager;
    private EconomyBridge economyBridge;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        PlotKeys.init(this);
        messages = new PlotMessages(this);
        economyBridge = new EconomyBridge(getLogger());
        economyBridge.hook(this);
        if (Bukkit.getPluginManager().getPlugin("SuperiorSkyblock2") == null) {
            getLogger().severe("SuperiorSkyblock2 플러그인이 필요합니다.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        try {
            final PlotFarmConfiguration configuration = PlotFarmConfiguration.fromConfig(getConfig());
            final DatabaseSettings databaseSettings = DatabaseSettings.fromConfig(getConfig());
            final RedisSettings redisSettings = RedisSettings.fromConfig(getConfig());

            databaseManager = new DatabaseManager(databaseSettings, getLogger());
            databaseManager.initialize();

            redisManager = new RedisManager(redisSettings, getLogger());
            redisManager.initialize();

            RedisLockManager lockManager = new RedisLockManager(redisManager, getLogger());
            RedisPlotCache plotCache = new RedisPlotCache(redisManager, getLogger(), 60);
            PlotDao plotDao = new MySqlPlotDao(databaseManager, getLogger());
            IslandProfileDao islandProfileDao = new MySqlIslandProfileDao(databaseManager, getLogger());
            ScanSnapshotDao scanSnapshotDao = new MySqlScanSnapshotDao(databaseManager, getLogger());
            PayoutDao payoutDao = new MySqlPayoutDao(databaseManager, getLogger());

            PlotScanner plotScanner = new PlotScanner(configuration);
            PlotWorldManager worldManager = new PlotWorldManager(this, plotDao, configuration.farmWorld(), getLogger());
            worldManager.initialize();
            SchedulerClock clock = new SystemSchedulerClock();

            plotService = new PlotService(configuration, plotDao, islandProfileDao, scanSnapshotDao, payoutDao, lockManager, plotScanner, worldManager, clock, getLogger(), messages, economyBridge, plotCache);
            PlotFarmAPI.initialize(this, plotService);
            schedulerLoop = new SchedulerLoop(this, plotService, clock, configuration.server().id(), getLogger());
            schedulerLoop.start();

            guiManager = new PlotGuiManager(this, configuration, messages, plotService);

            getServer().getPluginManager().registerEvents(new PlotListeners(this, plotService, configuration, messages, guiManager), this);
            getServer().getPluginManager().registerEvents(new PlotGuiListener(guiManager), this);
            getServer().getPluginManager().registerEvents(new IslandEventListener(plotService), this);
            getServer().getPluginManager().registerEvents(new EnvironmentChangeListener(plotService), this);
            getServer().getPluginManager().registerEvents(new FarmWorldProtectionListener(plotService, messages, configuration), this);
            getServer().getPluginManager().registerEvents(new FarmWorldMovementListener(plotService, configuration), this);
            getServer().getPluginManager().registerEvents(new PlotSessionListener(plotService, configuration, this), this);

            PlotFarmCommand commandHandler = new PlotFarmCommand(plotService, configuration, guiManager, messages);
            Objects.requireNonNull(getCommand("pf"), "pf command missing in plugin.yml")
                    .setExecutor(commandHandler);
            Objects.requireNonNull(getCommand("pf"))
                    .setTabCompleter(commandHandler);
        } catch (Exception exception) {
            getLogger().log(Level.SEVERE, "Failed to enable PlotFarm", exception);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (schedulerLoop != null) {
            schedulerLoop.stop();
        }
        if (redisManager != null) {
            redisManager.close();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        PlotFarmAPI.shutdown();
    }
}
