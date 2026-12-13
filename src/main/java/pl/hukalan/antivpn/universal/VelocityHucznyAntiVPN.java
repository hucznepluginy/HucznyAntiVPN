package pl.hukalan.antivpn.universal;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.bstats.charts.SimplePie;
import org.bstats.velocity.Metrics;
import org.slf4j.Logger;
import pl.hukalan.antivpn.universal.lang.LanguageCatalog;
import pl.hukalan.antivpn.universal.lang.LanguageConfigUpdater;
import pl.hukalan.antivpn.universal.velocity.VelocityCommandHandler;
import pl.hukalan.antivpn.universal.velocity.VelocityConfigManager;
import pl.hukalan.antivpn.universal.velocity.VelocityEventListener;
import pl.hukalan.antivpn.universal.velocity.VelocityVPNService;

@Plugin(
        id = "hucznyantivpn",
        name = "HucznyAntiVPN",
        version = VelocityHucznyAntiVPN.VERSION,
        description = "Anti-VPN / anti-proxy protection powered by proxycheck.io (Paper + Velocity)",
        authors = {"Hukalan"}
)
public class VelocityHucznyAntiVPN {

    /** Plugin version (constant required by the @Plugin annotation). */
    public static final String VERSION = "2.0";

    /** bStats service id, see https://bstats.org/what-is-my-plugin-id */
    private static final int BSTATS_PLUGIN_ID = 35901;

    private static VelocityHucznyAntiVPN instance;

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private final Metrics.Factory metricsFactory;

    private VelocityConfigManager configManager;
    private VelocityVPNService vpnService;
    private Metrics metrics;

    @Inject
    public VelocityHucznyAntiVPN(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory,
                                 Metrics.Factory metricsFactory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.metricsFactory = metricsFactory;
        instance = this;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        if (!Files.exists(dataDirectory)) {
            try {
                Files.createDirectories(dataDirectory);
            } catch (IOException e) {
                logger.error("Could not create the plugin folder!", e);
            }
        }
        saveDefaultResources();

        loadConfigs();

        vpnService = new VelocityVPNService(this);
        registerMetrics();

        server.getEventManager().register(this, new VelocityEventListener(this));

        CommandManager commandManager = server.getCommandManager();
        CommandMeta commandMeta = commandManager.metaBuilder("antivpn")
                .aliases("velocityantivpn", "hucznyantivpn")
                .plugin(this)
                .build();
        commandManager.register(commandMeta, new VelocityCommandHandler(this));

        logger.info("=======================================");
        logger.info(" HucznyAntiVPN (Velocity) v{}", VERSION);
        logger.info(" Storage: {}", configManager.getStorageType());
        logger.info(" Language: {} ({})", getLanguage(), LanguageCatalog.displayName(getLanguage()));
        logger.info(" Running in a Velocity proxy environment!");
        logger.info("=======================================");
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (vpnService != null) {
            logger.info("Saving cache and closing the database...");
            vpnService.shutdown();
        }
        if (metrics != null) {
            metrics.shutdown();
        }
        logger.info("HucznyAntiVPN (Velocity) disabled.");
    }

    public void loadConfigs() {
        if (configManager == null) {
            configManager = new VelocityConfigManager(this, dataDirectory, logger);
        }
        configManager.load();
    }

    private void registerMetrics() {
        if (metricsFactory == null) {
            return;
        }
        try {
            this.metrics = metricsFactory.make(this, BSTATS_PLUGIN_ID);
            metrics.addCustomChart(new SimplePie("databaseType", this::getDatabaseType));
            metrics.addCustomChart(new SimplePie("languageUsed", this::getLanguageUsed));
        } catch (Throwable throwable) {
            logger.warn("Could not start bStats metrics: {}", throwable.getMessage());
        }
    }

    /** Value reported to the bStats {@code databaseType} chart (actual backend, not the config). */
    private String getDatabaseType() {
        VelocityVPNService service = getVpnService();
        String storage = service != null
                ? service.getStorageType()
                : (configManager != null ? configManager.getStorageType() : null);
        return "MYSQL".equalsIgnoreCase(storage) ? "MySQL" : "JSON file";
    }

    /** Value reported to the bStats {@code languageUsed} chart. */
    private String getLanguageUsed() {
        return LanguageCatalog.normalizeOrDefault(getLanguage());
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
        Path configFile = dataDirectory.resolve("config.yml");
        if (!LanguageConfigUpdater.write(configFile, resolved)) {
            logger.warn("Could not store the language in config.yml.");
        }
        loadConfigs();
        return true;
    }

    public String getLanguage() {
        return configManager != null ? configManager.getLanguage() : LanguageCatalog.DEFAULT;
    }

    /** Copies every configuration and language file that is still missing. */
    private void saveDefaultResources() {
        saveDefaultResource("config.yml");
        saveDefaultResource("database.yml");
        saveDefaultResource("whitelist.yml");
        saveDefaultResource("webhooks.yml");
        saveDefaultResource("motd.yml");

        File langFolder = dataDirectory.resolve(LanguageCatalog.FOLDER).toFile();
        if (!langFolder.exists() && !langFolder.mkdirs()) {
            logger.warn("Could not create the lang folder: {}", langFolder.getAbsolutePath());
        }
        migrateLegacyMessagesFile(langFolder);

        for (String code : LanguageCatalog.codes()) {
            saveDefaultResource(LanguageCatalog.resourcePath(code));
        }
    }

    /** Moves a legacy messages.yml into the lang folder so translations survive. */
    private void migrateLegacyMessagesFile(File langFolder) {
        Path legacy = dataDirectory.resolve("messages.yml");
        if (!Files.exists(legacy)) {
            return;
        }
        String code = LanguageCatalog.normalizeOrDefault(
                LanguageConfigUpdater.read(dataDirectory.resolve("config.yml")));
        File target = new File(langFolder, LanguageCatalog.fileName(code));
        try {
            if (!target.exists()) {
                Files.copy(legacy, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                logger.info("Copied messages.yml to {}/{}.", LanguageCatalog.FOLDER, target.getName());
            }
            Files.move(legacy, dataDirectory.resolve("messages.yml.old"), StandardCopyOption.REPLACE_EXISTING);
            logger.info("messages.yml is no longer used - all texts live in the lang folder now.");
        } catch (IOException e) {
            logger.warn("Could not migrate messages.yml: {}", e.getMessage());
        }
    }

    private void saveDefaultResource(String resourcePath) {
        File file = dataDirectory.resolve(resourcePath).toFile();
        if (file.exists()) {
            return;
        }
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                Files.createDirectories(parent.toPath());
            }
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
                if (in != null) {
                    Files.copy(in, file.toPath());
                }
            }
        } catch (IOException e) {
            logger.error("Could not copy the default {}: {}", resourcePath, e.getMessage());
        }
    }

    public static VelocityHucznyAntiVPN get() { return instance; }
    public ProxyServer getServer() { return server; }
    public Logger getLogger() { return logger; }
    public Path getDataDirectory() { return dataDirectory; }
    public VelocityConfigManager getConfigManager() { return configManager; }
    public VelocityVPNService getVpnService() { return vpnService; }
}
