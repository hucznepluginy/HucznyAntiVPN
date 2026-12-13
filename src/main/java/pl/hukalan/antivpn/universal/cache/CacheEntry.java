package pl.hukalan.antivpn.universal.cache;

public class CacheEntry {

    private boolean vpn;
    private String asn;
    private String country;
    private long time;
    private int ttlMinutes;

    @SuppressWarnings("unused")
    private CacheEntry() {
    }

    public CacheEntry(boolean vpn, String asn, String country) {
        this(vpn, asn, country, System.currentTimeMillis(), 0);
    }

    public CacheEntry(boolean vpn, String asn, String country, long time) {
        this(vpn, asn, country, time, 0);
    }

    public CacheEntry(boolean vpn, String asn, String country, long time, int ttlMinutes) {
        this.vpn = vpn;
        this.asn = asn;
        this.country = country;
        this.time = time;
        this.ttlMinutes = ttlMinutes;
    }

    public static CacheEntry create(boolean vpn, String asn, String country, long ttlMillis) {
        return new CacheEntry(vpn, asn, country, System.currentTimeMillis(), (int) (ttlMillis / 60000L));
    }

    public boolean isVpn() { return vpn; }
    public String getAsn() { return asn; }
    public String getCountry() { return country; }
    public long getTime() { return time; }
    public int getTtlMinutes() { return ttlMinutes; }
}
