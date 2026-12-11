package me.sfclog.tutienwar.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final Pattern GRAD_TAG = Pattern.compile("<grad:(#[0-9a-fA-F]{6}):(#[0-9a-fA-F]{6})>(.*?)</grad>");
    private static final Pattern AMP_HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern ANGLE_HEX = Pattern.compile("<#([0-9a-fA-F]{6})>");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();
    private static final DecimalFormat DEC = new DecimalFormat("#,##0.##");

    private TextUtil() {}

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

    public static String formatMoney(double amount) {
        if (amount >= 1_000_000_000) return DEC.format(amount / 1_000_000_000.0) + "B";
        if (amount >= 1_000_000) return DEC.format(amount / 1_000_000.0) + "M";
        if (amount >= 1_000) return DEC.format(amount / 1_000.0) + "K";
        return DEC.format(amount);
    }

    public static String formatLong(long value) {
        if (value >= 1_000_000_000L) return DEC.format(value / 1_000_000_000.0) + "B";
        if (value >= 1_000_000L) return DEC.format(value / 1_000_000.0) + "M";
        if (value >= 1_000L) return DEC.format(value / 1_000.0) + "K";
        return String.valueOf(value);
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0) return "0s";
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append("h ");
        if (m > 0 || h > 0) sb.append(m).append("m ");
        sb.append(s).append("s");
        return sb.toString().trim();
    }
}
