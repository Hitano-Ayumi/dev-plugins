package me.sfclog.tutiendokiep.command;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.dokiep.RateCalculator;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Admin command: /tdk reload | info <player> | set tamma|ngodao <player> <num> | clear cooldown|tamma|ngodao|all <player>
 */
public class DoKiepAdminCommand implements CommandExecutor, TabCompleter {

    private static final List<String> ROOT_SUBS = List.of("reload", "info", "set", "clear");
    private final Main plugin;

    public DoKiepAdminCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("tutiendokiep.admin")) {
            plugin.getMessagesConfig().send(sender, "common.no_permission");
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reloadAllConfigs();
                plugin.getMessagesConfig().send(sender, "admin.reloaded");
            }
            case "info" -> {
                if (args.length < 2) {
                    sender.sendMessage(FormatUtils.comp(plugin.getMessagesConfig().prefix() + "&fDùng: &e/tdk info <player>"));
                    return true;
                }
                OfflinePlayer target = resolvePlayer(args[1]);
                if (target == null) {
                    plugin.getMessagesConfig().send(sender, "common.player_not_found", "player", args[1]);
                    return true;
                }
                DoKiepProfile profile = plugin.getProfileManager().get(target.getUniqueId());
                Player online = target.isOnline() ? target.getPlayer() : null;
                double penalty = plugin.getMainConfig().getLinhKhiPenaltyPercent(profile.tamMa);

                sender.sendMessage(FormatUtils.comp("&8&m--------&r &#48FB6A&lTuTienDoKiep Info: &e" + target.getName() + " &8&m--------"));
                if (online != null) {
                    RateCalculator.RateBreakdown rb = plugin.getDoKiepService().calculateRate(online, profile);
                    sender.sendMessage(FormatUtils.comp(" &7• Cảnh Giới: " + plugin.getTuTienHook().getRealmDisplayName(online)
                            + " &8(weight=" + plugin.getTuTienHook().getRealmWeight(online) + ")"));
                    sender.sendMessage(FormatUtils.comp(" &7• Linh Khí: &b" + FormatUtils.formatExactLong(plugin.getTuTienHook().getLinhKhi(online))
                            + " &8| &7Tỉ lệ Độ Kiếp: &a" + FormatUtils.formatPercent(rb.finalRate())));
                }
                sender.sendMessage(FormatUtils.comp(" &7• Tâm Ma: &c" + profile.tamMa + "/100 &8(Phạt Linh Khí: &c-" + FormatUtils.formatPercent(penalty) + "&8)"));
                sender.sendMessage(FormatUtils.comp(" &7• Ngộ Đạo: &b" + profile.ngoDao + "/100"));
                sender.sendMessage(FormatUtils.comp(" &7• Đạo Thương: " + (profile.isOnDaoThuong()
                        ? "&c" + FormatUtils.formatDuration(profile.getRemainingDaoThuongSec())
                        + " &8(Đã rút lượt: " + (profile.cooldownReducedThisCycle ? "&cCó" : "&aChưa") + "&8)"
                        : "&aKhông có")));
                sender.sendMessage(FormatUtils.comp(" &7• Bảo Hộ đang bật: &e" + (profile.activeProtectionId != null ? profile.activeProtectionId : "Không có")));
                sender.sendMessage(FormatUtils.comp(" &7• Lịch sử: &a" + profile.totalSuccess + " thành công &8| &c" + profile.totalFail + " thất bại"));
                sender.sendMessage(FormatUtils.comp("&8&m----------------------------------------------"));
            }
            case "set" -> {
                if (args.length < 4) {
                    sender.sendMessage(FormatUtils.comp(plugin.getMessagesConfig().prefix() + "&fDùng: &e/tdk set <tamma|ngodao> <player> <0-100>"));
                    return true;
                }
                String stat = args[1].toLowerCase(Locale.ROOT);
                OfflinePlayer target = resolvePlayer(args[2]);
                if (target == null) {
                    plugin.getMessagesConfig().send(sender, "common.player_not_found", "player", args[2]);
                    return true;
                }
                int value;
                try {
                    value = Integer.parseInt(args[3]);
                } catch (NumberFormatException ex) {
                    plugin.getMessagesConfig().send(sender, "common.invalid_number");
                    return true;
                }
                DoKiepProfile profile = plugin.getProfileManager().get(target.getUniqueId());
                Player online = target.isOnline() ? target.getPlayer() : null;
                if (stat.equals("tamma")) {
                    plugin.getTammaService().setTamMa(online, profile, value);
                    plugin.getMessagesConfig().send(sender, "admin.set_success",
                            "stat", "Tâm Ma", "player", target.getName(), "value", profile.tamMa);
                } else if (stat.equals("ngodao")) {
                    plugin.getTammaService().setNgoDao(online, profile, value);
                    plugin.getMessagesConfig().send(sender, "admin.set_success",
                            "stat", "Ngộ Đạo", "player", target.getName(), "value", profile.ngoDao);
                } else {
                    sender.sendMessage(FormatUtils.comp(plugin.getMessagesConfig().prefix() + "&cChỉ hỗ trợ &etamma &choặc &engodao&c!"));
                }
            }
            case "clear" -> {
                if (args.length < 3) {
                    sender.sendMessage(FormatUtils.comp(plugin.getMessagesConfig().prefix() + "&fDùng: &e/tdk clear <cooldown|tamma|ngodao|all> <player>"));
                    return true;
                }
                String mode = args[1].toLowerCase(Locale.ROOT);
                OfflinePlayer target = resolvePlayer(args[2]);
                if (target == null) {
                    plugin.getMessagesConfig().send(sender, "common.player_not_found", "player", args[2]);
                    return true;
                }
                DoKiepProfile profile = plugin.getProfileManager().get(target.getUniqueId());
                Player online = target.isOnline() ? target.getPlayer() : null;
                switch (mode) {
                    case "cooldown", "daothuong" -> {
                        plugin.getDaoThuongService().clearCooldown(profile);
                        plugin.getMessagesConfig().send(sender, "admin.clear_success", "type", "Đạo Thương", "player", target.getName());
                    }
                    case "tamma" -> {
                        plugin.getTammaService().setTamMa(online, profile, 0);
                        plugin.getMessagesConfig().send(sender, "admin.clear_success", "type", "Tâm Ma", "player", target.getName());
                    }
                    case "ngodao" -> {
                        plugin.getTammaService().setNgoDao(online, profile, 0);
                        plugin.getMessagesConfig().send(sender, "admin.clear_success", "type", "Ngộ Đạo", "player", target.getName());
                    }
                    case "all" -> {
                        plugin.getDaoThuongService().clearCooldown(profile);
                        plugin.getTammaService().setTamMa(online, profile, 0);
                        plugin.getTammaService().setNgoDao(online, profile, 0);
                        profile.activeProtectionId = null;
                        plugin.getProfileManager().saveAsync(profile);
                        plugin.getMessagesConfig().send(sender, "admin.clear_success", "type", "Toàn bộ trạng thái Độ Kiếp", "player", target.getName());
                    }
                    default -> sender.sendMessage(FormatUtils.comp(plugin.getMessagesConfig().prefix()
                            + "&cDùng: &ecooldown | tamma | ngodao | all"));
                }
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private OfflinePlayer resolvePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) return cached;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().equalsIgnoreCase(name)) return p;
        }
        return null;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(FormatUtils.comp("&8&m--------&r &#48FB6A&lQuản Trị TuTienDoKiep &8&m--------"));
        sender.sendMessage(FormatUtils.comp(" &8• &e/tdk reload &7- Tải lại cả 4 file config"));
        sender.sendMessage(FormatUtils.comp(" &8• &e/tdk info <player> &7- Xem Tâm Ma, Ngộ Đạo, Đạo Thương"));
        sender.sendMessage(FormatUtils.comp(" &8• &e/tdk set <tamma|ngodao> <player> <0-100>"));
        sender.sendMessage(FormatUtils.comp(" &8• &e/tdk clear <cooldown|tamma|ngodao|all> <player>"));
        sender.sendMessage(FormatUtils.comp("&8&m------------------------------------------"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("tutiendokiep.admin")) return List.of();
        if (args.length == 1) {
            return filter(ROOT_SUBS, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "info" -> filter(onlineNames(), args[1]);
                case "set" -> filter(List.of("tamma", "ngodao"), args[1]);
                case "clear" -> filter(List.of("cooldown", "tamma", "ngodao", "all"), args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3 && (sub.equals("set") || sub.equals("clear"))) {
            return filter(onlineNames(), args[2]);
        }
        if (args.length == 4 && sub.equals("set")) {
            return filter(List.of("0", "20", "50", "80", "100"), args[3]);
        }
        return List.of();
    }

    private List<String> onlineNames() {
        List<String> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) list.add(p.getName());
        return list;
    }

    private List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(p)).toList();
    }
}
