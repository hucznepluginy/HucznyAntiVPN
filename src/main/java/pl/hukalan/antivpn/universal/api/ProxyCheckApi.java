package pl.hukalan.antivpn.universal.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class ProxyCheckApi {

    private ProxyCheckApi() {
    }

    public static ApiResult query(String ip, String apiKey, int timeoutSeconds, String userAgent) {
        // v3 returns the network / location / detections sections and needs no query flags.
        StringBuilder url = new StringBuilder("https://proxycheck.io/v3/")
                .append(URLEncoder.encode(ip, StandardCharsets.UTF_8));
        if (apiKey != null && !apiKey.isBlank()) {
            url.append("?key=").append(URLEncoder.encode(apiKey, StandardCharsets.UTF_8));
        }

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url.toString()).openConnection();
            conn.setConnectTimeout(timeoutSeconds * 1000);
            conn.setReadTimeout(timeoutSeconds * 1000);
            conn.setRequestProperty("User-Agent", userAgent);
            conn.setRequestProperty("Accept", "application/json");
            conn.setInstanceFollowRedirects(true);

            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            return parse(ip, readAll(is));
        } catch (Exception e) {
            return ApiResult.invalid("HTTP/network error: " + e.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public static ApiResult parse(String ip, String json) {
        if (json == null || json.isBlank()) {
            return ApiResult.invalid("empty response");
        }
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (Exception e) {
            return ApiResult.invalid("invalid JSON: " + e.getMessage());
        }

        String status = root.has("status") ? root.get("status").getAsString() : "";
        String message = root.has("message") ? root.get("message").getAsString() : "";

        ApiResult.Status st;
        switch (status.toLowerCase(Locale.ROOT)) {
            case "ok":
                st = ApiResult.Status.OK;
                break;
            case "warning":
                st = ApiResult.Status.WARNING;
                break;
            case "deny":
                st = ApiResult.Status.DENY;
                break;
            case "error":
                st = ApiResult.Status.ERROR;
                break;
            default:
                // Unknown status: never trust as a clean IP.
                return new ApiResult(ApiResult.Status.ERROR, false, false, "?", "?", "",
                        "", "", "", "unknown status '" + status + "'", -1);
        }

        if (st != ApiResult.Status.OK) {
            return new ApiResult(st, false, false, "?", "?", "", "", "", "", message, -1);
        }

        if (!root.has(ip) || !root.get(ip).isJsonObject()) {
            return new ApiResult(ApiResult.Status.ERROR, false, false, "?", "?", "",
                    "", "", "", "no data for requested ip", -1);
        }
        JsonObject data = root.getAsJsonObject(ip);

        // v3 nests the data in network / location / detections, while v2 keeps
        // the same fields flat on the IP object - both layouts are accepted.
        JsonObject network = readObject(data, "network");
        JsonObject location = readObject(data, "location");
        JsonObject detections = readObject(data, "detections");

        boolean vpn = readBoolean(detections, "proxy")
                || readBoolean(detections, "vpn")
                || readBoolean(detections, "tor")
                || readBoolean(detections, "anonymous")
                || readBoolean(data, "proxy");
        boolean hosting = readBoolean(detections, "hosting");

        String type = firstNonBlank(readString(network, "type"), readString(data, "type"));
        if (type == null) {
            type = "";
        }
        // Flat responses can flag the network type itself as VPN / proxy / Tor.
        if (isAnonymizerType(type)) {
            vpn = true;
        }

        String asn = firstNonBlank(readString(network, "asn"), readString(data, "asn"));
        String country = firstNonBlank(
                readString(location, "country_name"),
                readString(location, "country_code"),
                readString(data, "country"),
                readString(data, "isocode"));
        String provider = firstNonBlank(readString(network, "provider"), readString(data, "provider"));
        String organisation = firstNonBlank(readString(network, "organisation"), readString(data, "organisation"));
        String hostname = firstNonBlank(readString(network, "hostname"), readString(data, "hostname"));

        int risk = readInt(detections, "risk");
        if (risk < 0) {
            risk = readInt(data, "risk");
        }

        return new ApiResult(ApiResult.Status.OK, vpn, hosting,
                asn != null ? asn : "?",
                country != null ? country : "?",
                type,
                provider != null ? provider : "",
                organisation != null ? organisation : "",
                hostname != null ? hostname : "",
                message,
                risk);
    }

    private static boolean isAnonymizerType(String type) {
        return type.equalsIgnoreCase("vpn")
                || type.equalsIgnoreCase("proxy")
                || type.equalsIgnoreCase("tor");
    }

    private static JsonObject readObject(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return null;
        JsonElement el = obj.get(key);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
    }

    private static String readString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return null;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return null;
        return el.getAsString();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static int readInt(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return -1;
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) return -1;
        JsonPrimitive p = el.getAsJsonPrimitive();
        if (p.isNumber()) {
            return p.getAsInt();
        }
        if (p.isString()) {
            try {
                return Integer.parseInt(p.getAsString().trim());
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }
        return -1;
    }

    private static boolean readBoolean(JsonObject obj, String key) {
        if (obj == null || !obj.has(key)) return false;
        JsonElement el = obj.get(key);
        if (el != null && el.isJsonPrimitive()) {
            JsonPrimitive p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean();
            if (p.isNumber()) return p.getAsInt() == 1;
            if (p.isString()) {
                String s = p.getAsString();
                return s.equalsIgnoreCase("yes") || s.equalsIgnoreCase("true") || s.equals("1");
            }
        }
        return false;
    }

    private static String readAll(InputStream is) throws IOException {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }
}
