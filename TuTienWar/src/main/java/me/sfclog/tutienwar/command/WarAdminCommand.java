package me.sfclog.tutienwar.command;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.manager.OverlordBuffManager;
import me.sfclog.tutienwar.manager.OverlordBuffManager.AuraStyle;
import me.sfclog.tutienwar.manager.WarEventManager;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.util.TextUtil;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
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
import java.util.Map;

public class WarAdminCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBS = List.of(
            "start", "stop", "reload", "overlord", "aura", "clearkills", "resetdata",
            "setzone", "setffa", "sethotzone", "debug", "info"
    );
    private final Main plugin;

    public WarAdminCommand(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("tutienwar.admin")) {
            plugin.getLang().send(sender, "Common.NoPermission");
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "start" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&fDùng: &e/tmwaradmin start <capture|ffa> [giây]"));
                    return true;
                }
                long customSec = 0L;
                if (args.length >= 3) {
                    try { customSec = Long.parseLong(args[2]); } catch (NumberFormatException ignored) {}
                }
                boolean ok;
                if (args[1].equalsIgnoreCase("capture") || args[1].equalsIgnoreCase("koth")) {
                    ok = plugin.getWarManager().startCapture(null, customSec);
                } else if (args[1].equalsIgnoreCase("ffa") || args[1].equalsIgnoreCase("loanchien")) {
                    ok = plugin.getWarManager().startFFA(customSec);
                } else {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&cChế độ không hợp lệ! Dùng &ecapture &choặc &effa&c."));
                    return true;
                }
                if (!ok) plugin.getLang().send(sender, "Event.AlreadyRunning");
            }
            case "stop" -> {
                boolean award = args.length >= 2 && args[1].equalsIgnoreCase("award");
                plugin.getWarManager().stopServerEvent(award);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#9BE8B0✔ &fĐã kết thúc sự kiện Tông Môn Chiến (" + (award ? "có phát thưởng" : "hủy không thưởng") + ")."));
            }
            case "overlord" -> {
                if (args.length < 2 || args[1].equalsIgnoreCase("clear")) {
                    plugin.getOverlordBuffManager().clearOverlord();
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#9BE8B0✔ &fĐã gỡ Buff Bá Chủ hiện tại."));
                } else {
                    GuildData g = plugin.getTuTienBridge().findGuild(args[1]);
                    if (g == null) { plugin.getLang().send(sender, "Common.GuildNotFound", "guild", args[1]); return true; }
                    plugin.getOverlordBuffManager().setOverlord(g);
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#9BE8B0✔ &fĐã trao danh hiệu & Buff Bá Chủ cho &a" + plugin.getTuTienBridge().cleanName(g)));
                }
            }
            case "aura" -> handleAura(sender, args);
            case "clearkills" -> handleClearKills(sender, args);
            case "resetdata" -> handleResetData(sender, args);
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getLang().load();
                plugin.getOverlordBuffManager().restartAuraTask();
                plugin.getOverlordBuffManager().refreshAllOnline();
                plugin.getLang().send(sender, "Common.Reloaded");
            }
            case "setzone" -> {
                if (!(sender instanceof Player p)) { plugin.getLang().send(sender, "Common.PlayerOnly"); return true; }
                String worldName = p.getWorld().getName();
                String regionName = args.length >= 2 ? args[1] : "";
                if (regionName.isEmpty()) {
                    List<String> regs = plugin.getWorldGuardHook().getRegionNamesAt(p.getLocation());
                    for (String r : regs) {
                        if (!r.equalsIgnoreCase("__global__")) { regionName = r; break; }
                    }
                }
                if (regionName.isEmpty()) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                            + "&#FF8FA3✘ &fBạn chưa đứng trong region WorldGuard nào! Hãy đứng vào vùng vừa tạo hoặc gõ &e/tmwaradmin setzone <tên_region>"));
                    return true;
                }
                plugin.getConfig().set("Capture.World", worldName);
                plugin.getConfig().set("Capture.Region", regionName);
                plugin.getConfig().set("FFA.World", worldName);
                plugin.getConfig().set("FFA.BonusRegion", regionName);
                plugin.saveConfig();
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã đặt vùng Chiếm Linh Mạch = &e" + worldName + " / " + regionName
                        + " &f! Dùng &a/tmwaradmin start capture &fđể bắt đầu."));
            }
            case "setffa" -> {
                if (!(sender instanceof Player p)) { plugin.getLang().send(sender, "Common.PlayerOnly"); return true; }
                String worldName = p.getWorld().getName();
                if (args.length >= 2 && args[1].equalsIgnoreCase("world")) {
                    plugin.getConfig().set("FFA.World", worldName);
                    plugin.getConfig().set("FFA.ArenaRegion", "");
                    plugin.saveConfig();
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                            + "&#9BE8B0✔ &fĐã đặt FFA đấu toàn bộ thế giới &e" + worldName + "&f!"));
                    return true;
                }
                String regionName = args.length >= 2 ? args[1] : "";
                if (regionName.isEmpty()) {
                    List<String> regs = plugin.getWorldGuardHook().getRegionNamesAt(p.getLocation());
                    for (String r : regs) {
                        if (!r.equalsIgnoreCase("__global__")) { regionName = r; break; }
                    }
                }
                if (regionName.isEmpty()) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                            + "&#FF8FA3✘ &fBạn chưa đứng trong region nào! Hãy đứng vào region FFA rồi gõ &e/tmwaradmin setffa &f(hoặc &e/tmwaradmin setffa world &fđể đấu cả world)."));
                    return true;
                }
                plugin.getConfig().set("FFA.World", worldName);
                plugin.getConfig().set("FFA.ArenaRegion", regionName);
                plugin.saveConfig();
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã đặt đấu trường FFA = &e" + worldName + " / " + regionName
                        + " &f! Dùng &a/tmwaradmin start ffa &fđể bắt đầu."));
            }
            case "sethotzone" -> {
                if (!(sender instanceof Player p)) { plugin.getLang().send(sender, "Common.PlayerOnly"); return true; }
                if (args.length >= 2 && (args[1].equalsIgnoreCase("off") || args[1].equalsIgnoreCase("none"))) {
                    plugin.getConfig().set("FFA.BonusRegion", "");
                    plugin.saveConfig();
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                            + "&#FFC98Aℹ &fĐã tắt vùng Hotzone x2 điểm cho FFA."));
                    return true;
                }
                String regionName = args.length >= 2 ? args[1] : "";
                if (regionName.isEmpty()) {
                    List<String> regs = plugin.getWorldGuardHook().getRegionNamesAt(p.getLocation());
                    for (String r : regs) {
                        if (!r.equalsIgnoreCase("__global__")) { regionName = r; break; }
                    }
                }
                if (regionName.isEmpty()) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                            + "&#FF8FA3✘ &fBạn chưa đứng trong region WorldGuard nào! Hãy đứng vào vùng muốn làm Hotzone rồi gõ &e/tmwaradmin sethotzone &f(hoặc &e/tmwaradmin sethotzone <tên_region>&f)."));
                    return true;
                }
                plugin.getConfig().set("FFA.BonusRegion", regionName);
                plugin.saveConfig();
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã đặt vùng Hotzone x2 điểm (FFA) = &e" + regionName
                        + " &f! (Có thể dùng chung với vùng Chiếm Linh Mạch hoàn toàn bình thường.)"));
            }
            case "debug" -> {
                if (!(sender instanceof Player p)) { plugin.getLang().send(sender, "Common.PlayerOnly"); return true; }
                WarEventManager.ServerEvent ev = plugin.getWarManager().getActiveEvent();
                String cfgCapWorld = plugin.getConfig().getString("Capture.World", "biCanh");
                String cfgCapRegion = plugin.getConfig().getString("Capture.Region", "chiemtongmon");
                String cfgFfaWorld = plugin.getConfig().getString("FFA.World", "biCanh");
                String cfgFfaArena = plugin.getConfig().getString("FFA.ArenaRegion", "");
                String cfgFfaHot = plugin.getConfig().getString("FFA.BonusRegion", "hotzone");
                List<String> regs = plugin.getWorldGuardHook().getRegionNamesAt(p.getLocation());
                GuildData g = plugin.getTuTienBridge().getGuild(p);
                String targetWorld = ev != null ? ev.worldName : cfgCapWorld;
                String targetRegion = ev != null ? ev.regionName : cfgCapRegion;
                boolean worldOk = p.getWorld().getName().equalsIgnoreCase(targetWorld);
                boolean regOk = plugin.getWorldGuardHook().isInRegion(p.getLocation(), targetRegion);

                p.sendMessage(TextUtil.comp("&8&m----------&r &#FFD700&lTuTienWar Debug &8&m----------"));
                p.sendMessage(TextUtil.comp("&7• Sự kiện đang chạy: " + (ev != null ? "&a" + ev.mode + " (" + ev.worldName + "/" + ev.regionName + ")" : "&cCHƯA CHẠY")));
                p.sendMessage(TextUtil.comp("&7• Capture config: &e" + cfgCapWorld + " / " + cfgCapRegion));
                p.sendMessage(TextUtil.comp("&7• FFA config: &e" + cfgFfaWorld + " &8| Arena: &f" + (cfgFfaArena.isBlank() ? "Toàn world" : cfgFfaArena) + " &8| Hotzone(x2): &c" + (cfgFfaHot.isBlank() ? "Tắt" : cfgFfaHot)));
                p.sendMessage(TextUtil.comp("&7• Aura đang dùng: &e" + plugin.getOverlordBuffManager().getConfiguredStyle().name()
                        + " &8| Viền phát sáng: &c" + OverlordBuffManager.glowColorName(plugin.getOverlordBuffManager().getConfiguredGlowColor())));
                p.sendMessage(TextUtil.comp("&7• World bạn đứng: &e" + p.getWorld().getName() + " &8-> " + (worldOk ? "&aKHỚP" : "&cSAI WORLD")));
                p.sendMessage(TextUtil.comp("&7• Region tại chân bạn: &b" + regs + " &8-> " + (regOk ? "&aKHỚP (" + targetRegion + ")" : "&cKHÔNG KHỚP (" + targetRegion + ")")));
                p.sendMessage(TextUtil.comp("&7• Tông Môn (TuTienCore): " + (g != null ? "&a" + plugin.getTuTienBridge().cleanName(g) : "&cCHƯA CÓ TÔNG MÔN (/tongmon)")));
                String wgErr = plugin.getWorldGuardHook().getLastError();
                if (!wgErr.isEmpty()) p.sendMessage(TextUtil.comp("&c• WorldGuard Error: " + wgErr));
                p.sendMessage(TextUtil.comp("&8&m-------------------------------------"));
            }
            case "info" -> {
                boolean testerOnly = plugin.getConfig().getBoolean("Testing.TesterOnlyMode", false);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&fTuTienCore Guilds: &a" + plugin.getTuTienBridge().getAllGuilds().size()
                        + " &8| &fMode: " + (testerOnly ? "&eTESTER-ONLY" : "&aALL-PLAYER")
                        + " &8| &fAura: &c" + plugin.getOverlordBuffManager().getConfiguredStyle().name()
                        + "/" + OverlordBuffManager.glowColorName(plugin.getOverlordBuffManager().getConfiguredGlowColor())
                        + " &8| &fWG: " + (plugin.getWorldGuardHook().isReady() ? "&aOK" : "&cOFF")
                        + " &8| &fVault: " + (plugin.getEconomyHooks().hasVault() ? "&aOK" : "&cOFF")
                        + " &8| &fBaseData: " + (plugin.getStorage().isUsingBaseData() ? "&aOK" : "&eJSON")));
            }
            default -> {
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&cLệnh không hợp lệ!"));
                sendHelp(sender);
            }
        }
        return true;
    }

    // ==================== AURA SUBCOMMAND ====================

    private void handleAura(CommandSender sender, String[] args) {
        OverlordBuffManager mgr = plugin.getOverlordBuffManager();
        if (args.length < 2 || args[1].equalsIgnoreCase("list") || args[1].equalsIgnoreCase("help")) {
            sender.sendMessage(TextUtil.comp("&8&m--------&r &#FF4D6D&lHệ Thống Aura Bá Chủ &8&m--------"));
            sender.sendMessage(TextUtil.comp("&7• Đang cấu hình: &e" + mgr.getConfiguredStyle().name()
                    + " &8(&f" + mgr.getConfiguredStyle().displayName + "&8) &7| Viền: &c"
                    + OverlordBuffManager.glowColorName(mgr.getConfiguredGlowColor())
                    + " &7| Particle: " + (plugin.getConfig().getBoolean("OverlordBuff.Aura.Enabled", true) ? "&aBẬT" : "&cTẮT")));
            sender.sendMessage(TextUtil.comp("&7• Các kiểu Aura có sẵn:"));
            for (AuraStyle s : AuraStyle.values()) {
                sender.sendMessage(TextUtil.comp("  &8- &e" + s.name() + " &8» &f" + s.displayName
                        + " &8(&7màu mặc định: &c" + OverlordBuffManager.glowColorName(s.defaultGlow) + "&8)"));
            }
            sender.sendMessage(TextUtil.comp("&7• Xem thử trên người bạn: &a/tmwaradmin aura <kiểu> [màu_viền] [giây]"));
            sender.sendMessage(TextUtil.comp("&7• Tắt xem thử: &e/tmwaradmin aura off"));
            sender.sendMessage(TextUtil.comp("&7• Chốt lưu chính thức: &b/tmwaradmin aura set <kiểu> [màu_viền]"));
            sender.sendMessage(TextUtil.comp("&7• Bật/Tắt particle: &d/tmwaradmin aura toggle <on|off>"));
            sender.sendMessage(TextUtil.comp("&8&m-------------------------------------"));
            return;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("off") || action.equals("stop")) {
            if (!(sender instanceof Player p)) { plugin.getLang().send(sender, "Common.PlayerOnly"); return; }
            boolean had = mgr.stopPreview(p);
            sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + (had
                    ? "&#9BE8B0✔ &fĐã tắt chế độ xem thử Aura."
                    : "&#FFC98Aℹ &fBạn hiện không bật chế độ xem thử Aura nào.")));
            return;
        }

        if (action.equals("toggle")) {
            boolean next = args.length >= 3
                    ? (args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("true"))
                    : !plugin.getConfig().getBoolean("OverlordBuff.Aura.Enabled", true);
            plugin.getConfig().set("OverlordBuff.Aura.Enabled", next);
            plugin.saveConfig();
            sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                    + "&#9BE8B0✔ &fĐã " + (next ? "&aBẬT" : "&cTẮT") + " &fhiệu ứng hạt Aura xung quanh cho Buff Bá Chủ!"));
            return;
        }

        if (action.equals("set")) {
            if (args.length < 3) {
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&fDùng: &e/tmwaradmin aura set <kiểu_aura> [màu_viền]"));
                return;
            }
            AuraStyle style = AuraStyle.parse(args[2], null);
            if (style == null) {
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fKhông tìm thấy kiểu Aura &e" + args[2] + "&f! Gõ &e/tmwaradmin aura list&f."));
                return;
            }
            NamedTextColor glow = style.defaultGlow;
            if (args.length >= 4) {
                NamedTextColor parsed = OverlordBuffManager.parseGlowColor(args[3]);
                if (parsed == null) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fMàu viền không hợp lệ! Dùng: &e" + String.join(", ", OverlordBuffManager.GLOW_COLOR_NAMES)));
                    return;
                }
                glow = parsed;
            }
            String glowName = OverlordBuffManager.glowColorName(glow);
            plugin.getConfig().set("OverlordBuff.Aura.Style", style.name());
            plugin.getConfig().set("OverlordBuff.GlowColor", glowName);
            plugin.getConfig().set("OverlordBuff.Aura.Enabled", style != AuraStyle.NONE);
            plugin.saveConfig();
            mgr.refreshAllOnline();
            sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                    + "&#9BE8B0✔ &fĐã lưu Aura Bá Chủ = &e" + style.name() + " &8(&f" + style.displayName
                    + "&8) &f| Viền phát sáng = &c" + glowName + "&f!"));
            return;
        }

        // Otherwise: live preview `/tmwaradmin aura <style> [glowColor] [seconds]`
        if (!(sender instanceof Player p)) {
            plugin.getLang().send(sender, "Common.PlayerOnly");
            return;
        }
        AuraStyle style = AuraStyle.parse(args[1], null);
        if (style == null) {
            sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fKiểu Aura không hợp lệ: &e" + args[1] + "&f. Gõ &e/tmwaradmin aura list &fđể xem danh sách."));
            return;
        }
        NamedTextColor glow = style.defaultGlow;
        if (args.length >= 3) {
            NamedTextColor parsed = OverlordBuffManager.parseGlowColor(args[2]);
            if (parsed == null) {
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fMàu viền không hợp lệ! Dùng: &e" + String.join(", ", OverlordBuffManager.GLOW_COLOR_NAMES)));
                return;
            }
            glow = parsed;
        }
        long sec = 60L;
        if (args.length >= 4) {
            try { sec = Long.parseLong(args[3]); } catch (NumberFormatException ignored) {}
        }
        mgr.startPreview(p, style, glow, sec);
        sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                + "&#9BE8B0✔ &fĐang bật xem thử Aura &e" + style.name() + " &8(&f" + style.displayName
                + "&8) &f| Viền &c" + OverlordBuffManager.glowColorName(glow)
                + " &ftrong &e" + sec + "s&f! (Bấm F5 để ngắm, gõ &e/tmwaradmin aura off &fđể tắt, hoặc &b/tmwaradmin aura set "
                + style.name() + " " + OverlordBuffManager.glowColorName(glow) + " &fđể chốt.)"));
    }

    // ==================== CLEARKILLS SUBCOMMAND ====================

    private void handleClearKills(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(TextUtil.comp("&8&m--------&r &#FF8FA3&lXóa / Chỉnh Data Kill &8&m--------"));
            sender.sendMessage(TextUtil.comp("&7• Xóa kill 1 người chơi: &e/tmwaradmin clearkills player <tên>"));
            sender.sendMessage(TextUtil.comp("&7• Đặt lại số kill 1 người chơi: &e/tmwaradmin clearkills set <tên> <số_kill>"));
            sender.sendMessage(TextUtil.comp("&7• Xóa tổng kill 1 Tông Môn: &e/tmwaradmin clearkills guild <tên_tông_môn>"));
            sender.sendMessage(TextUtil.comp("&7• Xóa toàn bộ BXH kill (all): &c/tmwaradmin clearkills all"));
            sender.sendMessage(TextUtil.comp("&8&m-------------------------------------"));
            return;
        }

        WarData data = plugin.getWarData();
        String mode = args[1].toLowerCase(Locale.ROOT);
        switch (mode) {
            case "player" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&fDùng: &e/tmwaradmin clearkills player <tên_người_chơi>"));
                    return;
                }
                String target = args[2];
                String matchedKey = findCaseInsensitiveKey(data.killerLeaderboard, target);
                int oldKills = matchedKey != null ? data.killerLeaderboard.remove(matchedKey) : 0;
                plugin.getWarManager().clearPlayerActiveKills(matchedKey != null ? matchedKey : target);
                plugin.getStorage().saveAsync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã xóa dữ liệu kill của &e" + (matchedKey != null ? matchedKey : target)
                        + " &8(&c-" + oldKills + " kill &7+ kill/streak trận hiện tại&8)."));
            }
            case "set" -> {
                if (args.length < 4) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&fDùng: &e/tmwaradmin clearkills set <tên_người_chơi> <số_kill>"));
                    return;
                }
                String target = args[2];
                int newVal;
                try {
                    newVal = Integer.parseInt(args[3]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fSố kill không hợp lệ!"));
                    return;
                }
                String matchedKey = findCaseInsensitiveKey(data.killerLeaderboard, target);
                String key = matchedKey != null ? matchedKey : target;
                int oldKills = matchedKey != null ? data.killerLeaderboard.getOrDefault(matchedKey, 0) : 0;
                if (newVal <= 0) {
                    data.killerLeaderboard.remove(key);
                    plugin.getWarManager().clearPlayerActiveKills(key);
                    newVal = 0;
                } else {
                    data.killerLeaderboard.put(key, newVal);
                }
                plugin.getStorage().saveAsync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã cập nhật tổng kill của &e" + key + "&f: &7" + oldKills + " &8-> &a" + newVal));
            }
            case "guild" -> {
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&fDùng: &e/tmwaradmin clearkills guild <tên_tông_môn>"));
                    return;
                }
                GuildData g = plugin.getTuTienBridge().findGuild(args[2]);
                if (g == null) {
                    plugin.getLang().send(sender, "Common.GuildNotFound", "guild", args[2]);
                    return;
                }
                WarData.GuildRecord rec = data.getRecord(g.uuid);
                int oldGuildKills = rec.totalKills;
                rec.totalKills = 0;
                // Also clear kills of members of that guild from active event if desired? Keep guild scope clean, clear guild totalKills + notify
                plugin.getStorage().saveAsync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã đặt tổng kill của Tông Môn &a" + plugin.getTuTienBridge().cleanName(g)
                        + " &fvề &e0 &8(trước đó: " + oldGuildKills + " kill)&f. Nếu muốn xóa luôn kill từng thành viên, dùng thêm &e/tmwaradmin clearkills player <tên>&f."));
            }
            case "all" -> {
                int playersCleared = data.killerLeaderboard.size();
                data.killerLeaderboard.clear();
                int guildsTouched = 0;
                if (data.guildStats != null) {
                    for (WarData.GuildRecord rec : data.guildStats.values()) {
                        if (rec.totalKills != 0) {
                            rec.totalKills = 0;
                            guildsTouched++;
                        }
                    }
                }
                plugin.getWarManager().clearAllActiveKills();
                plugin.getStorage().saveAsync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã xóa sạch toàn bộ dữ liệu Kill (&e" + playersCleared + " &fngười chơi, &e"
                        + guildsTouched + " &fTông Môn, cùng toàn bộ kill/streak trận hiện tại)!"));
            }
            default -> sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                    + "&cKhông hợp lệ! Dùng: &eplayer <tên> | set <tên> <số> | guild <tông_môn> | all"));
        }
    }

    // ==================== RESETDATA SUBCOMMAND ====================

    private void handleResetData(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(TextUtil.comp("&8&m--------&r &#FF4D6D&lReset Dữ Liệu TuTienWar &8&m--------"));
            sender.sendMessage(TextUtil.comp("&7• Xóa cooldown chống farm: &e/tmwaradmin resetdata antifarm"));
            sender.sendMessage(TextUtil.comp("&7• Xóa lịch sử trận đấu: &e/tmwaradmin resetdata history"));
            sender.sendMessage(TextUtil.comp("&7• Xóa BXH Thắng/Thua/Kill Tông Môn: &e/tmwaradmin resetdata guildstats"));
            sender.sendMessage(TextUtil.comp("&7• Xóa SẠCH toàn bộ data TuTienWar: &c/tmwaradmin resetdata all confirm"));
            sender.sendMessage(TextUtil.comp("&8&m-------------------------------------"));
            return;
        }
        WarData data = plugin.getWarData();
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "antifarm" -> {
                int n = plugin.getWarManager().clearAntiFarm();
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã xóa toàn bộ bộ nhớ cooldown chống farm (&e" + n + " &fcặp)."));
            }
            case "history" -> {
                int n = data.history != null ? data.history.size() : 0;
                if (data.history != null) data.history.clear();
                plugin.getStorage().saveAsync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã xóa sạch lịch sử chiến tích (&e" + n + " &ftrận)."));
            }
            case "guildstats" -> {
                int n = data.guildStats != null ? data.guildStats.size() : 0;
                if (data.guildStats != null) data.guildStats.clear();
                plugin.getStorage().saveAsync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã reset thống kê Thắng/Thua/Kill của &e" + n + " &fTông Môn."));
            }
            case "all" -> {
                if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
                    sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                            + "&#FFC98A⚠ &fCảnh báo: Thao tác này sẽ xóa toàn bộ Kill, BXH Tông Môn, Lịch sử và Buff Bá Chủ của TuTienWar (không ảnh hưởng dữ liệu TuTienCore). Gõ &c/tmwaradmin resetdata all confirm &fđể xác nhận."));
                    return;
                }
                data.killerLeaderboard.clear();
                if (data.guildStats != null) data.guildStats.clear();
                if (data.history != null) data.history.clear();
                plugin.getOverlordBuffManager().clearOverlord();
                plugin.getWarManager().clearAllActiveKills();
                plugin.getWarManager().clearAntiFarm();
                plugin.getStorage().saveSync(data);
                sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                        + "&#9BE8B0✔ &fĐã reset sạch toàn bộ dữ liệu TuTienWar!"));
            }
            default -> sender.sendMessage(TextUtil.comp(plugin.getLang().prefix()
                    + "&cDùng: &e/tmwaradmin resetdata <antifarm|history|guildstats|all confirm>"));
        }
    }

    private String findCaseInsensitiveKey(Map<String, Integer> map, String target) {
        if (map == null || target == null) return null;
        for (String k : map.keySet()) {
            if (k.equalsIgnoreCase(target)) return k;
        }
        return null;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(TextUtil.comp("&8&m--------&r &#FFD700&lQuản Trị Tông Môn Chiến &8&m--------"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin start <capture|ffa> [giây] &7- Mở sự kiện"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin stop [award|cancel] &7- Kết thúc sự kiện"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin overlord <tông_môn|clear> &7- Trao/Gỡ Buff Bá Chủ"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin aura <list|off|set|toggle|kiểu> [màu] &7- Test & đổi Aura"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin clearkills <player|set|guild|all> &7- Xóa/Sửa data kill"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin resetdata <antifarm|history|guildstats|all> &7- Reset data"));
        sender.sendMessage(TextUtil.comp(" &8• &e/tmwaradmin setzone|setffa|sethotzone|debug|reload|info"));
        sender.sendMessage(TextUtil.comp("&8&m------------------------------------------"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("tutienwar.admin")) return List.of();
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            return SUBS.stream().filter(s -> s.startsWith(p)).toList();
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            String p = args[1].toLowerCase(Locale.ROOT);
            return switch (sub) {
                case "start" -> filter(List.of("capture", "ffa"), p);
                case "stop" -> filter(List.of("award", "cancel"), p);
                case "overlord" -> {
                    List<String> list = new ArrayList<>();
                    list.add("clear");
                    for (GuildData g : plugin.getTuTienBridge().getAllGuilds()) {
                        list.add(plugin.getTuTienBridge().cleanName(g));
                    }
                    yield filter(list, p);
                }
                case "aura" -> {
                    List<String> list = new ArrayList<>();
                    list.add("list");
                    list.add("off");
                    list.add("set");
                    list.add("toggle");
                    list.addAll(OverlordBuffManager.styleNames());
                    yield filter(list, p);
                }
                case "clearkills" -> filter(List.of("player", "set", "guild", "all"), p);
                case "resetdata" -> filter(List.of("antifarm", "history", "guildstats", "all"), p);
                default -> List.of();
            };
        }
        if (args.length == 3) {
            String p = args[2].toLowerCase(Locale.ROOT);
            if (sub.equals("aura")) {
                if (args[1].equalsIgnoreCase("set")) return filter(OverlordBuffManager.styleNames(), p);
                if (args[1].equalsIgnoreCase("toggle")) return filter(List.of("on", "off"), p);
                if (AuraStyle.parse(args[1], null) != null) return filter(OverlordBuffManager.GLOW_COLOR_NAMES, p);
            }
            if (sub.equals("clearkills")) {
                if (args[1].equalsIgnoreCase("player") || args[1].equalsIgnoreCase("set")) {
                    List<String> names = new ArrayList<>(plugin.getWarData().killerLeaderboard.keySet());
                    for (Player pl : Bukkit.getOnlinePlayers()) {
                        if (!names.contains(pl.getName())) names.add(pl.getName());
                    }
                    return filter(names, p);
                }
                if (args[1].equalsIgnoreCase("guild")) {
                    List<String> guilds = new ArrayList<>();
                    for (GuildData g : plugin.getTuTienBridge().getAllGuilds()) {
                        guilds.add(plugin.getTuTienBridge().cleanName(g));
                    }
                    return filter(guilds, p);
                }
            }
            if (sub.equals("resetdata") && args[1].equalsIgnoreCase("all")) {
                return filter(List.of("confirm"), p);
            }
        }
        if (args.length == 4 && sub.equals("aura")) {
            String p = args[3].toLowerCase(Locale.ROOT);
            if (args[1].equalsIgnoreCase("set")) return filter(OverlordBuffManager.GLOW_COLOR_NAMES, p);
            if (AuraStyle.parse(args[1], null) != null) return filter(List.of("30", "60", "120"), p);
        }
        return List.of();
    }

    private List<String> filter(List<String> options, String prefix) {
        return options.stream()
                .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix))
                .toList();
    }
}
