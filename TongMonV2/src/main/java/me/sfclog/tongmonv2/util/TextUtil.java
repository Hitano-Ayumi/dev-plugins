package me.sfclog.tongmonv2.util;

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
        String s = input;
        Matcher gm = GRAD_TAG.matcher(s);
        StringBuffer gsb = new StringBuffer();
        while (gm.find()) {
            String startHex = gm.group(1);
            String endHex = gm.group(2);
            String body = gm.group(3);
            gm.appendReplacement(gsb, Matcher.quoteReplacement(applyGradient(body, startHex, endHex)));
        }
        gm.appendTail(gsb);
        s = gsb.toString();
        s = ANGLE_HEX.matcher(s).replaceAll("&#$1");
        return s;
    }

    private static String applyGradient(String text, String hex1, String hex2) {
        int r1 = Integer.parseInt(hex1.substring(1, 3), 16);
        int g1 = Integer.parseInt(hex1.substring(3, 5), 16);
        int b1 = Integer.parseInt(hex1.substring(5, 7), 16);
        int r2 = Integer.parseInt(hex2.substring(1, 3), 16);
        int g2 = Integer.parseInt(hex2.substring(3, 5), 16);
        int b2 = Integer.parseInt(hex2.substring(5, 7), 16);

        StringBuilder prefixFmt = new StringBuilder();
        StringBuilder visible = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ("lmnok".indexOf(code) >= 0) {
                    prefixFmt.append('&').append(code);
                    i++;
                    continue;
                }
            }
            visible.append(c);
        }

        int len = visible.length();
        if (len == 0) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < len; i++) {
            double ratio = (len == 1) ? 0.0 : (double) i / (len - 1);
            int r = (int) Math.round(r1 + (r2 - r1) * ratio);
            int g = (int) Math.round(g1 + (g2 - g1) * ratio);
            int b = (int) Math.round(b1 + (b2 - b1) * ratio);
            out.append(String.format("&#%02X%02X%02X", r, g, b)).append(prefixFmt).append(visible.charAt(i));
        }
        return out.toString();
    }

    public static Component comp(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        String normalized = expandTags(text).replace('§', '&');
        return LEGACY.deserialize(normalized).decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> compList(List<String> lines) {
        List<Component> out = new ArrayList<>();
        if (lines == null) return out;
        for (String line : lines) {
            out.add(comp(line));
        }
        return out;
    }

    public static String legacy(String text) {
        if (text == null) return "";
        String s = expandTags(text);
        Matcher m = AMP_HEX.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String hex = m.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            m.appendReplacement(sb, rep.toString());
        }
        m.appendTail(sb);
        return sb.toString().replace('&', '§');
    }

    public static String stripColor(String text) {
        if (text == null) return "";
        String s = expandTags(text);
        s = AMP_HEX.matcher(s).replaceAll("");
        s = s.replaceAll("[&§][0-9a-fA-Fk-oK-OrRxX]", "");
        return s;
    }

    public static String progressBar(long current, long max, int bars) {
        if (max <= 0) max = 1;
        double pct = Math.min(1.0, Math.max(0.0, (double) current / max));
        int filled = (int) Math.round(pct * bars);
        StringBuilder sb = new StringBuilder("&8[");
        for (int i = 0; i < bars; i++) {
            sb.append(i < filled ? "&#48FB6A■" : "&7■");
        }
        sb.append("&8] &e").append((int) Math.round(pct * 100)).append("%");
        return sb.toString();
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
