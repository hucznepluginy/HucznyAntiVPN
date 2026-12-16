package pl.hukalan.antivpn.universal.check;

import java.util.Locale;
import java.util.Set;
import pl.hukalan.antivpn.universal.api.ApiResult;

public final class DetectionSettings {

    /** Risk score is ignored when the configured threshold is this value or lower. */
    public static final int RISK_OFF = 0;

    /** ProxyCheck v3 reports hosting networks both as type "Hosting" and via the hosting flag. */
    private static final String HOSTING_TYPE = "hosting";

    private final boolean blockDatacenter;
    private final Set<String> blockTypes;
    private final Set<String> asnWhitelist;
    private final int riskThreshold;
    private final Set<String> blockAsns;

    public DetectionSettings(boolean blockDatacenter, Set<String> blockTypes, Set<String> asnWhitelist) {
        this(blockDatacenter, blockTypes, asnWhitelist, RISK_OFF, null);
    }

    public DetectionSettings(boolean blockDatacenter, Set<String> blockTypes, Set<String> asnWhitelist,
                             int riskThreshold) {
        this(blockDatacenter, blockTypes, asnWhitelist, riskThreshold, null);
    }

    public DetectionSettings(boolean blockDatacenter, Set<String> blockTypes, Set<String> asnWhitelist,
                             int riskThreshold, Set<String> blockAsns) {
        this.blockDatacenter = blockDatacenter;
        this.blockTypes = blockTypes;
        this.asnWhitelist = asnWhitelist;
        this.riskThreshold = riskThreshold;
        this.blockAsns = blockAsns;
    }

    public boolean shouldBlock(ApiResult result) {
        // ASN whitelist always wins, even over the explicitly blocked ASN list.
        if (result.getAsn() != null && asnWhitelist != null
                && asnWhitelist.stream().anyMatch(a -> a.equalsIgnoreCase(result.getAsn()))) {
            return false;
        }
        // Explicitly blocked ASNs work on their own (block-datacenter does not matter),
        // which is how a hosting provider classified as "Business" can be blocked.
        String asn = normalizeAsn(result.getAsn());
        if (!asn.isEmpty() && blockAsns != null) {
            for (String blocked : blockAsns) {
                if (asn.equals(normalizeAsn(blocked))) {
                    return true;
                }
            }
        }
        if (result.isVpn()) {
            return true;
        }
        // Risk score is an independent safety net: ProxyCheck can report an address
        // as proxy:no while still giving it a high risk score. A threshold of 0 (or
        // less) disables the rule, and an unknown score (-1) never reaches it.
        if (riskThreshold > RISK_OFF && result.getRisk() >= riskThreshold) {
            return true;
        }
        // Hosting / datacenter networks. ProxyCheck classifies regular home fibre and
        // cable lines as "Business", so only the types listed in block-types are
        // blocked - "Business" is never matched unless the administrator adds it.
        if (blockDatacenter && blockTypes != null) {
            String type = result.getType() == null ? "" : result.getType().toLowerCase(Locale.ROOT);
            boolean hosting = result.isHosting();
            for (String blocked : blockTypes) {
                if (blocked == null) {
                    continue;
                }
                String candidate = blocked.trim().toLowerCase(Locale.ROOT);
                if (candidate.isEmpty()) {
                    continue;
                }
                if (!type.isEmpty() && type.equals(candidate)) {
                    return true;
                }
                if (hosting && HOSTING_TYPE.equals(candidate)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Upper-cases an ASN and strips the optional "AS" prefix: " as202520 " -> "202520". */
    private static String normalizeAsn(String asn) {
        if (asn == null) {
            return "";
        }
        String value = asn.trim().toUpperCase(Locale.ROOT);
        if (value.isEmpty() || "?".equals(value)) {
            return "";
        }
        if (value.startsWith("AS")) {
            value = value.substring(2);
        }
        return value;
    }
}
