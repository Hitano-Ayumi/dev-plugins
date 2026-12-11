package me.sfclog.tutienwar.command;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class WarCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of("menu", "challenge", "accept", "top", "history", "help");
    private final Main plugin;

    public WarCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.getLang().send(sender, "Common.PlayerOnly");
            return true;
        }
        if (!p.hasPermission("tutienwar.use") || !plugin.getLang().isAllowedParticipant(p)) {
            plugin.getLang().send(p, "Common.NoPermission");
            return true;
        }
        if (args.length == 0) {
            plugin.getMenuManager().openMain(p);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu" -> plugin.getMenuManager().openMain(p);
            case "top" -> plugin.getMenuManager().openTopGuilds(p, 0);
            case "history", "mvp" -> plugin.getMenuManager().openHistoryAndKillers(p);
            case "challenge", "thachdau" -> {
                if (args.length < 2) {
                    plugin.getMenuManager().openDuelList(p, 0);
                    return true;
                }
                double wagerMoney = 0.0;
                long wagerLt = 0L;
                int nameEnd = args.length;
                if (args.length >= 4 && isNum(args[args.length - 1]) && isNum(args[args.length - 2])) {
                    wagerMoney = Double.parseDouble(args[args.length - 2]);
                    wagerLt = Long.parseLong(args[args.length - 1]);
                    nameEnd = args.length - 2;
                } else if (args.length >= 3 && isNum(args[args.length - 1])) {
                    wagerMoney = Double.parseDouble(args[args.length - 1]);
                    nameEnd = args.length - 1;
                }
                String query = String.join(" ", Arrays.copyOfRange(args, 1, nameEnd));
                GuildData target = plugin.getTuTienBridge().findGuild(query);
                if (target == null) {
                    plugin.getLang().send(p, "Common.GuildNotFound", "guild", query);
                    return true;
                }
                plugin.getWarManager().sendDuelChallenge(p, target, wagerMoney, wagerLt);
            }
            case "accept", "chapnhan" -> {
                if (args.length < 2) {
                    p.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&fDùng: &a/tmwar accept <TênTôngMôn>"));
                    return true;
                }
                String query = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                GuildData attacker = plugin.getTuTienBridge().findGuild(query);
                if (attacker == null) {
                    plugin.getLang().send(p, "Common.GuildNotFound", "guild", query);
                    return true;
                }
                plugin.getWarManager().acceptDuelChallenge(p, attacker);
            }
            default -> {
                p.sendMessage(TextUtil.comp("&8&m------------&r <grad:#FF8FA3:#FFD700>&l⚔ TÔNG MÔN CHIẾN ⚔</grad> &8&m------------"));
                p.sendMessage(TextUtil.comp(" &#48FB6A/tmwar &8- &fMở Trung Tâm Tông Môn Chiến"));
                p.sendMessage(TextUtil.comp(" &#48FB6A/tmwar challenge <TôngMôn> [TiềnCược] [LinhThạch] &8- &fGửi Chiến Thư 1v1"));
                p.sendMessage(TextUtil.comp(" &#48FB6A/tmwar accept <TôngMôn> &8- &fChấp nhận Chiến Thư 1v1"));
                p.sendMessage(TextUtil.comp(" &#48FB6A/tmwar top | history &8- &fThiên Bảng Chiến Lực & BXH Sát Thủ"));
                p.sendMessage(TextUtil.comp("&8&m----------------------------------------------"));
            }
        }
        return true;
    }

    private boolean isNum(String s) {
        try { Double.parseDouble(s); return true; } catch (NumberFormatException e) { return false; }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            return SUBS.stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("challenge") || args[0].equalsIgnoreCase("accept"))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            return plugin.getTuTienBridge().getAllGuilds().stream()
                    .map(g -> plugin.getTuTienBridge().cleanName(g))
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(pref))
                    .toList();
        }
        return List.of();
    }
}
