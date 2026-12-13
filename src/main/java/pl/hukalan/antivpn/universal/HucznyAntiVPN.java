package pl.hukalan.antivpn.universal;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.lang.LanguageConfigUpdater;
import pl.hukalan.antivpn.universal.paper.PaperCommandHandler;
import pl.hukalan.antivpn.universal.paper.PaperConfigManager;
import pl.hukalan.antivpn.universal.paper.PaperConnectionListener;
import pl.hukalan.antivpn.universal.paper.PaperScheduler;
import pl.hukalan.antivpn.universal.paper.PaperServerPingListener;
import pl.hukalan.antivpn.universal.paper.PaperVPNService;

public class HucznyAntiVPN extends JavaPlugin {

    /** bStats service id, see https://bstats.org/what-is-my-plugin-id */
    private static final int BSTATS_PLUGIN_ID = 35901;

    private static HucznyAntiVPN instance;
    private PaperScheduler scheduler;
    private PaperConfigManager configManager;
    private PaperVPNService vpnService;
    private FileConfiguration whitelistConfig;
    private FileConfiguration databaseConfig;
    private FileConfiguration languageConfig;
    private FileConfiguration fallbackLanguageConfig;
    private FileConfiguration webhooks;
    private FileConfiguration motdConfig;
    private String language = LanguageCatalog.DEFAULT;

    @Override
    public void onEnable() {
        instance = this;
        scheduler = new PaperScheduler(this);

        migrateLegacyFolder();
        saveDefaultConfig();
        loadDatabaseFile();
        loadWhitelistFile();
        loadLanguageFiles();
        loadWebhooksFile();
        loadMotdFile();

        configManager = new PaperConfigManager(this);
        configManager.load();

        vpnService = new PaperVPNService(this);
        registerMetrics();

        PaperCommandHandler commandHandler = new PaperCommandHandler(this);
        if (getCommand("antivpn") != null) {
            getCommand("antivpn").setExecutor(commandHandler);
            getCommand("antivpn").setTabCompleter(commandHandler);
        }

        getServer().getPluginManager().registerEvents(new PaperConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(new PaperServerPingListener(this), this);

        getLogger().info("=======================================");
        getLogger().info(" HucznyAntiVPN (Paper/Folia) v" + getDescription().getVersion());
        getLogger().info(" Storage: " + configManager.getStorageType());
        getLogger().info(" Language: " + language + " (" + LanguageCatalog.displayName(language) + ")");
        getLogger().info(" Platform: " + getPlatformLabel());
        getLogger().info("=======================================");
    }

    @Override
    public void onDisable() {
        if (vpnService != null) {
            getLogger().info("Saving cache and closing the database...");
            vpnService.shutdown();
        }
        getLogger().info("HucznyAntiVPN (Paper/Folia) disabled.");
    }

    /** Renames the folder used by very old builds so upgrades keep their data. */
    private void migrateLegacyFolder() {
        if (getDataFolder().getParentFile() == null) {
            return;
        }
        File oldFolder = new File(getDataFolder().getParentFile(), "Huczny-AntiVPN");
        if (oldFolder.exists() && !getDataFolder().exists()) {
            oldFolder.renameTo(getDataFolder());
        }
    }

    private void registerMetrics() {
        try {
            Metrics metrics = new Metrics(this, BSTATS_PLUGIN_ID);
            // Chart ids have to match the custom charts registered on the bStats website,
            // otherwise the submitted values are silently dropped.
            metrics.addCustomChart(new SimplePie("databaseType", this::getDatabaseType));
            metrics.addCustomChart(new SimplePie("languageUsed", this::getLanguageUsed));
        } catch (Throwable throwable) {
            getLogger().warning("Could not start bStats metrics: " + throwable.getMessage());
        }
    }

    /** Value reported to the bStats {@code databaseType} chart (actual backend, not the config). */
    private String getDatabaseType() {
        PaperVPNService service = getVpnService();
        String storage = service != null
                ? service.getStorageType()
                : (configManager != null ? configManager.getStorageType() : null);
        return "MYSQL".equalsIgnoreCase(storage) ? "MySQL" : "JSON file";
    }

    /** Value reported to the bStats {@code languageUsed} chart. */
    private String getLanguageUsed() {
        return LanguageCatalog.normalizeOrDefault(getLanguage());
    }

    /** Loads {@code database.yml} - the only place the cache storage is configured. */
    public void loadDatabaseFile() {
        File file = new File(getDataFolder(), "database.yml");
        if (!file.exists()) {
            saveResource("database.yml", false);
        }
        databaseConfig = YamlConfiguration.loadConfiguration(file);
    }

    public void loadWhitelistFile() {
        File file = new File(getDataFolder(), "whitelist.yml");
        if (!file.exists()) {
            saveResource("whitelist.yml", false);
        }
        whitelistConfig = YamlConfiguration.loadConfiguration(file);
    }

    /**
     * Ensures the lang folder contains every shipped translation and loads the
     * selected one. Missing keys are resolved against the default language file
     * ({@code lang/en.yml}).
     */
    public void loadLanguageFiles() {
        File langFolder = new File(getDataFolder(), LanguageCatalog.FOLDER);
        if (!langFolder.exists() && !langFolder.mkdirs()) {
            getLogger().warning("Could not create the lang folder: " + langFolder.getAbsolutePath());
        }
        migrateLegacyMessagesFile(langFolder);

        for (String code : LanguageCatalog.codes()) {
            File file = new File(langFolder, LanguageCatalog.fileName(code));
            if (!file.exists()) {
                saveResource(LanguageCatalog.resourcePath(code), false);
            }
        }

        this.language = LanguageCatalog.normalizeOrDefault(configuredLanguage());
        File selected = new File(langFolder, LanguageCatalog.fileName(language));
        File fallback = new File(langFolder, LanguageCatalog.fileName(LanguageCatalog.DEFAULT));
        this.languageConfig = YamlConfiguration.loadConfiguration(selected);
        this.fallbackLanguageConfig = YamlConfiguration.loadConfiguration(fallback);

        if (languageConfig.getKeys(true).isEmpty()) {
            getLogger().warning("Language file " + selected.getName() + " is empty, using "
                    + fallback.getName() + " instead.");
            this.languageConfig = fallbackLanguageConfig;
        }
    }

    /** {@code settings.language} with a fallback for old files that kept it at the root. */
    private String configuredLanguage() {
        String configured = getConfig().getString("settings.language");
        return configured != null ? configured : getConfig().getString("language");
    }

    /** Moves a legacy messages.yml into the lang folder so translations survive. */
    private void migrateLegacyMessagesFile(File langFolder) {
        File legacy = new File(getDataFolder(), "messages.yml");
        if (!legacy.exists()) {
            return;
        }
        String code = LanguageCatalog.normalizeOrDefault(configuredLanguage());
        File target = new File(langFolder, LanguageCatalog.fileName(code));
        try {
            if (!target.exists()) {
                Files.copy(legacy.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                getLogger().info("Copied messages.yml to " + LanguageCatalog.FOLDER + "/" + target.getName() + ".");
            }
            Files.move(legacy.toPath(), new File(getDataFolder(), "messages.yml.old").toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            getLogger().info("messages.yml is no longer used - all texts live in the lang folder now.");
        } catch (IOException e) {
            getLogger().warning("Could not migrate messages.yml: " + e.getMessage());
        }
    }

    public void loadWebhooksFile() {
        File file = new File(getDataFolder(), "webhooks.yml");
        if (!file.exists()) {
            saveResource("webhooks.yml", false);
        }
        webhooks = YamlConfiguration.loadConfiguration(file);
    }

    public void loadMotdFile() {
        File file = new File(getDataFolder(), "motd.yml");
        if (!file.exists()) {
            saveResource("motd.yml", false);
        }
        motdConfig = YamlConfiguration.loadConfiguration(file);
    }

    /**
     * Switches the plugin language, stores the choice in config.yml and reloads
     * every message.
     *
     * @return {@code false} when the language code is not supported
     */
    public boolean setLanguage(String code) {
        String resolved = LanguageCatalog.resolve(code);
        if (resolved == null) {
            return false;
        }
        File configFile = new File(getDataFolder(), "config.yml");
        if (configFile.exists() && !LanguageConfigUpdater.write(configFile.toPath(), resolved)) {
            getLogger().warning("Could not store the language in config.yml.");
        }
        reloadConfig();
        loadLanguageFiles();
        if (configManager != null) {
            configManager.load();
        }
        return true;
    }

    public static HucznyAntiVPN get() {
        return instance;
    }

    public PaperConfigManager getConfigManager() {
        return configManager;
    }

    public PaperVPNService getVpnService() {
        return vpnService;
    }

    /** Scheduler adapter that also works on Folia (regionised threads). */
    public PaperScheduler getTaskScheduler() {
        return scheduler;
    }

    /** Server platform shown in the console and in {@code /antivpn status}. */
    public String getPlatformLabel() {
        return scheduler != null && scheduler.isFolia() ? "Folia" : "Paper/Spigot";
    }

    public FileConfiguration getWhitelistConfig() {
        return whitelistConfig;
    }

    /** {@code database.yml} - storage backend and MySQL credentials. */
    public FileConfiguration getDatabaseConfig() {
        return databaseConfig;
    }

    /** Language file selected in config.yml. */
    public FileConfiguration getLanguageConfig() {
        return languageConfig;
    }

    /** Default (English) language file used for keys missing in the selected one. */
    public FileConfiguration getFallbackLanguageConfig() {
        return fallbackLanguageConfig;
    }

    public String getLanguage() {
        return language;
    }

    public FileConfiguration getWebhooks() {
        return webhooks;
    }

    public FileConfiguration getMotdConfig() {
        return motdConfig;
    }
}
