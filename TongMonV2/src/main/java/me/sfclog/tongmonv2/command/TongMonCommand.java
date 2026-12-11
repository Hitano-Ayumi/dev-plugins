package me.sfclog.tongmonv2.command;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.manager.ChatManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.model.SectRole;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class TongMonCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of(
            "menu", "setting", "create", "info", "list", "invite", "accept", "join", "leave",
            "kick", "role", "promote", "demote", "transfer", "disband",
            "rename", "tag", "desc", "bank", "vault", "upgrade",
            "buff", "tulinh", "diemdanh", "mission", "shop",
            "chat", "global", "allychat", "ally", "enemy", "neutral", "war", "pvp", "top", "help"
    );

    private final Main plugin;

    public TongMonCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) {
            plugin.getConfigManager().send(sender, "Common.PlayerOnly");
            return true;
        }
        if (!p.hasPermission("tongmonv2.use")) {
            plugin.getConfigManager().send(p, "Common.NoPermission");
            return true;
        }
        if (args.length == 0) {
            plugin.getGuiManager().openMain(p);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu", "setting" -> plugin.getGuiManager().openMain(p);
            case "help" -> { sendHelp(p); p.playSound(p.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.7f, 1.2f); }
            case "top", "list" -> plugin.getGuiManager().openTop(p, 0);
            case "members" -> plugin.getGuiManager().openMembers(p, 0);
            case "upgrade", "dotpha" -> plugin.getGuiManager().openUpgrade(p);
            case "buff", "tamphap" -> plugin.getGuiManager().openBuffs(p);
            case "tulinh" -> plugin.getBuffManager().activateTuLinhTran(p);
            case "diemdanh", "checkin" -> plugin.getMissionManager().checkIn(p);
            case "mission", "nhiemvu" -> plugin.getGuiManager().openMissions(p);
            case "shop", "tangkinhcac" -> plugin.getGuiManager().openShop(p);
            case "pvp", "ff" -> plugin.getWarManager().toggleFriendlyFire(p);

            case "create" -> {
                if (args.length < 2) {
                    p.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                            + "&fDùng: &a/tongmonv2 create <TênTôngMôn> [Tag]"));
                    return true;
                }
                String tag = args.length >= 3 ? args[args.length - 1] : null;
                String name = args.length >= 3
                        ? String.join(" ", Arrays.copyOfRange(args, 1, args.length - 1))
                        : args[1];
                plugin.getSectManager().createSect(p, name, tag);
            }

            case "info" -> {
                Sect target = args.length >= 2
                        ? plugin.getSectManager().findSect(String.join(" ", Arrays.copyOfRange(args, 1, args.length)))
                        : plugin.getSectManager().getSectByPlayer(p.getUniqueId());
                if (target == null) {
                    plugin.getConfigManager().send(p, args.length >= 2 ? "Common.SectNotFound" : "Common.NotInSect",
                            "sect", args.length >= 2 ? args[1] : "");
                    return true;
                }
                sendSectInfo(p, target);
            }

            case "invite", "moi" -> {
                if (args.length < 2) {
                    p.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&fDùng: &a/tongmonv2 invite <NgườiChơi>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    plugin.getConfigManager().send(p, "Common.PlayerNotFound", "player", args[1]);
                    return true;
                }
                plugin.getSectManager().invitePlayer(p, target);
            }

            case "accept" -> {
                String q = args.length >= 2 ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : null;
                plugin.getSectManager().acceptInvite(p, q);
            }

            case "join" -> {
                if (args.length < 2) {
                    plugin.getGuiManager().openTop(p, 0);
                    return true;
                }
                String q = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                Sect s = plugin.getSectManager().findSect(q);
                if (s == null) {
                    plugin.getConfigManager().send(p, "Common.SectNotFound", "sect", q);
                    return true;
                }
                plugin.getSectManager().requestJoin(p, s);
            }

            case "leave", "roi" -> plugin.getSectManager().leaveSect(p);

            case "kick" -> {
                if (args.length < 2) {
                    p.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&fDùng: &a/tongmonv2 kick <Tên>"));
                    return true;
                }
                UUID targetUuid = findMemberUuid(p, args[1]);
                if (targetUuid == null) {
                    plugin.getConfigManager().send(p, "Common.PlayerNotFound", "player", args[1]);
                    return true;
                }
                plugin.getSectManager().kickMember(p, targetUuid);
            }

            case "role" -> {
                if (args.length < 3) {
                    p.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                            + "&fDùng: &a/tongmon role <Tên> <PHO_TONG_CHU|TRUONG_LAO|NOI_MON|NGOAI_MON>"));
                    return true;
                }
                Sect sect = plugin.getSectManager().getSectByPlayer(p.getUniqueId());
                if (sect == null) { plugin.getConfigManager().send(p, "Common.NotInSect"); return true; }
                SectMember actorM = sect.getMember(p.getUniqueId());
                if (actorM == null || !actorM.getRole().canManageRoles()) { plugin.getConfigManager().send(p, "Common.NoRolePerm"); return true; }
                UUID targetUuid = findMemberUuid(p, args[1]);
                if (targetUuid == null) { plugin.getConfigManager().send(p, "Common.PlayerNotFound", "player", args[1]); return true; }
                SectMember targetM = sect.getMember(targetUuid);
                SectRole newRole = SectRole.parse(args[2], null);
                if (newRole == null || newRole == SectRole.TONG_CHU || newRole.getWeight() >= actorM.getRole().getWeight()
                        || targetM.getRole().getWeight() >= actorM.getRole().getWeight()) {
                    plugin.getConfigManager().send(p, "Common.NoRolePerm");
                    return true;
                }
                targetM.setRole(newRole);
                plugin.getSectManager().save(sect);
                plugin.getSectManager().broadcastSect(sect,
                        plugin.getConfigManager().formatLang("Member.Promoted", "player", targetM.getName(), "role", newRole.getPrefix()),
                        Sound.ENTITY_VILLAGER_TRADE);
            }

            case "promote", "thangchuc" -> {
                if (args.length < 2) return true;
                UUID targetUuid = findMemberUuid(p, args[1]);
                if (targetUuid == null) { plugin.getConfigManager().send(p, "Common.PlayerNotFound", "player", args[1]); return true; }
                plugin.getSectManager().promoteMember(p, targetUuid);
            }

            case "demote", "giangchuc" -> {
                if (args.length < 2) return true;
                UUID targetUuid = findMemberUuid(p, args[1]);
                if (targetUuid == null) { plugin.getConfigManager().send(p, "Common.PlayerNotFound", "player", args[1]); return true; }
                plugin.getSectManager().demoteMember(p, targetUuid);
            }

            case "transfer", "truyenvi" -> {
                if (args.length < 2) return true;
                UUID targetUuid = findMemberUuid(p, args[1]);
                if (targetUuid == null) { plugin.getConfigManager().send(p, "Common.PlayerNotFound", "player", args[1]); return true; }
                plugin.getSectManager().transferLeadership(p, targetUuid);
            }

            case "disband", "giaitan" -> {
                Sect sect = plugin.getSectManager().getSectByPlayer(p.getUniqueId());
                if (sect == null) { plugin.getConfigManager().send(p, "Common.NotInSect"); return true; }
                if (!sect.getLeaderUuid().equals(p.getUniqueId())) { plugin.getConfigManager().send(p, "Common.NoRolePerm"); return true; }
                if (args.length >= 2 && args[1].equalsIgnoreCase("confirm")) {
                    plugin.getSectManager().disbandSect(sect, p.getName());
                } else {
                    p.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                            + "&#FF8FA3⚠ &fGõ &c/tongmonv2 disband confirm &fđể xác nhận giải tán vĩnh viễn Tông Môn!"));
                }
            }

            case "rename" -> {
                if (args.length < 2) return true;
                plugin.getSectManager().renameSect(p, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }

            case "tag" -> {
                if (args.length < 2) return true;
                plugin.getSectManager().changeTag(p, args[1]);
            }

            case "desc" -> {
                Sect sect = plugin.getSectManager().getSectByPlayer(p.getUniqueId());
                if (sect == null) { plugin.getConfigManager().send(p, "Common.NotInSect"); return true; }
                SectMember m = sect.getMember(p.getUniqueId());
                if (m == null || !m.getRole().canEditInfo()) { plugin.getConfigManager().send(p, "Common.NoRolePerm"); return true; }
                if (args.length < 2) return true;
                sect.setDescription(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                plugin.getSectManager().save(sect);
                p.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&#9BE8B0✔ &fĐã cập nhật mô tả Tông Môn!"));
            }

            case "bank", "quy" -> handleBankCmd(p, args);

            case "vault", "kho" -> {
                int page = 1;
                if (args.length >= 2) {
                    try { page = Integer.parseInt(args[1]); } catch (NumberFormatException ignored) {}
                }
                plugin.getVaultManager().openVault(p, page);
            }

            case "global", "chattong", "public" -> plugin.getChatManager().setPublicMode(p);

            case "chat", "c" -> {
                if (args.length == 1) {
                    plugin.getChatManager().toggleMode(p, ChatManager.ChatMode.SECT);
                } else {
                    plugin.getChatManager().sendSectMessage(p, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                }
            }

            case "allychat", "ac" -> {
                if (args.length == 1) {
                    plugin.getChatManager().toggleMode(p, ChatManager.ChatMode.ALLY);
                } else {
                    plugin.getChatManager().sendAllyMessage(p, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                }
            }

            case "ally", "lienminh" -> {
                if (args.length < 2) { plugin.getGuiManager().openDiplomacy(p); return true; }
                Sect target = plugin.getSectManager().findSect(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                if (target == null) { plugin.getConfigManager().send(p, "Common.SectNotFound", "sect", args[1]); return true; }
                plugin.getWarManager().requestOrAcceptAlly(p, target);
            }

            case "enemy", "doidich" -> {
                if (args.length < 2) { plugin.getGuiManager().openDiplomacy(p); return true; }
                Sect target = plugin.getSectManager().findSect(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                if (target == null) { plugin.getConfigManager().send(p, "Common.SectNotFound", "sect", args[1]); return true; }
                plugin.getWarManager().setEnemy(p, target);
            }

            case "neutral", "trunglap" -> {
                if (args.length < 2) { plugin.getGuiManager().openDiplomacy(p); return true; }
                Sect target = plugin.getSectManager().findSect(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                if (target == null) { plugin.getConfigManager().send(p, "Common.SectNotFound", "sect", args[1]); return true; }
                plugin.getWarManager().setNeutral(p, target);
            }

            case "war", "chien" -> {
                if (args.length < 2) { plugin.getGuiManager().openDiplomacy(p); return true; }
                if (args[1].equalsIgnoreCase("accept") && args.length >= 3) {
                    String q = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                    Sect attacker = plugin.getSectManager().findSect(q);
                    if (attacker == null) { plugin.getConfigManager().send(p, "Common.SectNotFound", "sect", q); return true; }
                    plugin.getWarManager().acceptWar(p, attacker);
                } else {
                    String q = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                    Sect target = plugin.getSectManager().findSect(q);
                    if (target == null) { plugin.getConfigManager().send(p, "Common.SectNotFound", "sect", q); return true; }
                    plugin.getWarManager().challengeWar(p, target);
                }
            }

            default -> sendHelp(p);
        }
        return true;
    }

    private void handleBankCmd(Player p, String[] args) {
        if (args.length < 4) {
            plugin.getGuiManager().openBank(p);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        String curr = args[2].toLowerCase(Locale.ROOT);
        try {
            if (action.equals("deposit") || action.equals("nap")) {
                if (curr.equals("money") || curr.equals("tien")) {
                    plugin.getSectManager().depositMoney(p, Double.parseDouble(args[3]));
                } else if (curr.equals("linhthach") || curr.equals("lt")) {
                    plugin.getSectManager().depositLinhThach(p, Long.parseLong(args[3]));
                }
            } else if (action.equals("withdraw") || action.equals("rut")) {
                if (curr.equals("money") || curr.equals("tien")) {
                    plugin.getSectManager().withdrawMoney(p, Double.parseDouble(args[3]));
                } else if (curr.equals("linhthach") || curr.equals("lt")) {
                    plugin.getSectManager().withdrawLinhThach(p, Long.parseLong(args[3]));
                }
            }
        } catch (NumberFormatException ex) {
            plugin.getConfigManager().send(p, "Common.InvalidNumber");
        }
    }

    private UUID findMemberUuid(Player actor, String name) {
        Sect sect = plugin.getSectManager().getSectByPlayer(actor.getUniqueId());
        if (sect == null) return null;
        for (SectMember m : sect.getMembers().values()) {
            if (m.getName().equalsIgnoreCase(name)) return m.getUuid();
        }
        return null;
    }

    private void sendSectInfo(Player p, Sect s) {
        var lv = plugin.getConfigManager().getLevel(s.getLevel());
        p.playSound(p.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.75f, 1.2f);
        p.sendMessage(TextUtil.comp("&8&m------------------------------------------"));
        p.sendMessage(TextUtil.comp(" <grad:#48FB6A:#A6FB8C>&l✦ TÔNG MÔN: " + s.getName() + " [" + s.getTag() + "] ✦</grad>"));
        p.sendMessage(TextUtil.comp(" &7" + s.getDescription()));
        p.sendMessage(TextUtil.comp(" &#67E8F9▸ &7Tông Chủ: &#FFD700" + s.getLeaderName() + " &8| &7Cấp: &e" + s.getLevel() + " &8(" + lv.name() + "&8)"));
        p.sendMessage(TextUtil.comp(" &#67E8F9▸ &7Chiến Lực: &#FF8FA3" + TextUtil.formatLong(s.getPower()) + " &8| &7Thành Viên: &a"
                + plugin.getSectManager().countOnline(s) + "&7/" + s.getMembers().size() + "/" + plugin.getSectManager().getMaxMembers(s)));
        p.sendMessage(TextUtil.comp(" &#67E8F9▸ &7Tông Khố: &a" + TextUtil.formatMoney(s.getBankMoney()) + "$ &8| &#8CC9FB" + s.getBankLinhThach() + " Linh Thạch"));
        p.sendMessage(TextUtil.comp("&8&m------------------------------------------"));
    }

    private void sendHelp(Player p) {
        p.sendMessage(TextUtil.comp("&8&m--------------&r <grad:#48FB6A:#A6FB8C>&l✦ TÔNG MÔN TU TIÊN ✦</grad> &8&m--------------"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon &8(&7hoặc /tm&8) &8- &fMở giao diện Tông Môn"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon create <Tên> [Tag] &8- &fKhai Sơn Lập Phái"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon invite/accept/join/leave/kick/role &8- &fQuản lý đệ tử"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon bank [nap|rut] [tien|lt] <số> &8- &fTông Khố & Sao kê"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon vault [1-3] &8- &fKho Tông Môn dùng chung"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon upgrade | buff | tulinh &8- &fĐột phá & Tâm Pháp"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon diemdanh | mission | shop &8- &fHoạt động & Tàng Kinh Các"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon chat | global | allychat &8- &fChuyển Chat Tông / Chat Tổng"));
        p.sendMessage(TextUtil.comp(" &#48FB6A/tongmon ally | enemy | war | pvp | top &8- &fNgoại giao & Tông Môn Chiến"));
        p.sendMessage(TextUtil.comp("&8&m----------------------------------------------"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            return SUBS.stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String pref = args[1].toLowerCase(Locale.ROOT);
            if (List.of("invite").contains(sub)) {
                return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                        .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(pref)).toList();
            }
            if (List.of("kick", "promote", "demote", "transfer").contains(sub) && sender instanceof Player p) {
                Sect s = plugin.getSectManager().getSectByPlayer(p.getUniqueId());
                if (s != null) {
                    return s.getMembers().values().stream().map(SectMember::getName)
                            .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(pref)).toList();
                }
            }
            if (List.of("info", "join", "accept", "ally", "enemy", "neutral", "war").contains(sub)) {
                List<String> out = new ArrayList<>();
                if (sub.equals("war") && "accept".startsWith(pref)) out.add("accept");
                for (Sect s : plugin.getSectManager().getAllSects()) {
                    if (s.getName().toLowerCase(Locale.ROOT).startsWith(pref)) out.add(s.getName());
                }
                return out;
            }
            if (sub.equals("bank")) {
                return List.of("nap", "rut").stream().filter(s -> s.startsWith(pref)).toList();
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("bank")) {
            return List.of("tien", "lt");
        }
        return List.of();
    }
}
