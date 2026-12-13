package pl.hukalan.antivpn.universal.cache;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import pl.hukalan.antivpn.universal.platform.Scheduler;

public class MysqlCacheStore implements CacheStore {

    private final Map<String, CacheEntry> l1 = new ConcurrentHashMap<>();
    private final MysqlSettings settings;
    private final Scheduler scheduler;
    private final LongSupplier ttlMillis;
    private final Consumer<String> warn;
    private final Consumer<String> info;
    private Connection connection;

    public MysqlCacheStore(MysqlSettings settings, Scheduler scheduler, LongSupplier ttlMillis,
                           Consumer<String> warn, Consumer<String> info) {
        this.settings = settings;
        this.scheduler = scheduler;
        this.ttlMillis = ttlMillis;
        this.warn = warn;
        this.info = info;
    }

    @Override
    public void init() {
        try {
            Connection conn = getConnection();
            try (Statement st = conn.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS vpn_cache ("
                        + "ip VARCHAR(45) PRIMARY KEY, "
                        + "vpn BOOLEAN, "
                        + "asn VARCHAR(50), "
                        + "country VARCHAR(100), "
                        + "time BIGINT)");
                try {
                    st.execute("CREATE INDEX idx_vpn_cache_time ON vpn_cache (time)");
                } catch (SQLException ignored) {
                    // index already exists or engine doesn't support it — not fatal
                }
            }
            info.accept("MySQL: connection established to " + target(settings) + " (L1 cache kept in RAM).");
        } catch (SQLException e) {
            closeQuietly();
            throw new IllegalStateException(describeFailure(settings, e), e);
        }
    }

    @Override
    public void save(String ip, CacheEntry entry) {
        l1.put(ip, entry);
        scheduler.async(() -> {
            try {
                Connection conn = getConnection();
                try (PreparedStatement ps = conn.prepareStatement(
                        "REPLACE INTO vpn_cache (ip, vpn, asn, country, time) VALUES (?,?,?,?,?)")) {
                    ps.setString(1, ip);
                    ps.setBoolean(2, entry.isVpn());
                    ps.setString(3, entry.getAsn());
                    ps.setString(4, entry.getCountry());
                    ps.setLong(5, entry.getTime());
                    ps.executeUpdate();
                }
            } catch (SQLException e) {
                warn.accept("Could not write to MySQL: " + e.getMessage());
            }
        });
    }

    @Override
    public CacheEntry get(String ip) {
        CacheEntry cached = l1.get(ip);
        if (cached != null) {
            if (!isExpired(cached)) return cached;
            l1.remove(ip);
        }

        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT vpn, asn, country, time FROM vpn_cache WHERE ip = ?")) {
                ps.setString(1, ip);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        CacheEntry entry = new CacheEntry(
                                rs.getBoolean("vpn"),
                                rs.getString("asn"),
                                rs.getString("country"),
                                rs.getLong("time"));
                        if (!isExpired(entry)) {
                            l1.put(ip, entry);
                            return entry;
                        }
                        remove(ip);
                        return null;
                    }
                }
            }
        } catch (SQLException e) {
            warn.accept("Could not read from MySQL: " + e.getMessage());
        }
        return null;
    }

    @Override
    public boolean remove(String ip) {
        boolean removedFromL1 = l1.remove(ip) != null;
        boolean removedFromDb = false;
        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM vpn_cache WHERE ip = ?")) {
                ps.setString(1, ip);
                removedFromDb = ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            warn.accept("Could not delete from MySQL: " + e.getMessage());
        }
        return removedFromL1 || removedFromDb;
    }

    @Override
    public int clear() {
        int count = l1.size();
        l1.clear();
        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM vpn_cache")) {
                int affected = ps.executeUpdate();
                if (affected > count) count = affected;
            }
        } catch (SQLException e) {
            warn.accept("Could not clear MySQL: " + e.getMessage());
        }
        return count;
    }

    @Override
    public List<String> keys() {
        List<String> keys = new ArrayList<>(l1.keySet());
        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement("SELECT ip FROM vpn_cache LIMIT 100")) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String ip = rs.getString(1);
                        if (!keys.contains(ip)) keys.add(ip);
                    }
                }
            }
        } catch (SQLException ignored) {
        }
        return keys;
    }

    @Override
    public int size() {
        try {
            Connection conn = getConnection();
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM vpn_cache")) {
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            warn.accept("Could not count rows in MySQL: " + e.getMessage());
        }
        return l1.size();
    }

    @Override
    public void shutdown() {
        l1.clear();
        closeQuietly();
        info.accept("MySQL: connection closed.");
    }

    private boolean isExpired(CacheEntry entry) {
        long maxAge = entry.getTtlMinutes() > 0 ? entry.getTtlMinutes() * 60000L : ttlMillis.getAsLong();
        return (System.currentTimeMillis() - entry.getTime()) > maxAge;
    }

    private synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed() || !isConnectionValid()) {
            closeQuietly();
            ensureDriverLoaded();
            connection = DriverManager.getConnection(buildJdbcUrl(settings),
                    settings.getUser(), settings.getPassword());
        }
        return connection;
    }

    /**
     * Builds the JDBC URL used for every connection.
     *
     * <p>{@code sslMode=PREFERRED} keeps TLS when the server offers it, {@code
     * allowPublicKeyRetrieval=true} lets MySQL 8/9 ({@code caching_sha2_password}) log in over a
     * non-verified connection, and {@code autoReconnect=false} stops the driver from hiding the
     * real cause behind "Attempted reconnect 3 times" — the store re-opens the connection itself
     * in {@link #getConnection()}.</p>
     */
    static String buildJdbcUrl(MysqlSettings settings) {
        return "jdbc:mysql://" + settings.getHost() + ":" + settings.getPort() + "/" + settings.getDatabase()
                + "?sslMode=PREFERRED&allowPublicKeyRetrieval=true&autoReconnect=false"
                + "&connectTimeout=5000&socketTimeout=10000&characterEncoding=UTF-8";
    }

    /** {@code user@host:port/database} — safe to log, never contains the password. */
    static String target(MysqlSettings settings) {
        return settings.getUser() + "@" + settings.getHost() + ":" + settings.getPort()
                + "/" + settings.getDatabase();
    }

    /**
     * Turns a connector error into an actionable message for the server console. The real reason
     * (unknown database, access denied, refused connection…) usually sits in the {@code cause}
     * chain, while the top-level message is only "Could not create connection to database server".
     */
    static String describeFailure(MysqlSettings settings, SQLException error) {
        String reason = rootMessage(error);
        String lower = reason.toLowerCase(Locale.ROOT);
        StringBuilder message = new StringBuilder("Could not connect to MySQL (")
                .append(target(settings))
                .append("): ")
                .append(reason);
        if (lower.contains("unknown database")) {
            message.append(" — the database does not exist yet, create it first: CREATE DATABASE `")
                    .append(settings.getDatabase()).append("`;");
        } else if (lower.contains("access denied")) {
            message.append(" — wrong user/password or the user has no privileges on this database");
        } else if (lower.contains("communications link failure") || lower.contains("connection refused")
                || lower.contains("timed out") || lower.contains("unknownhost")
                || lower.contains("unknown host")) {
            message.append(" — nothing is listening there; check host/port, the MySQL service and the firewall");
        } else if (lower.contains("public key retrieval") || lower.contains("ssl")) {
            message.append(" — the server rejected the TLS/auth handshake; try sslMode=REQUIRED or a native-password user");
        } else if (lower.contains("too many connections")) {
            message.append(" — the MySQL server is out of free connections");
        }
        if (error.getErrorCode() != 0) {
            message.append(" [MySQL error ").append(error.getErrorCode()).append(']');
        }
        return message.toString();
    }

    /** Deepest cause message — this is where the connector stores the useful text. */
    public static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        if (message == null || message.isBlank()) {
            return root.getClass().getSimpleName();
        }
        return message.trim();
    }

    private void ensureDriverLoaded() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            return;
        } catch (ClassNotFoundException ignored) {
        }
        try {
            Class.forName("org.mariadb.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {
        }
    }

    private boolean isConnectionValid() {
        try {
            return connection != null && !connection.isClosed() && connection.isValid(2);
        } catch (SQLException e) {
            return false;
        }
    }

    private void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
            }
            connection = null;
        }
    }
}
