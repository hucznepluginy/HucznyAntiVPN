package pl.hukalan.antivpn.universal.api;

public final class ApiResult {

    public enum Status {
        OK, WARNING, DENY, ERROR, INVALID
    }

    private final Status status;
    private final boolean vpn;
    private final boolean hosting;
    private final String asn;
    private final String country;
    private final String type;
    private final String provider;
    private final String organisation;
    private final String hostname;
    private final String message;
    private final int risk;

    /** Legacy constructor for flat responses: no hosting detection and no network names. */
    public ApiResult(Status status, boolean vpn, String asn, String country, String type, String message, int risk) {
        this(status, vpn, false, asn, country, type, "", "", "", message, risk);
    }

    public ApiResult(Status status, boolean vpn, boolean hosting, String asn, String country, String type,
                     String provider, String organisation, String hostname, String message, int risk) {
        this.status = status;
        this.vpn = vpn;
        this.hosting = hosting;
        this.asn = asn;
        this.country = country;
        this.type = type;
        this.provider = provider;
        this.organisation = organisation;
        this.hostname = hostname;
        this.message = message;
        this.risk = risk;
    }

    public static ApiResult invalid(String message) {
        return new ApiResult(Status.INVALID, false, false, "?", "?", "", "", "", "", message, -1);
    }

    public Status getStatus() { return status; }

    /** True when ProxyCheck flagged the address as proxy / VPN / Tor / anonymous. */
    public boolean isVpn() { return vpn; }

    /** True when ProxyCheck v3 flagged the address as a hosting / datacenter network. */
    public boolean isHosting() { return hosting; }

    public String getAsn() { return asn; }
    public String getCountry() { return country; }
    public String getType() { return type; }

    /** Network provider reported by ProxyCheck v3 (informational only). */
    public String getProvider() { return provider; }

    /** Network organisation reported by ProxyCheck v3 (informational only). */
    public String getOrganisation() { return organisation; }

    /** Hostname reported by ProxyCheck v3 (informational only). */
    public String getHostname() { return hostname; }

    public String getMessage() { return message; }
    public int getRisk() { return risk; }
}
