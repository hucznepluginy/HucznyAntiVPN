package pl.hukalan.antivpn.universal.check;

import java.util.Locale;
import java.util.Set;
import pl.hukalan.antivpn.universal.api.ApiResult;

public final class DetectionSettings {

    /** Risk score is ignored when the configured threshold is this value or lower. */
    public static final int RISK_OFF = 0;

    private final boolean blockDatacenter;
    private final Set<String> blockTypes;
    private final Set<String> asnWhitelist;
    private final int riskThreshold;

    public DetectionSettings(boolean blockDatacenter, Set<String> blockTypes, Set<String> asnWhitelist) {
        this(blockDatacenter, blockTypes, asnWhitelist, RISK_OFF);
    }

    public DetectionSettings(boolean blockDatacenter, Set<String> blockTypes, Set<String> asnWhitelist,
                             int riskThreshold) {
        this.blockDatacenter = blockDatacenter;
        this.blockTypes = blockTypes;
        this.asnWhitelist = asnWhitelist;
        this.riskThreshold = riskThreshold;
    }

    public boolean shouldBlock(ApiResult result) {
        // ASN whitelist always wins.
        if (result.getAsn() != null && asnWhitelist != null
                && asnWhitelist.stream().anyMatch(a -> a.equalsIgnoreCase(result.getAsn()))) {
            return false;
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
        // Corporate / business ranges show up as proxy:no with type "Business" and a
        // risk score of 0, so only the type list below can catch them.
        if (blockDatacenter && blockTypes != null && result.getType() != null && !result.getType().isEmpty()) {
            String type = result.getType().toLowerCase(Locale.ROOT);
            for (String allowed : blockTypes) {
                if (type.equalsIgnoreCase(allowed)) {
                    return true;
                }
            }
        }
        return false;
    }
}
