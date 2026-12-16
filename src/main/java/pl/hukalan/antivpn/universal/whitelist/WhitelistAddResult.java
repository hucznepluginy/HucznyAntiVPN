package pl.hukalan.antivpn.universal.whitelist;

/** Outcome of {@code /antivpn whitelist add}; every value maps to its own message. */
public enum WhitelistAddResult {

    ADDED_IP,
    ADDED_PLAYER,
    ADDED_ASN,
    ALREADY_EXISTS,
    /** The input could not be recognised as an IP address, a player name or an ASN. */
    INVALID;

    /** Language key of the message answering this result. */
    public String messageKey() {
        switch (this) {
            case ADDED_IP:
                return "messages.whitelist.added-ip";
            case ADDED_PLAYER:
                return "messages.whitelist.added-player";
            case ADDED_ASN:
                return "messages.whitelist.added-asn";
            case ALREADY_EXISTS:
                return "messages.whitelist.already-exists";
            case INVALID:
            default:
                return "messages.whitelist.invalid";
        }
    }
}
