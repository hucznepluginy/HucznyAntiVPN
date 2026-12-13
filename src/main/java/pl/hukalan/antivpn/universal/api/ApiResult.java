package pl.hukalan.antivpn.universal.api;

public final class ApiResult {

    public enum Status {
        OK, WARNING, DENY, ERROR, INVALID
    }

    private final Status status;
    private final boolean vpn;
    private final String asn;
    private final String country;
    private final String type;
    private final String message;
    private final int risk;

    public ApiResult(Status status, boolean vpn, String asn, String country, String type, String message, int risk) {
        this.status = status;
        this.vpn = vpn;
        this.asn = asn;
        this.country = country;
        this.type = type;
        this.message = message;
        this.risk = risk;
    }

    public static ApiResult invalid(String message) {
        return new ApiResult(Status.INVALID, false, "?", "?", "", message, -1);
    }

    public Status getStatus() { return status; }
    public boolean isVpn() { return vpn; }
    public String getAsn() { return asn; }
    public String getCountry() { return country; }
    public String getType() { return type; }
    public String getMessage() { return message; }
    public int getRisk() { return risk; }
}
