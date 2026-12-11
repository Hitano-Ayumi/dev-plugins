package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MemberListGui {

    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final Main plugin;

    public MemberListGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, int page) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        SectMember viewer = sect.getMember(player.getUniqueId());

        List<SectMember> members = new ArrayList<>(sect.getMembers().values());
        members.sort(Comparator.comparingInt((SectMember m) -> m.getRole().getWeight()).reversed()
                .thenComparingLong(SectMember::getContribution).reversed());

        int pageSize = CONTENT_SLOTS.length;
        int totalPages = Math.max(1, (int) Math.ceil((double) members.size() / pageSize));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));

        SectGui gui = new SectGui("<grad:#48FB6A:#A6FB8C>&l✦ ĐỆ TỬ TÔNG MÔN (" + (safePage + 1) + "/" + totalPages + ") ✦</grad>", 6, SectGui.Theme.EMERALD);

        int start = safePage * pageSize;
        for (int i = 0; i < pageSize && (start + i) < members.size(); i++) {
            SectMember m = members.get(start + i);
            Player online = Bukkit.getPlayer(m.getUuid());
            String realm = online != null
                    ? plugin.getTuTienHook().getCanhGioiName(online)
                    : plugin.getTuTienHook().getCanhGioiNameByPlayerName(m.getName());

            List<String> lore = new ArrayList<>();
            lore.add("&#67E8F9▸ &7Chức vị: " + m.getRole().getPrefix());
            lore.add("&#67E8F9▸ &7Cảnh Giới: &f" + realm);
            lore.add("&#67E8F9▸ &7Trạng thái: " + (online != null ? "&#9BE8B0● Trực tuyến" : "&7○ Ngoại tuyến"));
            lore.add("&#67E8F9▸ &7Điểm Cống Hiến: &#48FB6A" + TextUtil.formatLong(m.getContribution()));
            lore.add("&#67E8F9▸ &7Đã cống nạp: &a" + TextUtil.formatMoney(m.getTotalDonatedMoney()) + "$ &8| &#8CC9FB" + m.getTotalDonatedLinhThach() + " LT");

            if (viewer != null && !m.getUuid().equals(player.getUniqueId())) {
                if (viewer.getRole().canManageRoles() && viewer.getRole().getWeight() > m.getRole().getWeight()) {
                    lore.add("");
                    lore.add("&aClick Trái: &fThăng chức");
                    lore.add("&eClick Phải: &fGiáng chức");
                }
                if (viewer.getRole().canKick(m.getRole())) {
                    lore.add("&cShift + Click Phải: &fTrục xuất");
                }
            }

            gui.setButton(CONTENT_SLOTS[i], ItemUtil.skull(m.getUuid())
                    .name((online != null ? "&#48FB6A" : "&7") + "&l" + m.getName())
                    .lore(lore).build(), e -> {
                if (viewer == null || m.getUuid().equals(player.getUniqueId())) return;
                if (e.isShiftClick() && e.isRightClick()) {
                    plugin.getSectManager().kickMember(player, m.getUuid());
                } else if (e.isLeftClick()) {
                    plugin.getSectManager().promoteMember(player, m.getUuid());
                } else if (e.isRightClick()) {
                    plugin.getSectManager().demoteMember(player, m.getUuid());
                }
                open(player, safePage);
            });
        }

        // Join Requests button
        if (viewer != null && viewer.getRole().canAcceptRequest()) {
            gui.setButton(47, ItemUtil.of(Material.WRITABLE_BOOK)
                    .name("&#FFD700&l✦ Đơn Xin Nhập Môn &8(&e" + sect.getJoinRequests().size() + "&8)")
                    .glow(!sect.getJoinRequests().isEmpty())
                    .lore("&7Xem và duyệt danh sách đạo hữu xin gia nhập.", "", "&#48FB6A➜ &fClick để mở")
                    .build(), e -> openRequests(player));
        }

        // Invite player button
        if (viewer != null && viewer.getRole().canInvite()) {
            gui.setButton(51, ItemUtil.of(Material.PAPER)
                    .name("&#48FB6A&l✦ Chiêu Mộ Đệ Tử")
                    .lore("&7Nhập tên người chơi đang online để gửi lời mời.", "", "&#48FB6A➜ &fClick để nhập tên")
                    .build(), e -> plugin.getChatManager().promptInput(player, "Nhập &atên đạo hữu &fmuốn mời vào Tông Môn:", targetName -> {
                Player target = Bukkit.getPlayerExact(targetName);
                if (target == null) {
                    plugin.getConfigManager().send(player, "Common.PlayerNotFound", "player", targetName);
                } else {
                    plugin.getSectManager().invitePlayer(player, target);
                }
            }));
        }

        if (safePage > 0) {
            gui.setButton(48, ItemUtil.of(Material.SPECTRAL_ARROW).name("&e◀ Trang Trước").build(), e -> open(player, safePage - 1));
        }
        if (safePage + 1 < totalPages) {
            gui.setButton(50, ItemUtil.of(Material.SPECTRAL_ARROW).name("&eTrang Sau ▶").build(), e -> open(player, safePage + 1));
        }

        gui.addBackButton(45, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(49);
        gui.open(player);
    }

    private void openRequests(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        SectGui gui = new SectGui("<grad:#FFD700:#FFA500>&l✦ ĐƠN XIN GIA NHẬP TÔNG MÔN ✦</grad>", 5, SectGui.Theme.GOLD);

        int idx = 0;
        for (Map.Entry<UUID, String> entry : new ArrayList<>(sect.getJoinRequests().entrySet())) {
            if (idx >= 21) break;
            int row = 1 + (idx / 7);
            int col = 1 + (idx % 7);
            UUID appUuid = entry.getKey();
            String appName = entry.getValue();

            gui.setButton(row * 9 + col, ItemUtil.skull(appUuid)
                    .name("&#FFD700&l" + appName)
                    .lore(
                            "&7Đạo hữu này xin bái sư nhập môn.",
                            "",
                            "&aClick Trái: &fChấp thuận",
                            "&cClick Phải: &fTừ chối"
                    ).build(), e -> {
                if (e.isRightClick()) {
                    plugin.getSectManager().rejectJoinRequest(player, appUuid);
                } else {
                    plugin.getSectManager().approveJoinRequest(player, appUuid);
                }
                openRequests(player);
            });
            idx++;
        }

        gui.addBackButton(40, () -> open(player, 0));
        gui.open(player);
    }
}
