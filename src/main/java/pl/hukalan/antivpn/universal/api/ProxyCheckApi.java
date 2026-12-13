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
        StringBuilder url = new StringBuilder("https://proxycheck.io/v2/")
                .append(URLEncoder.encode(ip, StandardCharsets.UTF_8))
                .append("?vpn=1&asn=1&risk=1");
        if (apiKey != null && !apiKey.isBlank()) {
            url.append("&key=").append(URLEncoder.encode(apiKey, StandardCharsets.UTF_8));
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
                return new ApiResult(ApiResult.Status.ERROR, false, "?", "?", "", "unknown status '" + status + "'", -1);
        }

        if (st != ApiResult.Status.OK) {
            return new ApiResult(st, false, "?", "?", "", message, -1);
        }

        if (!root.has(ip)) {
            return new ApiResult(ApiResult.Status.ERROR, false, "?", "?", "", "no data for requested ip", -1);
        }
        JsonObject data = root.getAsJsonObject(ip);

        boolean vpn = readBoolean(data, "proxy");
        String asn = data.has("asn") ? data.get("asn").getAsString() : "?";
        String country = data.has("country") ? data.get("country").getAsString() : "?";
        String type = data.has("type") ? data.get("type").getAsString() : "";
        int risk = data.has("risk") && data.get("risk").isJsonPrimitive() ? data.get("risk").getAsInt() : -1;

        return new ApiResult(ApiResult.Status.OK, vpn, asn, country, type, message, risk);
    }

    private static boolean readBoolean(JsonObject obj, String key) {
        if (!obj.has(key)) return false;
        JsonElement el = obj.get(key);
        if (el.isJsonPrimitive()) {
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
