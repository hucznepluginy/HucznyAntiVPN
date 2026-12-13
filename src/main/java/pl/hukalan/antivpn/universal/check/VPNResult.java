package pl.hukalan.antivpn.universal.check;

public class VPNResult {

    public enum Status {
        ALLOW, DENY, UNKNOWN
    }

    private final Status status;
    private final boolean vpn;
    private final String asn;
    private final String country;

    public VPNResult(boolean vpn, String asn, String country) {
        this(vpn ? Status.DENY : Status.ALLOW, vpn, asn, country);
    }

    public VPNResult(Status status, boolean vpn, String asn, String country) {
        this.status = status;
        this.vpn = vpn;
        this.asn = asn;
        this.country = country;
    }

    public static VPNResult allow() {
        return new VPNResult(Status.ALLOW, false, "?", "?");
    }

    public static VPNResult deny(String asn, String country) {
        return new VPNResult(Status.DENY, true, asn, country);
    }

    public static VPNResult unknown() {
        return new VPNResult(Status.UNKNOWN, false, "?", "?");
    }

    public boolean isVpn() { return vpn; }
    public boolean isDenied() { return status == Status.DENY; }
    public boolean isUnknown() { return status == Status.UNKNOWN; }
    public Status getStatus() { return status; }
    public String getAsn() { return asn; }
    public String getCountry() { return country; }
}
