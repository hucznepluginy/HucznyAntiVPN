package pl.hukalan.antivpn.universal.platform;

import java.util.List;
import java.util.Set;

public interface RuntimeConfig {

    String getApiKey();

    int getApiTimeoutSeconds();

    int getMaxConcurrentChecks();

    boolean isFailClosed();

    long getBackoffSeconds();

    long getCacheHours();

    long getUnknownCacheMinutes();

    boolean isBlockDatacenter();

    List<String> getBlockTypes();

    /**
     * Minimum ProxyCheck risk score (1-100) that blocks a connection on its own.
     * {@code 0} disables the risk rule.
     */
    int getBlockRisk();

    /**
     * ASNs that are always blocked, even when ProxyCheck reports the address as clean.
     * The "AS" prefix is optional and matching is case-insensitive.
     */
    List<String> getBlockAsns();

    List<String> getWhitelistAsn();

    /** Raw whitelist entries as stored in {@code whitelist.yml} (with their type prefix). */
    List<String> getWhitelist();

    /** Whitelisted addresses ({@code ip:} stripped). */
    Set<String> getWhitelistIps();

    /** Whitelisted player names, lower-cased for case-insensitive matching. */
    Set<String> getWhitelistPlayers();

    String getStorageType();

    String getMysqlHost();

    int getMysqlPort();

    String getMysqlDatabase();

    String getMysqlUser();

    String getMysqlPassword();
}
