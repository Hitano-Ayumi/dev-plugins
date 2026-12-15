package me.sfclog.tutienwar.gui;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.manager.LinhMachManager;
import me.sfclog.tutienwar.manager.WarEventManager;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.util.ItemUtil;
import me.sfclog.tutienwar.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class WarMenuManager {

    private static final int[] GRID_21 = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final Main plugin;
    private int frame = 0;

    public WarMenuManager(Main plugin) {
        this.plugin = plugin;
    }

    public void startAnimation() {
        if (!plugin.getConfig().getBoolean("Gui.AnimatedBorder", true)) return;
        long interval = Math.max(2L, plugin.getConfig().getLong("Gui.BorderTickInterval", 4L));
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            frame++;
            for (Player p : Bukkit.getOnlinePlayers()) {
                InventoryHolder h = p.getOpenInventory().getTopInventory().getHolder();
                if (h instanceof WarGui wg) wg.tickBorder(frame);
            }
        }, interval, interval);
    }

    public void openMain(Player player) {
        WarGui gui = new WarGui("<grad:#FF8FA3:#FFD700>&l⚔ TRUNG TÂM TÔNG MÔN CHIẾN ⚔</grad>", 5, WarGui.Theme.CRIMSON);
        WarEventManager wm = plugin.getWarManager();
        WarData data = plugin.getWarData();
        GuildData myGuild = plugin.getTuTienBridge().getGuild(player);

        // Slot 4: Current Server Event Status + Quick Warp
        WarEventManager.ServerEvent ev = wm.getActiveEvent();
        LinhMachManager.Session lmSession = plugin.getLinhMachManager().getActiveSession();
        List<String> evLore = new ArrayList<>();
        if (ev != null) {
            String mode = ev.mode == WarEventManager.ServerEventMode.CAPTURE ? "&#FFD700Chiếm Linh Mạch (KOTH)" : "&#FF8FA3Loạn Chiến Toàn Server";
            long rem = Math.max(0L, (ev.endTime - System.currentTimeMillis()) / 1000L);
            evLore.add("&#9BE8B0● ĐANG DIỄN RA: " + mode);
            evLore.add("&#67E8F9▸ &7Khu vực: &e" + ev.worldName + (ev.regionName.isEmpty() ? "" : " / " + ev.regionName));
            evLore.add("&#67E8F9▸ &7Thời gian còn lại: &a" + TextUtil.formatDuration(rem));
            evLore.add("&#67E8F9▸ &7Số Tông Môn ghi điểm: &e" + ev.guildScores.size());
            evLore.add("");
            evLore.add("&#48FB6A➜ &fClick để dịch chuyển ngay tới đấu trường!");
        } else if (lmSession != null) {
            long rem = Math.max(0L, (lmSession.endTime - System.currentTimeMillis()) / 1000L);
            int effPct = (int) Math.round(lmSession.currentEfficiency * 100.0);
            evLore.add("&#48FB6A● ĐANG DIỄN RA: " + lmSession.currentQuality.colorHex + "&l" + lmSession.currentQuality.displayName);
            evLore.add("&#67E8F9▸ &7Đợt: &e" + lmSession.currentWave + "/" + lmSession.totalWaves
                    + " &8| &7Vị trí: &e" + lmSession.currentSpot.displayName);
            evLore.add("&#67E8F9▸ &7Tọa độ: &b" + lmSession.currentSpot.coordsText()
                    + " &8(&7Hiệu suất: " + (lmSession.contested ? "&#FF4D6D" : "&a") + effPct + "%&8)");
            evLore.add("&#67E8F9▸ &7Thời gian còn lại: &a" + TextUtil.formatDuration(rem));
            evLore.add("");
            evLore.add("&#48FB6A➜ &fClick để dịch chuyển ngay tới chiến trường!");
        } else {
            evLore.add("&7Hiện chưa có sự kiện toàn server nào.");
            evLore.add("&#67E8F9▸ &7Lịch Chiếm Tông Môn: &e07:00 &8| &e14:00 &8| &e21:00");
            evLore.add("&#67E8F9▸ &7Lịch Linh Mạch Giáng Thế: &a12:00 &8| &a18:00 &8| &a22:00");
            evLore.add("&#67E8F9▸ &7Luật: &#9BE8B0Tắt đánh nhầm đồng môn &8| &#9BE8B0Giữ đồ khi tử trận");
            evLore.add("");
            evLore.add("&#48FB6A➜ &fClick để tới khu vực đấu trường (&e/" + plugin.getConfig().getString("WarpCommand", "warp war") + "&f)");
        }
        boolean anyActive = ev != null || lmSession != null;
        gui.setButton(4, ItemUtil.of(anyActive ? Material.BEACON : Material.CLOCK)
                .name("<grad:#FFD700:#FF8FA3>&l✦ Trạng Thái Chiến Trường ✦</grad>")
                .glow(anyActive)
                .lore(evLore).build(), e -> {
            player.closeInventory();
            String warpCmd = plugin.getConfig().getString("WarpCommand", "warp war");
            if (warpCmd != null && !warpCmd.isBlank()) {
                player.performCommand(warpCmd);
            }
        });

        // Slot 20: Overlord Sect Buff Info
        List<String> overLore = new ArrayList<>();
        if (data.isOverlordActive()) {
            long rem = Math.max(0L, (data.overlordExpiresAt - System.currentTimeMillis()) / 1000L);
            overLore.add("&#67E8F9▸ &7Tông Môn Bá Chủ: &#FFD700&l" + data.overlordGuildName);
            overLore.add("&#67E8F9▸ &7Hiệu lực còn: &e" + TextUtil.formatDuration(rem));
        } else {
            overLore.add("&7Hiện chưa có Tông Môn nào xưng Bá Chủ.");
            overLore.add("&7Hãy vô địch Chiếm Linh Mạch / Loạn Chiến!");
        }
        overLore.add("");
        overLore.add("&fPhúc lợi Bá Chủ:");
        overLore.add(" &8• &c+" + plugin.getConfig().getDouble("OverlordBuff.BonusMaxHealth", 6.0) + " Máu Tối Đa");
        overLore.add(" &8• &6+" + plugin.getConfig().getDouble("OverlordBuff.BonusAttackDamage", 2.5) + " Sát Thương");
        overLore.add(" &8• &b+" + plugin.getConfig().getLong("OverlordBuff.BonusLinhKhiPerPulse", 35) + " Linh Khí / phút");
        gui.setButton(20, ItemUtil.of(Material.NETHER_STAR)
                .name("&#FFD700&l✦ Danh Hiệu & Buff Bá Chủ ✦")
                .glow(data.isOverlordActive())
                .lore(overLore).build(), e -> {});

        // Slot 21: 1v1 Duel Arena / Challenge
        List<String> duelLore = new ArrayList<>();
        duelLore.add("&7Gửi Chiến Thư Thách Đấu 1v1 tới Tông Môn khác.");
        duelLore.add("&7Hỗ trợ đấu danh dự hoặc cược Tiền ($) / Linh Thạch!");
        duelLore.add("");
        if (myGuild != null) {
            WarEventManager.ActiveDuel active = wm.getDuelForGuild(myGuild.uuid);
            WarEventManager.DuelChallenge incoming = wm.getIncomingChallenge(myGuild.uuid);
            if (active != null) {
                duelLore.add("&#FF8FA3&l⚔ Tông Môn bạn ĐANG TRONG TRẬN 1v1!");
            } else if (incoming != null) {
                GuildData att = plugin.getTuTienBridge().getGuildByUuid(incoming.attackerUuid());
                duelLore.add("&#FFD700❗ Có Chiến Thư từ: &e" + (att != null ? plugin.getTuTienBridge().cleanName(att) : "?"));
                duelLore.add("&#48FB6A➜ &fClick Phải để CHẤP NHẬN ngay!");
            }
        }
        duelLore.add("&#48FB6A➜ &fClick Trái để chọn đối thủ gửi Chiến Thư");
        gui.setButton(21, ItemUtil.of(Material.NETHERITE_SWORD)
                .name("&#FF8FA3&l⚔ Thách Đấu 1v1 (Chiến Thư) ⚔")
                .hideAll()
                .glow(myGuild != null && (wm.getDuelForGuild(myGuild.uuid) != null || wm.getIncomingChallenge(myGuild.uuid) != null))
                .lore(duelLore).build(), e -> {
            if (e.isRightClick() && myGuild != null) {
                WarEventManager.DuelChallenge ch = wm.getIncomingChallenge(myGuild.uuid);
                if (ch != null) {
                    GuildData att = plugin.getTuTienBridge().getGuildByUuid(ch.attackerUuid());
                    if (att != null) {
                        player.closeInventory();
                        wm.acceptDuelChallenge(player, att);
                        return;
                    }
                }
            }
            openDuelList(player, 0);
        });

        // Slot 22: Your Guild War Card (TuTienCore Live Data)
        List<String> myLore = new ArrayList<>();
        if (myGuild != null) {
            WarData.GuildRecord rec = data.getRecord(myGuild.uuid);
            myLore.add("&#67E8F9▸ &7Tông Môn: &#48FB6A&l" + plugin.getTuTienBridge().cleanName(myGuild));
            myLore.add("&#67E8F9▸ &7Tông Chủ: &#FFD700" + myGuild.owner);
            myLore.add("&#67E8F9▸ &7Chiến Lực (TuTienCore): &#FF8FA3" + TextUtil.formatLong(plugin.getTuTienBridge().getPower(myGuild)));
            myLore.add("&#67E8F9▸ &7Thành Viên Online: &a" + plugin.getTuTienBridge().countOnline(myGuild)
                    + "&7/" + plugin.getTuTienBridge().getMemberCount(myGuild));
            myLore.add("&#67E8F9▸ &7Thành Tích: &a" + rec.wins + " Thắng &8| &c" + rec.losses + " Bại &8| &e" + rec.totalKills + " Kills");
        } else {
            myLore.add("&7Bạn chưa gia nhập Tông Môn nào.");
            myLore.add("&7Hãy dùng &e/tongmon &7để lập hoặc gia nhập!");
        }
        myLore.add("");
        myLore.add("&#C9BAFF▸ &7Hạ gục cá nhân của bạn: &e" + data.killerLeaderboard.getOrDefault(player.getName(), 0) + " kills");
        gui.setButton(22, ItemUtil.skullByName(player.getName())
                .name("&#48FB6A&l✦ Hồ Sơ Chiến Đấu Của Bạn ✦")
                .lore(myLore).build(), e -> {});

        // Slot 23: Top Power Guild Leaderboard
        gui.setButton(23, ItemUtil.of(Material.GOLD_BLOCK)
                .name("&#FFD700&l✦ Thiên Bảng Chiến Lực Tông Môn ✦")
                .lore(
                        "&7Xếp hạng trực tiếp theo chỉ số &ePower",
                        "&7của toàn bộ Tông Môn trong &bTuTienCore&7.",
                        "",
                        "&#67E8F9▸ &7Tổng số Tông Môn: &a" + plugin.getTuTienBridge().getAllGuilds().size(),
                        "",
                        "&#48FB6A➜ &fClick để xem Thiên Bảng"
                ).build(), e -> openTopGuilds(player, 0));

        // Slot 24: War History & Top Killers (MVP)
        gui.setButton(24, ItemUtil.of(Material.BOOK)
                .name("&#C9BAFF&l✦ Lịch Sử & BXH Sát Thủ (MVP) ✦")
                .lore(
                        "&7Xem lịch sử các trận Tông Môn Chiến gần nhất",
                        "&7và bảng vàng các Đệ Nhất Sát Thủ toàn server.",
                        "",
                        "&#48FB6A➜ &fClick để xem"
                ).build(), e -> openHistoryAndKillers(player));

        // Slot 31: Linh Mạch Giáng Thế (Mode 4)
        List<String> lmLore = new ArrayList<>();
        if (lmSession != null) {
            long rem = Math.max(0L, (lmSession.endTime - System.currentTimeMillis()) / 1000L);
            long shiftRem = Math.max(0L, (lmSession.waveEndTime - System.currentTimeMillis()) / 1000L);
            int effPct = (int) Math.round(lmSession.currentEfficiency * 100.0);
            lmLore.add("&#48FB6A● ĐANG MỞ — Đợt " + lmSession.currentWave + "/" + lmSession.totalWaves);
            lmLore.add("&#67E8F9▸ &7Phẩm chất: " + lmSession.currentQuality.colorHex + "&l" + lmSession.currentQuality.displayName);
            lmLore.add("&#67E8F9▸ &7Vị trí: &e" + lmSession.currentSpot.displayName + " &8(&b" + lmSession.currentSpot.coordsText() + "&8)");
            lmLore.add("&#67E8F9▸ &7Trạng thái: " + (lmSession.contested ? "&#FF4D6D&l⚔ TRANH CHẤP" : "&#48FB6A✦ Ổn Định")
                    + " &8| &7Hiệu suất: &e" + effPct + "%");
            lmLore.add("&#67E8F9▸ &7Còn lại: &a" + TextUtil.formatDuration(rem)
                    + (lmSession.currentWave < lmSession.totalWaves ? " &8(&7Đổi sau: &b" + TextUtil.formatDuration(shiftRem) + "&8)" : ""));
        } else {
            lmLore.add("&7Sự kiện hấp thụ Linh Khí cực tốc tại Bí Cảnh!");
            lmLore.add("&#67E8F9▸ &7Lịch dự kiến: &a12:00 &8| &a18:00 &8| &a22:00");
            lmLore.add("&#67E8F9▸ &7Đứng trong vòng Trận Pháp, gõ &e/tuluyen");
            lmLore.add("  &7hoặc &egiữ Shift 2 giây &7để ngồi tọa thiền.");
            lmLore.add("&#67E8F9▸ &7Đánh cận chiến trực tiếp sẽ phá tọa thiền!");
        }
        lmLore.add("");
        lmLore.add("&#48FB6A➜ &fClick để tới map War (&e/" + plugin.getConfig().getString("WarpCommand", "warp war") + "&f)");
        gui.setButton(31, ItemUtil.of(lmSession != null ? Material.AMETHYST_CLUSTER : Material.END_CRYSTAL)
                .name("<grad:#48FB6A:#55D6FF>&l✦ Linh Mạch Giáng Thế ✦</grad>")
                .glow(lmSession != null)
                .lore(lmLore).build(), e -> {
            player.closeInventory();
            String warpCmd = plugin.getConfig().getString("WarpCommand", "warp war");
            if (warpCmd != null && !warpCmd.isBlank()) {
                player.performCommand(warpCmd);
            }
        });

        gui.addCloseButton(40);
        gui.open(player);
    }

    public void openDuelList(Player player, int page) {
        GuildData myGuild = plugin.getTuTienBridge().getGuild(player);
        List<GuildData> guilds = new ArrayList<>();
        for (GuildData g : plugin.getTuTienBridge().getTopGuildsByPower()) {
            if (myGuild != null && myGuild.uuid.equals(g.uuid)) continue;
            guilds.add(g);
        }

        int totalPages = Math.max(1, (int) Math.ceil((double) guilds.size() / GRID_21.length));
        int safe = Math.max(0, Math.min(page, totalPages - 1));
        WarGui gui = new WarGui("<grad:#FF8FA3:#FFA500>&l⚔ CHỌN TÔNG MÔN THÁCH ĐẤU (" + (safe + 1) + "/" + totalPages + ") ⚔</grad>", 6, WarGui.Theme.CRIMSON);

        int start = safe * GRID_21.length;
        for (int i = 0; i < GRID_21.length && (start + i) < guilds.size(); i++) {
            GuildData g = guilds.get(start + i);
            int online = plugin.getTuTienBridge().countOnline(g);
            WarData.GuildRecord rec = plugin.getWarData().getRecord(g.uuid);

            gui.setButton(GRID_21[i], ItemUtil.skullByName(g.owner)
                    .name("&#FF8FA3&l" + plugin.getTuTienBridge().cleanName(g))
                    .lore(
                            "&#67E8F9▸ &7Tông Chủ: &#FFD700" + g.owner,
                            "&#67E8F9▸ &7Chiến Lực: &#FF8FA3" + TextUtil.formatLong(plugin.getTuTienBridge().getPower(g)),
                            "&#67E8F9▸ &7Online: " + (online > 0 ? "&a" : "&7") + online + "&7/" + plugin.getTuTienBridge().getMemberCount(g),
                            "&#67E8F9▸ &7Thắng/Bại: &a" + rec.wins + "&7/&c" + rec.losses,
                            "",
                            "&aClick Trái: &fGửi Chiến Thư Danh Dự (không cược)",
                            "&eClick Phải: &fGửi Chiến Thư Cược (100K$ + 50 LT)",
                            "&7Hoặc gõ: &f/tmwar challenge <tên> <tiền> <lt>"
                    ).build(), e -> {
                player.closeInventory();
                if (e.isRightClick()) {
                    plugin.getWarManager().sendDuelChallenge(player, g, 100_000.0, 50L);
                } else {
                    plugin.getWarManager().sendDuelChallenge(player, g, 0.0, 0L);
                }
            });
        }

        if (safe > 0) gui.setButton(48, ItemUtil.of(Material.SPECTRAL_ARROW).name("&e◀ Trang Trước").build(), e -> openDuelList(player, safe - 1));
        if (safe + 1 < totalPages) gui.setButton(50, ItemUtil.of(Material.SPECTRAL_ARROW).name("&eTrang Sau ▶").build(), e -> openDuelList(player, safe + 1));
        gui.addBackButton(45, () -> openMain(player));
        gui.addCloseButton(49);
        gui.open(player);
    }

    public void openTopGuilds(Player player, int page) {
        List<GuildData> top = plugin.getTuTienBridge().getTopGuildsByPower();
        int totalPages = Math.max(1, (int) Math.ceil((double) top.size() / GRID_21.length));
        int safe = Math.max(0, Math.min(page, totalPages - 1));

        WarGui gui = new WarGui("<grad:#FFD700:#48FB6A>&l✦ THIÊN BẢNG CHIẾN LỰC (" + (safe + 1) + "/" + totalPages + ") ✦</grad>", 6, WarGui.Theme.GOLD);

        int start = safe * GRID_21.length;
        for (int i = 0; i < GRID_21.length && (start + i) < top.size(); i++) {
            int rank = start + i + 1;
            GuildData g = top.get(start + i);
            WarData.GuildRecord rec = plugin.getWarData().getRecord(g.uuid);
            String rc = switch (rank) {
                case 1 -> "&#FFD700&l#1 ";
                case 2 -> "&#E2E8F0&l#2 ";
                case 3 -> "&#F59E0B&l#3 ";
                default -> "&7#" + rank + " ";
            };
            boolean isOverlord = plugin.getWarData().isOverlordActive() && g.uuid.equals(plugin.getWarData().overlordGuildUuid);

            gui.setButton(GRID_21[i], ItemUtil.skullByName(g.owner)
                    .name(rc + "&#48FB6A&l" + plugin.getTuTienBridge().cleanName(g) + (isOverlord ? " &#FFD700★" : ""))
                    .lore(
                            "&#67E8F9▸ &7Tông Chủ: &#FFD700" + g.owner,
                            "&#67E8F9▸ &7Chiến Lực (Power): &#FF8FA3" + TextUtil.formatLong(plugin.getTuTienBridge().getPower(g)),
                            "&#67E8F9▸ &7Thành Viên: &a" + plugin.getTuTienBridge().countOnline(g) + "&7/" + plugin.getTuTienBridge().getMemberCount(g),
                            "&#67E8F9▸ &7Chiến Tích: &a" + rec.wins + " Thắng &8| &c" + rec.losses + " Bại &8| &e" + rec.totalKills + " Kills"
                    ).build(), e -> {});
        }

        if (safe > 0) gui.setButton(48, ItemUtil.of(Material.SPECTRAL_ARROW).name("&e◀ Trang Trước").build(), e -> openTopGuilds(player, safe - 1));
        if (safe + 1 < totalPages) gui.setButton(50, ItemUtil.of(Material.SPECTRAL_ARROW).name("&eTrang Sau ▶").build(), e -> openTopGuilds(player, safe + 1));
        gui.addBackButton(45, () -> openMain(player));
        gui.addCloseButton(49);
        gui.open(player);
    }

    public void openHistoryAndKillers(Player player) {
        WarGui gui = new WarGui("<grad:#C9BAFF:#FF8FA3>&l✦ LỊCH SỬ & BXH SÁT THỦ ✦</grad>", 5, WarGui.Theme.EMERALD);
        WarData data = plugin.getWarData();

        // Top 10 Killers (slot 11)
        List<Map.Entry<String, Integer>> killers = new ArrayList<>(data.killerLeaderboard.entrySet());
        killers.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
        List<String> kLore = new ArrayList<>();
        if (killers.isEmpty()) {
            kLore.add("&7Chưa có dữ liệu sát thủ nào.");
        } else {
            for (int i = 0; i < Math.min(10, killers.size()); i++) {
                kLore.add("&#FFD700#" + (i + 1) + " &f" + killers.get(i).getKey() + " &8▸ &#FF8FA3" + killers.get(i).getValue() + " mạng");
            }
        }
        gui.setButton(20, ItemUtil.of(Material.DIAMOND_SWORD)
                .name("&#FF8FA3&l✦ Top 10 Đệ Nhất Sát Thủ ✦")
                .glow(true)
                .hideAll()
                .lore(kLore).build(), e -> {});

        // Recent History (slots 22..25)
        List<String> hLore = new ArrayList<>();
        if (data.history.isEmpty()) {
            hLore.add("&7Chưa có trận Tông Môn Chiến nào hoàn tất.");
        } else {
            for (int i = 0; i < Math.min(10, data.history.size()); i++) {
                WarData.HistoryEntry h = data.history.get(i);
                String t = TIME_FMT.format(Instant.ofEpochMilli(h.timestamp));
                hLore.add("&8[" + t + "] &e" + h.mode + " &8▸ &#48FB6A" + h.winnerGuild + " &7(" + h.summary + ")");
                if (h.mvpPlayer != null && !h.mvpPlayer.isEmpty()) {
                    hLore.add("   &7MVP: &#FFD700" + h.mvpPlayer + " &8(&c" + h.mvpKills + " kills&8)");
                }
            }
        }
        gui.setButton(24, ItemUtil.of(Material.WRITTEN_BOOK)
                .name("&#FFD700&l✦ 10 Trận Chiến Gần Nhất ✦")
                .glow(true)
                .lore(hLore).build(), e -> {});

        gui.addBackButton(36, () -> openMain(player));
        gui.addCloseButton(40);
        gui.open(player);
    }
}
