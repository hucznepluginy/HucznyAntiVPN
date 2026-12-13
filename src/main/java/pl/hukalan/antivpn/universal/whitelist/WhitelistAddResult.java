package pl.hukalan.antivpn.universal.whitelist;

/** Outcome of {@code /antivpn whitelist add}; every value maps to its own message. */
public enum WhitelistAddResult {

    ADDED_IP,
    ADDED_PLAYER,
    ALREADY_EXISTS,
    /** The input could not be recognised as an IP address or a player name. */
    INVALID,
    /** ASNs are only accepted with the {@code asn:} prefix inside {@code whitelist.yml}. */
    ASN_MANUAL;

    /** Language key of the message answering this result. */
    public String messageKey() {
        switch (this) {
            case ADDED_IP:
                return "commands.whitelist.added-ip";
            case ADDED_PLAYER:
                return "commands.whitelist.added-player";
            case ALREADY_EXISTS:
                return "commands.whitelist.already-exists";
            case ASN_MANUAL:
                return "commands.whitelist.asn-manual";
            case INVALID:
            default:
                return "commands.whitelist.invalid";
        }
    }
}
