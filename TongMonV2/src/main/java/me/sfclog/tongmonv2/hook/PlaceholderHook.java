package me.sfclog.tongmonv2.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class PlaceholderHook extends PlaceholderExpansion {

    private final Main plugin;

    public PlaceholderHook(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "tongmonv2";
    }

    @Override
    public @NotNull String getAuthor() {
        return "SMP-Dev";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase();

        // Top placeholders: top_name_1 .. top_name_10, top_power_1 .., top_level_1 ..
        if (key.startsWith("top_")) {
            String[] parts = key.split("_");
            if (parts.length == 3) {
                try {
                    int idx = Integer.parseInt(parts[2]) - 1;
                    List<Sect> top = plugin.getSectManager().getTopByPower();
                    if (idx < 0 || idx >= top.size()) return "---";
                    Sect s = top.get(idx);
                    return switch (parts[1]) {
                        case "name" -> s.getName();
                        case "tag" -> s.getTag();
                        case "power" -> TextUtil.formatLong(s.getPower());
                        case "level" -> String.valueOf(s.getLevel());
                        case "leader" -> s.getLeaderName();
                        default -> "";
                    };
                } catch (NumberFormatException ignored) {
                    return "";
                }
            }
            return "";
        }

        if (player == null) return "";
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) {
            return switch (key) {
                case "name" -> "Chưa có";
                case "tag", "tag_formatted", "role_prefix" -> "";
                case "role" -> "Tán Tu";
                case "level", "power", "exp", "exp_next", "contribution", "members_online", "members_total", "members_max", "bank_money", "bank_linhthach" -> "0";
                case "tier" -> "Tán Tu";
                default -> "";
            };
        }

        SectMember member = sect.getMember(player.getUniqueId());
        ConfigManager.LevelSpec lv = plugin.getConfigManager().getLevel(sect.getLevel());
        ConfigManager.LevelSpec nextLv = plugin.getConfigManager().getNextLevel(sect.getLevel());

        return switch (key) {
            case "name" -> sect.getName();
            case "tag" -> sect.getTag();
            case "tag_formatted" -> TextUtil.legacy("&8[&#48FB6A" + sect.getTag() + "&8] ");
            case "role" -> member != null ? member.getRole().getDisplayName() : "Tán Tu";
            case "role_prefix" -> member != null ? TextUtil.legacy(member.getRole().getPrefix()) : "";
            case "level" -> String.valueOf(sect.getLevel());
            case "tier" -> TextUtil.legacy(lv.name());
            case "power" -> TextUtil.formatLong(sect.getPower());
            case "exp" -> TextUtil.formatLong(sect.getExp());
            case "exp_next" -> nextLv != null ? TextUtil.formatLong(nextLv.requiredExp()) : "MAX";
            case "contribution" -> member != null ? TextUtil.formatLong(member.getContribution()) : "0";
            case "members_online" -> String.valueOf(plugin.getSectManager().countOnline(sect));
            case "members_total" -> String.valueOf(sect.getMembers().size());
            case "members_max" -> String.valueOf(plugin.getSectManager().getMaxMembers(sect));
            case "bank_money" -> TextUtil.formatMoney(sect.getBankMoney());
            case "bank_linhthach" -> TextUtil.formatLong(sect.getBankLinhThach());
            case "war_wins" -> String.valueOf(sect.getWarWins());
            default -> "";
        };
    }
}
