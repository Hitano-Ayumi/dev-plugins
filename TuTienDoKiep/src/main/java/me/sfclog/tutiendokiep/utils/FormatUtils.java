package me.sfclog.tutiendokiep.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class FormatUtils {

    private static final Pattern GRAD_TAG = Pattern.compile("<grad:(#[0-9a-fA-F]{6}):(#[0-9a-fA-F]{6})>(.*?)</grad>");
    private static final Pattern AMP_HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern ANGLE_HEX = Pattern.compile("<#([0-9a-fA-F]{6})>");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();
    private static final DecimalFormat DEC = new DecimalFormat("#,##0.##");
    private static final DecimalFormat PCT = new DecimalFormat("0.#");

    private FormatUtils() {}

    public static String expandTags(String input) {
        if (input == null) return "";
        Matcher gm = GRAD_TAG.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (gm.find()) {
            gm.appendReplacement(sb, Matcher.quoteReplacement(applyGradient(gm.group(3), gm.group(1), gm.group(2))));
        }
        gm.appendTail(sb);
        return ANGLE_HEX.matcher(sb.toString()).replaceAll("&#$1");
    }

    private static String applyGradient(String text, String hex1, String hex2) {
        int r1 = Integer.parseInt(hex1.substring(1, 3), 16);
        int g1 = Integer.parseInt(hex1.substring(3, 5), 16);
        int b1 = Integer.parseInt(hex1.substring(5, 7), 16);
        int r2 = Integer.parseInt(hex2.substring(1, 3), 16);
        int g2 = Integer.parseInt(hex2.substring(3, 5), 16);
        int b2 = Integer.parseInt(hex2.substring(5, 7), 16);

        StringBuilder fmt = new StringBuilder();
        StringBuilder vis = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ("lmnok".indexOf(code) >= 0) {
                    fmt.append('&').append(code);
                    i++;
                    continue;
                }
            }
            vis.append(c);
        }
        int len = vis.length();
        if (len == 0) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < len; i++) {
            double ratio = len == 1 ? 0.0 : (double) i / (len - 1);
            int r = (int) Math.round(r1 + (r2 - r1) * ratio);
            int g = (int) Math.round(g1 + (g2 - g1) * ratio);
            int b = (int) Math.round(b1 + (b2 - b1) * ratio);
            out.append(String.format("&#%02X%02X%02X", r, g, b)).append(fmt).append(vis.charAt(i));
        }
        return out.toString();
    }

    public static Component comp(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        return LEGACY.deserialize(expandTags(text).replace('§', '&')).decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> compList(List<String> lines) {
        List<Component> out = new ArrayList<>();
        if (lines != null) {
            for (String l : lines) out.add(comp(l));
        }
        return out;
    }

    public static String stripColor(String text) {
        if (text == null) return "";
        String s = expandTags(text);
        s = AMP_HEX.matcher(s).replaceAll("");
        return s.replaceAll("[&§][0-9a-fA-Fk-oK-OrRxX]", "");
    }

    public static String formatNumber(double amount) {
        if (amount >= 1_000_000_000.0) return DEC.format(amount / 1_000_000_000.0) + "B";
        if (amount >= 1_000_000.0) return DEC.format(amount / 1_000_000.0) + "M";
        if (amount >= 1_000.0) return DEC.format(amount / 1_000.0) + "K";
        return DEC.format(amount);
    }

    public static String formatLong(long amount) {
        if (amount >= 1_000_000_000L) return DEC.format(amount / 1_000_000_000.0) + "B";
        if (amount >= 1_000_000L) return DEC.format(amount / 1_000_000.0) + "M";
        if (amount >= 1_000L) return DEC.format(amount / 1_000.0) + "K";
        return String.valueOf(amount);
    }

    public static String formatExactLong(long amount) {
        return DEC.format(amount);
    }

    public static String formatPercent(double value) {
        return PCT.format(value) + "%";
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0L) return "0s";
        long d = seconds / 86400L;
        long h = (seconds % 86400L) / 3600L;
        long m = (seconds % 3600L) / 60L;
        long s = seconds % 60L;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0) sb.append(m).append("m ");
        if (s > 0 || sb.length() == 0) sb.append(s).append("s");
        return sb.toString().trim();
    }

    public static String buildBar(int current, int max, int segments, String fillColor, String emptyColor) {
        int clamped = Math.max(0, Math.min(current, max));
        int filled = max <= 0 ? 0 : (int) Math.round(((double) clamped / max) * segments);
        StringBuilder sb = new StringBuilder("&8[");
        for (int i = 0; i < segments; i++) {
            sb.append(i < filled ? fillColor + "■" : emptyColor + "□");
        }
        sb.append("&8]");
        return sb.toString();
    }

    public static String buildTamMaBar(int tamMa) {
        String color;
        if (tamMa >= 100) color = "&#FF3355";
        else if (tamMa >= 60) color = "&#FF6B6B";
        else if (tamMa >= 20) color = "&#FFA94D";
        else color = "&#48FB6A";
        return buildBar(tamMa, 100, 10, color, "&7");
    }

    public static String buildNgoDaoBar(int ngoDao) {
        String color = ngoDao >= 100 ? "&#FFD700" : "&#55D6FF";
        return buildBar(ngoDao, 100, 10, color, "&7");
    }

    public static String applyPlaceholders(String text, Object... kv) {
        if (text == null) return "";
        if (kv == null || kv.length == 0) return text;
        String out = text;
        for (int i = 0; i + 1 < kv.length; i += 2) {
            out = out.replace("<" + kv[i] + ">", String.valueOf(kv[i + 1]));
        }
        return out;
    }

    public static String safeLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
