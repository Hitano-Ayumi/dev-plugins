package me.sfclog.tongmonv2.command;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectWar;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TongMonAdminCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of(
            "reload", "migrate", "setlevel", "giveexp", "addbank", "disband", "forceendwar", "info"
    );

    private final Main plugin;

    public TongMonAdminCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("tongmonv2.admin")) {
            plugin.getConfigManager().send(sender, "Common.NoPermission");
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                    + "&fLệnh Admin: &e/tmv2admin <reload|migrate|setlevel|giveexp|addbank|disband|forceendwar|info>"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.getConfigManager().loadAll();
                plugin.getBuffManager().applyAllOnline();
                plugin.getConfigManager().send(sender, "Common.Reloaded");
            }
            case "migrate" -> {
                int count = plugin.getSectManager().migrateFromTuTienCore();
                sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                        + "&#9BE8B0✔ &fĐã nhập thành công &e" + count + " &fTông Môn từ &bTuTienCore/tongmon/ &fsang TongMonV2!"));
            }
            case "info" -> {
                sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                        + "&fTổng Tông Môn: &a" + plugin.getSectManager().getAllSects().size()
                        + " &8| &fStorage: &b" + (plugin.getStorage().isUsingBaseData() ? "ProtocolBaseData (SQLite WAL)" : "Local JSON")
                        + " &8| &fTuTienCore Hook: " + (plugin.getTuTienHook().isReady() ? "&aOK" : "&cOFF")
                        + " &8| &fProtocolScore2: " + (plugin.getScoreHook().isReady() ? "&aOK" : "&cOFF")
                        + " &8| &fVault: " + (plugin.getVaultHook().isReady() ? "&aOK" : "&cOFF")));
            }
            case "setlevel" -> {
                if (args.length < 3) return true;
                Sect s = plugin.getSectManager().findSect(args[1]);
                if (s == null) { plugin.getConfigManager().send(sender, "Common.SectNotFound", "sect", args[1]); return true; }
                try {
                    int lv = Math.max(1, Math.min(plugin.getConfigManager().getMaxLevel(), Integer.parseInt(args[2])));
                    s.setLevel(lv);
                    plugin.getSectManager().save(s);
                    sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                            + "&#9BE8B0✔ &fĐã đặt cấp Tông Môn &a" + s.getName() + " &fthành &eCấp " + lv));
                } catch (NumberFormatException ignored) {
                    plugin.getConfigManager().send(sender, "Common.InvalidNumber");
                }
            }
            case "giveexp" -> {
                if (args.length < 3) return true;
                Sect s = plugin.getSectManager().findSect(args[1]);
                if (s == null) { plugin.getConfigManager().send(sender, "Common.SectNotFound", "sect", args[1]); return true; }
                try {
                    long exp = Long.parseLong(args[2]);
                    s.addExp(exp);
                    plugin.getSectManager().save(s);
                    sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                            + "&#9BE8B0✔ &fĐã cộng &b" + exp + " EXP &fcho Tông Môn &a" + s.getName()));
                } catch (NumberFormatException ignored) {
                    plugin.getConfigManager().send(sender, "Common.InvalidNumber");
                }
            }
            case "addbank" -> {
                if (args.length < 4) {
                    sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&fDùng: &e/tmv2admin addbank <Tag/Tên> <money|lt> <số>"));
                    return true;
                }
                Sect s = plugin.getSectManager().findSect(args[1]);
                if (s == null) { plugin.getConfigManager().send(sender, "Common.SectNotFound", "sect", args[1]); return true; }
                try {
                    if (args[2].equalsIgnoreCase("money") || args[2].equalsIgnoreCase("tien")) {
                        double m = Double.parseDouble(args[3]);
                        s.setBankMoney(s.getBankMoney() + m);
                    } else {
                        long lt = Long.parseLong(args[3]);
                        s.setBankLinhThach(s.getBankLinhThach() + lt);
                    }
                    plugin.getSectManager().save(s);
                    sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                            + "&#9BE8B0✔ &fĐã cộng quỹ cho Tông Môn &a" + s.getName()));
                } catch (NumberFormatException ignored) {
                    plugin.getConfigManager().send(sender, "Common.InvalidNumber");
                }
            }
            case "disband" -> {
                if (args.length < 2) return true;
                Sect s = plugin.getSectManager().findSect(args[1]);
                if (s == null) { plugin.getConfigManager().send(sender, "Common.SectNotFound", "sect", args[1]); return true; }
                plugin.getSectManager().disbandSect(s, sender.getName());
                sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&#9BE8B0✔ &fĐã giải tán Tông Môn &e" + s.getName()));
            }
            case "forceendwar" -> {
                int ended = 0;
                for (SectWar w : new ArrayList<>(plugin.getWarManager().getActiveWars())) {
                    plugin.getWarManager().endWar(w, false);
                    ended++;
                }
                sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                        + "&#9BE8B0✔ &fĐã kết thúc cưỡng chế &e" + ended + " &ftrận Tông Môn Chiến."));
            }
            default -> sender.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&cLệnh không hợp lệ!"));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("tongmonv2.admin")) return List.of();
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            return SUBS.stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2 && List.of("setlevel", "giveexp", "addbank", "disband").contains(args[0].toLowerCase(Locale.ROOT))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            return plugin.getSectManager().getAllSects().stream().map(Sect::getTag)
                    .filter(t -> t.toLowerCase(Locale.ROOT).startsWith(pref)).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("addbank")) {
            return List.of("money", "lt");
        }
        return List.of();
    }
}
