package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.manager.ChatManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class MainSectGui {

    private final Main plugin;

    public MainSectGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) {
            openNoSectMenu(player);
            return;
        }
        openSectDashboard(player, sect);
    }

    private void openNoSectMenu(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        SectGui gui = new SectGui("<grad:#48FB6A:#A6FB8C>&l✦ TÔNG MÔN TU TIÊN V2 ✦</grad>", 5, SectGui.Theme.EMERALD);

        int reqRealm = cfg.getConfig().getInt("Creation.MinCanhGioiWeight", 2);
        String reqRealmName = cfg.getConfig().getString("Creation.MinCanhGioiDisplay", "Trúc Cơ");
        double costMoney = cfg.getConfig().getDouble("Creation.CostMoney", 250000.0);
        long costLt = cfg.getConfig().getLong("Creation.CostLinhThach", 100L);

        gui.setButton(20, ItemUtil.of(Material.NETHER_STAR)
                .name("<grad:#FFD700:#FFA500>&l✦ Khai Sơn Lập Phái ✦</grad>")
                .glow(true)
                .lore(
                        "&7Tự tay sáng lập Tông Môn riêng,",
                        "&7chiêu mộ đệ tử và xưng bá Tu Tiên Giới!",
                        "",
                        "&#67E8F9▸ &7Điều kiện Cảnh Giới: &6" + reqRealmName + " &8(Cấp " + reqRealm + "+)",
                        "&#67E8F9▸ &7Chi phí Tiền: &a" + TextUtil.formatMoney(costMoney) + "$",
                        "&#67E8F9▸ &7Chi phí Linh Thạch: &#8CC9FB" + TextUtil.formatLong(costLt) + " Linh Thạch",
                        "",
                        "&#48FB6A➜ &fClick để nhập tên Tông Môn trên khung chat!"
                ).build(), e -> {
            plugin.getChatManager().promptInput(player,
                    "Nhập &a<Tên Tông Môn> [Tag] &f(VD: &eCôn Luân Phái CLP&f):",
                    input -> {
                        String[] parts = input.split("\\s+");
                        if (parts.length >= 2 && parts[parts.length - 1].length() <= 5 && parts[parts.length - 1].matches("[A-Za-z0-9]+")) {
                            String tag = parts[parts.length - 1];
                            String name = input.substring(0, input.length() - tag.length()).trim();
                            plugin.getSectManager().createSect(player, name, tag);
                        } else {
                            plugin.getSectManager().createSect(player, input, null);
                        }
                    });
        });

        gui.setButton(24, ItemUtil.of(Material.SPYGLASS)
                .name("<grad:#67E8F9:#38BDF8>&l✦ Thiên Bảng & Xin Gia Nhập ✦</grad>")
                .glow(true)
                .lore(
                        "&7Xem bảng xếp hạng các Tông Môn hùng mạnh",
                        "&7và gửi đơn bái sư nhập môn trực tiếp.",
                        "",
                        "&#67E8F9▸ &7Tổng Tông Môn hiện có: &e" + plugin.getSectManager().getAllSects().size(),
                        "",
                        "&#48FB6A➜ &fClick để mở Thiên Bảng!"
                ).build(), e -> plugin.getGuiManager().openTop(player, 0));

        gui.setButton(22, ItemUtil.of(Material.BOOK)
                .name("&#C9BAFF&l✦ Giới Thiệu Hệ Thống Tông Môn ✦")
                .lore(
                        "&7Chào mừng đạo hữu đến với &#48FB6ATông Môn V2&7!",
                        "",
                        "&#67E8F9▸ &fĐột phá 10 cấp độ Tông Môn & Tâm Pháp",
                        "&#67E8F9▸ &fTụ Linh Trận nhân đôi Linh Khí toàn tông",
                        "&#67E8F9▸ &fĐiểm danh, Nhiệm vụ, Tàng Kinh Các & Kho chung",
                        "&#67E8F9▸ &fNgoại giao Liên Minh & Tông Môn Chiến"
                ).build(), e -> {});

        gui.addCloseButton(40);
        gui.open(player);
    }

    private void openSectDashboard(Player player, Sect sect) {
        ConfigManager cfg = plugin.getConfigManager();
        plugin.getMissionManager().ensureDailyReset(sect);
        SectMember me = sect.getMember(player.getUniqueId());
        ConfigManager.LevelSpec lv = cfg.getLevel(sect.getLevel());
        ConfigManager.LevelSpec nextLv = cfg.getNextLevel(sect.getLevel());

        SectGui gui = new SectGui("<grad:#48FB6A:#A6FB8C>&l✦ " + sect.getName() + " [" + sect.getTag() + "] ✦</grad>", 6, SectGui.Theme.EMERALD);

        // Slot 4: Sect Banner / Overview Skull
        List<String> infoLore = new ArrayList<>();
        infoLore.add("&7" + sect.getDescription());
        infoLore.add("");
        infoLore.add("&#67E8F9▸ &7Tông Chủ: &#FFD700" + sect.getLeaderName());
        infoLore.add("&#67E8F9▸ &7Cấp Tông Môn: &eCấp " + sect.getLevel() + " &8(" + lv.name() + "&8)");
        if (nextLv != null) {
            infoLore.add("&#67E8F9▸ &7Linh Khí Tông: &b" + TextUtil.formatLong(sect.getExp()) + "&7/&b" + TextUtil.formatLong(nextLv.requiredExp())
                    + " " + TextUtil.progressBar(sect.getExp(), nextLv.requiredExp(), 10));
        } else {
            infoLore.add("&#67E8F9▸ &7Linh Khí Tông: &#FFD700Đỉnh Phong (MAX)");
        }
        infoLore.add("&#67E8F9▸ &7Chiến Lực: &#FF8FA3" + TextUtil.formatLong(sect.getPower()) + " &8| &7Thắng/Bại: &a" + sect.getWarWins() + "&7/&c" + sect.getWarLosses());
        infoLore.add("&#67E8F9▸ &7Thành Viên: &a" + plugin.getSectManager().countOnline(sect) + "&7/" + sect.getMembers().size()
                + "&8 (Tối đa " + plugin.getSectManager().getMaxMembers(sect) + ")");
        infoLore.add("&#67E8F9▸ &7Tông Khố: &a" + TextUtil.formatMoney(sect.getBankMoney()) + "$ &8| &#8CC9FB" + TextUtil.formatLong(sect.getBankLinhThach()) + " Linh Thạch");
        infoLore.add("");
        if (me != null) {
            infoLore.add("&#C9BAFF▸ &7Chức vị của bạn: " + me.getRole().getPrefix());
            infoLore.add("&#C9BAFF▸ &7Điểm Cống Hiến: &#48FB6A" + TextUtil.formatLong(me.getContribution()));
        }
        if (me != null && me.getRole().canEditInfo()) {
            infoLore.add("");
            infoLore.add("&eClick Trái: &fSửa mô tả &8| &eClick Phải: &fĐổi tên Tông Môn");
        }

        gui.setButton(4, ItemUtil.skull(sect.getLeaderUuid())
                .name("<grad:#48FB6A:#A6FB8C>&l✦ " + sect.getName() + " &8[&e" + sect.getTag() + "&8]</grad>")
                .lore(infoLore).build(), e -> {
            if (me == null || !me.getRole().canEditInfo()) return;
            if (e.isRightClick()) {
                plugin.getChatManager().promptInput(player, "Nhập &atên Tông Môn mới&f:", name -> {
                    plugin.getSectManager().renameSect(player, name);
                });
            } else {
                plugin.getChatManager().promptInput(player, "Nhập &amô tả mới &fcho Tông Môn:", desc -> {
                    sect.setDescription(desc);
                    plugin.getSectManager().save(sect);
                    player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#9BE8B0✔ &fĐã cập nhật mô tả Tông Môn!"));
                });
            }
        });

        // Row 2: Core Operations
        gui.setButton(20, ItemUtil.of(Material.PLAYER_HEAD)
                .skullOwner(player)
                .name("&#48FB6A&l✦ Đệ Tử & Chức Vị ✦")
                .lore(
                        "&7Xem danh sách toàn bộ đệ tử, Cảnh Giới,",
                        "&7thăng/giáng chức và duyệt đơn xin nhập môn.",
                        "",
                        "&#67E8F9▸ &7Đơn chờ duyệt: &e" + sect.getJoinRequests().size(),
                        "",
                        "&#48FB6A➜ &fClick để mở"
                ).build(), e -> plugin.getGuiManager().openMembers(player, 0));

        gui.setButton(21, ItemUtil.of(Material.GOLD_INGOT)
                .name("&#FFD700&l✦ Tông Khố & Sao Kê ✦")
                .glow(true)
                .lore(
                        "&7Cống nạp Tiền ($) và Linh Thạch vào quỹ",
                        "&7để nhận Điểm Cống Hiến & EXP Tông Môn.",
                        "",
                        "&#67E8F9▸ &7Tiền quỹ: &a" + TextUtil.formatMoney(sect.getBankMoney()) + "$",
                        "&#67E8F9▸ &7Linh Thạch: &#8CC9FB" + TextUtil.formatLong(sect.getBankLinhThach()),
                        "",
                        "&#48FB6A➜ &fClick để mở Tông Khố"
                ).build(), e -> plugin.getGuiManager().openBank(player));

        gui.setButton(22, ItemUtil.of(Material.NETHER_STAR)
                .name("<grad:#FFD700:#FF8FA3>&l✦ Đột Phá Tông Môn ✦</grad>")
                .glow(true)
                .lore(
                        "&7Nâng cấp bậc Tông Môn từ Cấp 1 → 10,",
                        "&7mở rộng giới hạn đệ tử, trang Kho & Tâm Pháp.",
                        "",
                        "&#67E8F9▸ &7Cấp hiện tại: &eCấp " + sect.getLevel() + "/" + cfg.getMaxLevel(),
                        "",
                        "&#48FB6A➜ &fClick để xem lộ trình đột phá"
                ).build(), e -> plugin.getGuiManager().openUpgrade(player));

        gui.setButton(23, ItemUtil.of(Material.BEACON)
                .name("&#8CC9FB&l✦ Tâm Pháp & Tụ Linh Trận ✦")
                .glow(sect.isArrayActive())
                .lore(
                        "&7Nâng cấp 4 Tâm Pháp thụ động tăng Máu,",
                        "&7Công Kích, Phòng Thủ & Hấp Thụ Linh Khí.",
                        "",
                        "&#67E8F9▸ &7Tụ Linh Trận: " + (sect.isArrayActive() ? "&#48FB6A&lĐANG HOẠT ĐỘNG" : "&7Chưa kích hoạt"),
                        "",
                        "&#48FB6A➜ &fClick để mở"
                ).build(), e -> plugin.getGuiManager().openBuffs(player));

        gui.setButton(24, ItemUtil.of(Material.ENDER_CHEST)
                .name("&#C9BAFF&l✦ Kho Tông Môn (Shared Vault) ✦")
                .lore(
                        "&7Kho chứa vật phẩm dùng chung toàn tông môn",
                        "&7(phân quyền theo chức vị, chống dupe 100%).",
                        "",
                        "&#67E8F9▸ &7Số trang đã mở: &a" + lv.vaultPages() + "&7/3 trang",
                        "&#67E8F9▸ &7Quyền của bạn: " + (me != null && me.getRole().canWithdrawVault()
                                ? "&aCất & Rút" : (me != null && me.getRole().canDepositVault() ? "&eChỉ Cất Vào" : "&7Chỉ Xem")),
                        "",
                        "&#48FB6A➜ &fClick Trái: &fTrang 1 &8| &eClick Phải: &fChọn trang"
                ).build(), e -> {
            if (e.isRightClick() && lv.vaultPages() > 1) {
                openVaultSelector(player, sect, lv.vaultPages());
            } else {
                plugin.getVaultManager().openVault(player, 1);
            }
        });

        // Row 3: Activities, Shop, Diplomacy, Top
        boolean checkedIn = sect.getCheckInMembers().contains(player.getUniqueId());
        gui.setButton(29, ItemUtil.of(checkedIn ? Material.WRITTEN_BOOK : Material.WRITABLE_BOOK)
                .name("&#48FB6A&l✦ Điểm Danh & Nhiệm Vụ ✦")
                .glow(!checkedIn)
                .lore(
                        "&7Điểm danh mỗi ngày nhận Linh Khí, Linh Thạch",
                        "&7và cùng đồng môn hoàn thành Nhiệm Vụ Tông Môn.",
                        "",
                        "&#67E8F9▸ &7Trạng thái hôm nay: " + (checkedIn ? "&#9BE8B0✔ Đã điểm danh" : "&#FFD700❗ Chưa điểm danh"),
                        "&#67E8F9▸ &7Toàn tông điểm danh: &e" + sect.getCheckInMembers().size() + " đệ tử",
                        "",
                        "&#48FB6A➜ &fClick để mở"
                ).build(), e -> plugin.getGuiManager().openMissions(player));

        gui.setButton(30, ItemUtil.of(Material.EMERALD)
                .name("&#9BE8B0&l✦ Tàng Kinh Các (Shop Cống Hiến) ✦")
                .glow(true)
                .lore(
                        "&7Dùng Điểm Cống Hiến để đổi Linh Thạch,",
                        "&7Ngân Lượng, Tụ Linh Đan và bảo vật quý.",
                        "",
                        "&#67E8F9▸ &7Cống Hiến hiện có: &#48FB6A" + (me != null ? TextUtil.formatLong(me.getContribution()) : "0"),
                        "",
                        "&#48FB6A➜ &fClick để mua sắm"
                ).build(), e -> plugin.getGuiManager().openShop(player));

        gui.setButton(31, ItemUtil.of(Material.DIAMOND_SWORD)
                .hideAll()
                .name("&#FF8FA3&l✦ Ngoại Giao & Tông Môn Chiến ✦")
                .lore(
                        "&7Quản lý Liên Minh, Đối Địch, Bảo vệ đồng môn",
                        "&7và phát động Tông Môn Chiến tranh đoạt vinh dự.",
                        "",
                        "&#67E8F9▸ &7Bảo vệ đồng môn: " + (sect.isFriendlyFireProtection() ? "&#9BE8B0BẬT" : "&#FF8FA3TẮT"),
                        "&#67E8F9▸ &7Tông Môn Chiến: " + (plugin.getWarManager().getActiveWar(sect.getId()) != null
                                ? "&#FF8FA3&lĐANG GIAO CHIẾN!" : "&7Hòa bình"),
                        "",
                        "&#48FB6A➜ &fClick để mở"
                ).build(), e -> plugin.getGuiManager().openDiplomacy(player));

        gui.setButton(32, ItemUtil.of(Material.GOLD_BLOCK)
                .name("&#FFD700&l✦ Thiên Bảng Tông Môn ✦")
                .lore(
                        "&7Bảng xếp hạng toàn bộ Tông Môn trên server",
                        "&7theo Chiến Lực và Cấp Độ.",
                        "",
                        "&#48FB6A➜ &fClick để xem Thiên Bảng"
                ).build(), e -> plugin.getGuiManager().openTop(player, 0));

        ChatManager.ChatMode curChat = plugin.getChatManager().getMode(player.getUniqueId());
        String modeLabel = switch (curChat) {
            case SECT -> "&#48FB6A&lChat Tông Môn (Truyền Âm)";
            case ALLY -> "&#8CC9FB&lChat Liên Minh";
            default -> "&f&lChat Tổng (Thế Giới)";
        };
        gui.setButton(33, ItemUtil.of(Material.PAPER)
                .name("&#A6FB8C&l✦ Thiên Lý Truyền Âm (Đổi Kênh Chat) ✦")
                .glow(curChat != ChatManager.ChatMode.PUBLIC)
                .lore(
                        "&7Chuyển đổi giữa Chat Tổng, Chat Tông Môn",
                        "&7và Chat Liên Minh (tương thích 100% ProtocolChat).",
                        "&7Mẹo: Gõ &a@<tin> &7chat Tông hoặc &b!<tin> &7chat Liên Minh!",
                        "",
                        "&#67E8F9▸ &7Kênh hiện tại: " + modeLabel,
                        "",
                        "&#48FB6A➜ &fClick Trái: &fBật/Tắt Chat Tông Môn",
                        "&#8CC9FB➜ &fClick Phải: &fBật/Tắt Chat Liên Minh",
                        "&eShift + Click: &fVề ngay Chat Tổng"
                ).build(), e -> {
            if (e.isShiftClick()) {
                plugin.getChatManager().setPublicMode(player);
            } else if (e.isRightClick()) {
                plugin.getChatManager().toggleMode(player, ChatManager.ChatMode.ALLY);
            } else {
                plugin.getChatManager().toggleMode(player, ChatManager.ChatMode.SECT);
            }
            openSectDashboard(player, sect);
        });

        // Bottom controls
        gui.addCloseButton(49);

        if (me != null && me.getRole().canDisband()) {
            gui.setButton(53, ItemUtil.of(Material.TNT)
                    .name("&#FF8FA3&l✖ Giải Tán Tông Môn")
                    .lore("&7Xóa vĩnh viễn Tông Môn này.", "&cClick để xác nhận.")
                    .build(), e -> openConfirmDisband(player, sect));
        } else {
            gui.setButton(53, ItemUtil.of(Material.OAK_DOOR)
                    .name("&#FFC98A&l✖ Xuất Môn (Rời Tông Môn)")
                    .lore("&7Rời khỏi Tông Môn hiện tại.", "&eClick để xác nhận.")
                    .build(), e -> {
                player.closeInventory();
                plugin.getSectManager().leaveSect(player);
            });
        }

        gui.open(player);
    }

    private void openVaultSelector(Player player, Sect sect, int unlockedPages) {
        SectGui gui = new SectGui("<grad:#C9BAFF:#8CC9FB>&l✦ CHỌN TRANG KHO TÔNG MÔN ✦</grad>", 3, SectGui.Theme.AMETHYST);
        int[] slots = {11, 13, 15};
        for (int p = 1; p <= 3; p++) {
            final int page = p;
            boolean openable = page <= unlockedPages;
            gui.setButton(slots[p - 1], ItemUtil.of(openable ? Material.ENDER_CHEST : Material.RED_STAINED_GLASS)
                    .name((openable ? "&#48FB6A&lKho Trang " : "&#FF8FA3&lKhóa - Trang ") + page)
                    .glow(openable)
                    .lore(openable
                            ? List.of("&7Nhấn để mở Kho Tông Môn trang " + page + ".")
                            : List.of("&cCần đột phá Cấp Tông Môn cao hơn để mở khóa!"))
                    .build(), e -> {
                if (openable) plugin.getVaultManager().openVault(player, page);
                else player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            });
        }
        gui.addBackButton(22, () -> open(player));
        gui.open(player);
    }

    private void openConfirmDisband(Player player, Sect sect) {
        SectGui gui = new SectGui("&#FF8FA3&l⚠ XÁC NHẬN GIẢI TÁN TÔNG MÔN", 3, SectGui.Theme.CRIMSON);
        gui.setButton(11, ItemUtil.of(Material.RED_CONCRETE)
                .name("&#FF8FA3&l✔ XÁC NHẬN GIẢI TÁN")
                .lore("&cHành động này không thể hoàn tác!", "&7Toàn bộ quỹ, kho & cấp độ sẽ bị xóa.")
                .build(), e -> {
            player.closeInventory();
            plugin.getSectManager().disbandSect(sect, player.getName());
        });
        gui.setButton(15, ItemUtil.of(Material.LIME_CONCRETE)
                .name("&#9BE8B0&l✖ HỦY BỎ")
                .lore("&7Quay lại giao diện Tông Môn.")
                .build(), e -> open(player));
        gui.open(player);
    }
}
