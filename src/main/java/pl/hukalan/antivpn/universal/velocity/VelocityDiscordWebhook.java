package pl.hukalan.antivpn.universal.velocity;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import pl.hukalan.antivpn.universal.VelocityHucznyAntiVPN;

public class VelocityDiscordWebhook {

    private static final Gson GSON = new Gson();
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static CompletableFuture<Boolean> send(String event, String player, String ip, String asn, String country) {
        return send(event, player, ip, asn, country, false);
    }

    /**
     * @param ignoreEventEnabled {@code true} for the manual {@code /antivpn webhook test}
     *                           command, so an event that is switched off in
     *                           {@code webhooks.yml} can still be sent as a test
     */
    @SuppressWarnings("unchecked")
    public static CompletableFuture<Boolean> send(String event, String player, String ip, String asn, String country,
                                                  boolean ignoreEventEnabled) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        VelocityHucznyAntiVPN plugin = VelocityHucznyAntiVPN.get();
        if (plugin == null) {
            future.complete(false);
            return future;
        }

        VelocityConfigManager config = plugin.getConfigManager();
        if (!config.isWebhooksEnabled()) {
            future.complete(false);
            return future;
        }

        Map<String, Object> cfg = config.getWebhooksMap();
        if (cfg == null || Boolean.FALSE.equals(cfg.get("enabled"))) {
            future.complete(false);
            return future;
        }

        Map<String, Object> events = (Map<String, Object>) cfg.get("events");
        if (events == null) {
            future.complete(false);
            return future;
        }

        Map<String, Object> eventData = (Map<String, Object>) events.get(event);
        if (eventData == null || (!ignoreEventEnabled && !Boolean.TRUE.equals(eventData.get("enabled")))) {
            future.complete(false);
            return future;
        }

        String serverName = cfg.getOrDefault("server-name", "Velocity Proxy").toString();

        Map<String, String> placeholders = new HashMap<>();
        placeholders.put("{PLAYER}", player != null && !player.isEmpty() ? player : "Nieznany");
        placeholders.put("{IP}", ip != null && !ip.isEmpty() ? ip : "Nieznane");
        placeholders.put("{ASN}", asn != null && !asn.isEmpty() ? asn : "Brak danych");
        placeholders.put("{COUNTRY}", country != null && !country.isEmpty() ? country : "Nieznany");
        placeholders.put("{SERVER}", serverName);
        placeholders.put("{DATE}", LocalDate.now().format(DATE_FORMATTER));
        placeholders.put("{TIME}", LocalTime.now().format(TIME_FORMATTER));
        placeholders.put("{TIMESTAMP}", Instant.now().toString());

        JsonObject root = new JsonObject();

        String botName = getString(eventData, "bot-name", getString(eventData, "username", null));
        if (botName == null) {
            botName = getString(cfg, "bot-name", null);
            if (botName == null && cfg.get("bot") instanceof Map) {
                botName = getString((Map<String, Object>) cfg.get("bot"), "username", null);
            }
        }
        if (botName != null && !botName.trim().isEmpty()) {
            root.addProperty("username", applyPlaceholders(botName, placeholders));
        }

        String botAvatar = getString(eventData, "bot-avatar", getString(eventData, "avatar-url", getString(eventData, "avatar_url", null)));
        if (botAvatar == null) {
            botAvatar = getString(cfg, "bot-avatar", null);
            if (botAvatar == null && cfg.get("bot") instanceof Map) {
                botAvatar = getString((Map<String, Object>) cfg.get("bot"), "avatar-url", getString((Map<String, Object>) cfg.get("bot"), "avatar_url", null));
            }
        }
        if (botAvatar != null && !botAvatar.trim().isEmpty()) {
            root.addProperty("avatar_url", applyPlaceholders(botAvatar, placeholders));
        }

        String ping = getString(eventData, "ping", getString(eventData, "content", null));
        if (ping != null && !ping.trim().isEmpty()) {
            root.addProperty("content", applyPlaceholders(ping, placeholders));
        }

        boolean embedEnabled = true;
        if (eventData.containsKey("embed-enabled")) {
            embedEnabled = Boolean.TRUE.equals(eventData.get("embed-enabled"));
        } else if (eventData.containsKey("embed_enabled")) {
            embedEnabled = Boolean.TRUE.equals(eventData.get("embed_enabled"));
        }

        Map<String, Object> embedMap = null;
        if (eventData.get("embed") instanceof Map) {
            embedMap = (Map<String, Object>) eventData.get("embed");
            if (embedMap.containsKey("enabled") && Boolean.FALSE.equals(embedMap.get("enabled"))) {
                embedEnabled = false;
            }
        }

        if (embedEnabled) {
            JsonObject embed = new JsonObject();
            boolean hasEmbedData = false;

            String title = embedMap != null ? getString(embedMap, "title", null) : getString(eventData, "title", null);
            if (title != null && !title.trim().isEmpty()) {
                embed.addProperty("title", applyPlaceholders(title, placeholders));
                hasEmbedData = true;
            }

            String titleUrl = embedMap != null
                    ? getString(embedMap, "url", getString(embedMap, "title-url", getString(embedMap, "title_url", null)))
                    : getString(eventData, "url", getString(eventData, "title-url", getString(eventData, "title_url", null)));
            if (titleUrl != null && !titleUrl.trim().isEmpty()) {
                embed.addProperty("url", applyPlaceholders(titleUrl, placeholders));
            }

            String description = embedMap != null
                    ? getString(embedMap, "description", getString(embedMap, "message", null))
                    : getString(eventData, "description", getString(eventData, "message", null));
            if (description != null && !description.trim().isEmpty()) {
                embed.addProperty("description", applyPlaceholders(description, placeholders));
                hasEmbedData = true;
            }

            Object colorObj = embedMap != null && embedMap.containsKey("color") ? embedMap.get("color") : eventData.get("color");
            int defaultColor = getDefaultColor(event);
            embed.addProperty("color", parseColor(colorObj, defaultColor));

            Object thumbObj = embedMap != null ? embedMap.get("thumbnail") : eventData.get("thumbnail");
            if (thumbObj instanceof String) {
                String thumbStr = ((String) thumbObj).trim();
                if (!thumbStr.isEmpty() && !thumbStr.equalsIgnoreCase("none") && !thumbStr.equalsIgnoreCase("false")) {
                    JsonObject thumb = new JsonObject();
                    thumb.addProperty("url", applyPlaceholders(thumbStr, placeholders));
                    embed.add("thumbnail", thumb);
                    hasEmbedData = true;
                }
            } else if (thumbObj instanceof Map) {
                Map<String, Object> thumbMap = (Map<String, Object>) thumbObj;
                if (!Boolean.FALSE.equals(thumbMap.get("enabled")) && thumbMap.get("url") != null) {
                    JsonObject thumb = new JsonObject();
                    thumb.addProperty("url", applyPlaceholders(thumbMap.get("url").toString(), placeholders));
                    embed.add("thumbnail", thumb);
                    hasEmbedData = true;
                }
            } else if (thumbObj == null && player != null && !player.isEmpty()) {
                JsonObject thumb = new JsonObject();
                thumb.addProperty("url", "https://mc-heads.net/avatar/" + player);
                embed.add("thumbnail", thumb);
                hasEmbedData = true;
            }

            Object imgObj = embedMap != null ? embedMap.get("image") : eventData.get("image");
            if (imgObj == null) {
                imgObj = embedMap != null ? embedMap.get("image-url") : eventData.get("image-url");
            }
            if (imgObj == null) {
                imgObj = embedMap != null ? embedMap.get("image_url") : eventData.get("image_url");
            }
            if (imgObj == null && cfg != null) {
                imgObj = cfg.get("image");
                if (imgObj == null) imgObj = cfg.get("image-url");
                if (imgObj == null) imgObj = cfg.get("image_url");
            }
            if (imgObj instanceof String) {
                String imgStr = ((String) imgObj).trim();
                if (!imgStr.isEmpty() && !imgStr.equalsIgnoreCase("none") && !imgStr.equalsIgnoreCase("false")) {
                    JsonObject img = new JsonObject();
                    img.addProperty("url", applyPlaceholders(imgStr, placeholders));
                    embed.add("image", img);
                    hasEmbedData = true;
                }
            } else if (imgObj instanceof Map) {
                Map<String, Object> imgMap = (Map<String, Object>) imgObj;
                String imgUrl = getString(imgMap, "url", getString(imgMap, "image-url", getString(imgMap, "image_url", null)));
                if (!Boolean.FALSE.equals(imgMap.get("enabled")) && imgUrl != null && !imgUrl.trim().isEmpty()) {
                    JsonObject img = new JsonObject();
                    img.addProperty("url", applyPlaceholders(imgUrl.trim(), placeholders));
                    embed.add("image", img);
                    hasEmbedData = true;
                }
            }

            Object footerObj = embedMap != null ? embedMap.get("footer") : eventData.get("footer");
            String footerIcon = null;
            if (embedMap != null) {
                footerIcon = getString(embedMap, "footer-icon", getString(embedMap, "footer_icon", getString(embedMap, "footer-icon-url", getString(embedMap, "footer_icon_url", null))));
            }
            if (footerIcon == null) {
                footerIcon = getString(eventData, "footer-icon", getString(eventData, "footer_icon", getString(eventData, "footer-icon-url", getString(eventData, "footer_icon_url", null))));
            }
            if (footerIcon == null && cfg != null) {
                footerIcon = getString(cfg, "footer-icon", getString(cfg, "footer_icon", getString(cfg, "footer-icon-url", null)));
            }

            if (footerObj instanceof String) {
                String footerStr = ((String) footerObj).trim();
                if (!footerStr.isEmpty()) {
                    JsonObject footer = new JsonObject();
                    footer.addProperty("text", applyPlaceholders(footerStr, placeholders));
                    if (footerIcon != null && !footerIcon.trim().isEmpty() && !footerIcon.equalsIgnoreCase("none") && !footerIcon.equalsIgnoreCase("false")) {
                        footer.addProperty("icon_url", applyPlaceholders(footerIcon.trim(), placeholders));
                    }
                    embed.add("footer", footer);
                    hasEmbedData = true;
                }
            } else if (footerObj instanceof Map) {
                Map<String, Object> footerMap = (Map<String, Object>) footerObj;
                String text = getString(footerMap, "text", getString(footerMap, "message", null));
                if (!Boolean.FALSE.equals(footerMap.get("enabled")) && text != null) {
                    JsonObject footer = new JsonObject();
                    footer.addProperty("text", applyPlaceholders(text, placeholders));
                    String icon = getString(footerMap, "icon-url",
                            getString(footerMap, "icon_url",
                            getString(footerMap, "icon",
                            getString(footerMap, "footer-icon", footerIcon))));
                    if (icon != null && !icon.trim().isEmpty() && !icon.equalsIgnoreCase("none") && !icon.equalsIgnoreCase("false")) {
                        footer.addProperty("icon_url", applyPlaceholders(icon.trim(), placeholders));
                    }
                    embed.add("footer", footer);
                    hasEmbedData = true;
                }
            } else if (footerObj == null) {
                JsonObject footer = new JsonObject();
                footer.addProperty("text", "HucznyAntiVPN (Velocity)");
                if (footerIcon != null && !footerIcon.trim().isEmpty() && !footerIcon.equalsIgnoreCase("none") && !footerIcon.equalsIgnoreCase("false")) {
                    footer.addProperty("icon_url", applyPlaceholders(footerIcon.trim(), placeholders));
                }
                embed.add("footer", footer);
                hasEmbedData = true;
            }

            Object fieldsRaw = embedMap != null ? embedMap.get("fields") : eventData.get("fields");
            if (fieldsRaw instanceof List<?>) {
                List<?> fieldsList = (List<?>) fieldsRaw;
                JsonArray fieldsArray = new JsonArray();
                for (Object fItem : fieldsList) {
                    if (fItem instanceof Map) {
                        Map<?, ?> fMap = (Map<?, ?>) fItem;
                        Object nameObj = fMap.get("name");
                        Object valObj = fMap.get("value");
                        boolean inline = Boolean.TRUE.equals(fMap.get("inline"));

                        if (nameObj != null && valObj != null) {
                            String name = applyPlaceholders(nameObj.toString(), placeholders);
                            String val = applyPlaceholders(valObj.toString(), placeholders);
                            if (!name.trim().isEmpty() && !val.trim().isEmpty()) {
                                JsonObject field = new JsonObject();
                                field.addProperty("name", name);
                                field.addProperty("value", val);
                                field.addProperty("inline", inline);
                                fieldsArray.add(field);
                            }
                        }
                    }
                }
                if (fieldsArray.size() > 0) {
                    embed.add("fields", fieldsArray);
                    hasEmbedData = true;
                }
            }

            Object tsObj = embedMap != null ? embedMap.get("timestamp") : eventData.get("timestamp");
            if (Boolean.TRUE.equals(tsObj) || "true".equalsIgnoreCase(String.valueOf(tsObj)) || "now".equalsIgnoreCase(String.valueOf(tsObj))) {
                embed.addProperty("timestamp", Instant.now().toString());
                hasEmbedData = true;
            }

            if (hasEmbedData) {
                JsonArray embeds = new JsonArray();
                embeds.add(embed);
                root.add("embeds", embeds);
            }
        }

        if (!root.has("content") && !root.has("embeds")) {
            future.complete(false);
            return future;
        }

        String jsonPayload = GSON.toJson(root);

        List<String> targetUrls = new ArrayList<>();
        extractUrls(eventData.get("urls"), targetUrls);
        extractUrls(eventData.get("url"), targetUrls);
        extractUrls(eventData.get("webhook-url"), targetUrls);
        if (targetUrls.isEmpty()) {
            extractUrls(cfg.get("urls"), targetUrls);
            extractUrls(cfg.get("url"), targetUrls);
        }

        List<String> validUrls = new ArrayList<>();
        for (String u : targetUrls) {
            if (u != null && !u.trim().isEmpty() && !isPlaceholderUrl(u)) {
                validUrls.add(u.trim());
            }
        }

        if (validUrls.isEmpty()) {
            plugin.getLogger().warn("No valid webhook URL configured for event '" + event + "'!");
            future.complete(false);
            return future;
        }

        plugin.getServer().getScheduler().buildTask(plugin, () -> {
            boolean allSuccess = true;
            for (String urlStr : validUrls) {
                try {
                    URL url = new URL(urlStr);
                    HttpURLConnection con = (HttpURLConnection) url.openConnection();
                    con.setRequestMethod("POST");
                    con.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    con.setRequestProperty("User-Agent", "HucznyAntiVPN-Velocity");
                    con.setDoOutput(true);
                    con.setConnectTimeout(5000);
                    con.setReadTimeout(5000);

                    try (OutputStream os = con.getOutputStream()) {
                        os.write(jsonPayload.getBytes(StandardCharsets.UTF_8));
                    }

                    int responseCode = con.getResponseCode();
                    if (responseCode >= 200 && responseCode < 300) {
                        con.disconnect();
                    } else {
                        allSuccess = false;
                        String errorBody = "";
                        try (InputStream es = con.getErrorStream()) {
                            if (es != null) errorBody = new String(es.readAllBytes(), StandardCharsets.UTF_8);
                        } catch (Exception ignored) {}
                        plugin.getLogger().warn("Webhook returned error code " + responseCode + " for: " + urlStr +
                                (errorBody.isEmpty() ? "" : " | Discord response: " + errorBody));
                        con.disconnect();
                    }
                } catch (Exception e) {
                    allSuccess = false;
                    plugin.getLogger().warn("Could not send webhook to: " + urlStr + " - " + e.getMessage());
                }
            }
            future.complete(allSuccess);
        }).schedule();

        return future;
    }

    private static void extractUrls(Object obj, List<String> target) {
        if (obj instanceof List<?>) {
            for (Object item : (List<?>) obj) {
                if (item != null) target.add(item.toString());
            }
        } else if (obj instanceof String) {
            String s = (String) obj;
            if (!s.trim().isEmpty()) target.add(s.trim());
        }
    }

    public static int parseColor(Object colorObj, int defaultColor) {
        if (colorObj == null) return defaultColor;
        if (colorObj instanceof Number) return ((Number) colorObj).intValue() & 0xFFFFFF;

        String s = colorObj.toString().trim();
        if (s.isEmpty()) return defaultColor;

        if (s.startsWith("#")) {
            try {
                return Integer.parseInt(s.substring(1), 16) & 0xFFFFFF;
            } catch (NumberFormatException ignored) {}
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            try {
                return Integer.parseInt(s.substring(2), 16) & 0xFFFFFF;
            } catch (NumberFormatException ignored) {}
        }

        switch (s.toUpperCase().replace("-", "_").replace(" ", "_")) {
            case "RED": return 0xED4245;
            case "DARK_RED": return 0x992D22;
            case "GREEN": return 0x57F287;
            case "DARK_GREEN": return 0x1F8B4C;
            case "BLUE": return 0x3498DB;
            case "DARK_BLUE": return 0x206694;
            case "BLURPLE": return 0x5865F2;
            case "YELLOW": return 0xFEE75C;
            case "ORANGE": return 0xE67E22;
            case "PURPLE": return 0x9B59B6;
            case "DARK_PURPLE": return 0x71368A;
            case "CYAN":
            case "AQUA": return 0x1ABC9C;
            case "GOLD": return 0xF1C40F;
            case "WHITE": return 0xFFFFFF;
            case "GRAY":
            case "GREY": return 0x95A5A6;
            case "DARK_GRAY":
            case "DARK_GREY": return 0x607D8B;
            case "BLACK": return 0x000000;
            default:
                try {
                    return Integer.parseInt(s) & 0xFFFFFF;
                } catch (NumberFormatException e) {
                    try {
                        return Integer.parseInt(s, 16) & 0xFFFFFF;
                    } catch (NumberFormatException ignored) {}
                }
                return defaultColor;
        }
    }

    private static int getDefaultColor(String event) {
        if ("vpn-block".equalsIgnoreCase(event)) return 0xED4245;
        if ("vpn-allow".equalsIgnoreCase(event)) return 0x57F287;
        return 0x3498DB;
    }

    /** True for the example URL shipped in webhooks.yml (and legacy placeholders). */
    private static boolean isPlaceholderUrl(String url) {
        return url.contains("PASTE_YOUR_WEBHOOK_HERE")
                || url.contains("TUTAJ_WKLEJ_SWOJ_WEBHOOK")
                || url.contains("YOUR_WEBHOOK_URL");
    }

    private static String applyPlaceholders(String text, Map<String, String> placeholders) {
        if (text == null) return null;
        String res = text;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            res = res.replace(entry.getKey(), entry.getValue());
        }
        return res;
    }

    private static String getString(Map<String, Object> map, String key, String def) {
        if (map == null) return def;
        Object val = map.get(key);
        return val != null ? val.toString() : def;
    }
}
