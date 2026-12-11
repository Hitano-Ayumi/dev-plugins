package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.MissionProgress;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class MissionGui {

    private static final int[] MILESTONE_SLOTS = {12, 14, 16};
    private static final int[] MISSION_SLOTS = {28, 30, 32, 34};

    private final Main plugin;

    public MissionGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        plugin.getMissionManager().ensureDailyReset(sect);
        ConfigManager cfg = plugin.getConfigManager();

        SectGui gui = new SectGui("<grad:#48FB6A:#A6FB8C>&l✦ ĐIỂM DANH & NHIỆM VỤ TÔNG MÔN ✦</grad>", 6, SectGui.Theme.EMERALD);

        // Slot 10: Personal Check-In button
        boolean checked = sect.getCheckInMembers().contains(player.getUniqueId());
        gui.setButton(10, ItemUtil.of(checked ? Material.LIME_DYE : Material.SUNFLOWER)
                .name(checked ? "&#9BE8B0&l✔ Đã Điểm Danh Hôm Nay" : "&#FFD700&l✦ Điểm Danh Tông Môn ✦")
                .glow(!checked)
                .lore(
                        "&7Điểm danh hằng ngày để nhận quà và tích lũy",
                        "&7mốc phúc lợi tập thể cho toàn Tông Môn.",
                        "",
                        "&#67E8F9▸ &7Thưởng: &a+" + cfg.getMissionsCfg().getLong("CheckIn.RewardContribution", 25) + " Cống Hiến",
                        "&#67E8F9▸ &7Linh Khí: &b+" + cfg.getMissionsCfg().getLong("CheckIn.RewardLinhKhi", 50)
                                + " &8| &#8CC9FB+" + cfg.getMissionsCfg().getLong("CheckIn.RewardLinhThach", 2) + " LT",
                        "&#67E8F9▸ &7Toàn tông hôm nay: &e" + sect.getCheckInMembers().size() + " đệ tử",
                        "",
                        checked ? "&7Hẹn gặp lại đạo hữu vào ngày mai!" : "&#48FB6A➜ &fClick để điểm danh ngay!"
                ).build(), e -> {
            if (!checked) {
                plugin.getMissionManager().checkIn(player);
                open(player);
            }
        });

        // Milestones row (slots 12, 14, 16)
        int mIdx = 0;
        int checkCount = sect.getCheckInMembers().size();
        for (ConfigManager.MilestoneSpec ms : cfg.getMilestones().values()) {
            if (mIdx >= MILESTONE_SLOTS.length) break;
            Set<UUID> claimed = sect.getMilestoneClaimed().get(ms.id());
            boolean already = claimed != null && claimed.contains(player.getUniqueId());
            boolean ready = checkCount >= ms.requiredCount() && !already;

            Material mat = already ? Material.MINECART : (ready ? Material.CHEST_MINECART : Material.BARREL);
            gui.setButton(MILESTONE_SLOTS[mIdx], ItemUtil.of(mat)
                    .name(ms.name())
                    .glow(ready)
                    .lore(
                            "&#67E8F9▸ &7Tiến độ: &e" + checkCount + "&7/&a" + ms.requiredCount() + " đệ tử",
                            "&#67E8F9▸ &7Thưởng cá nhân: &a+" + ms.rewardContribution() + " Cống Hiến &8| &#8CC9FB+" + ms.rewardLinhThach() + " LT",
                            "&#67E8F9▸ &7Thưởng Tông Môn: &b+" + ms.rewardSectExp() + " EXP",
                            "",
                            already ? "&#9BE8B0✔ Đã nhận hôm nay"
                                    : (ready ? "&#FFD700➜ &fClick để nhận rương phúc lợi!" : "&7Chưa đủ số lượng điểm danh.")
                    ).build(), e -> {
                if (ready) {
                    plugin.getMissionManager().claimMilestone(player, ms.id());
                    open(player);
                }
            });
            mIdx++;
        }

        // Daily Sect Missions row (slots 28, 30, 32, 34)
        int qIdx = 0;
        for (ConfigManager.MissionSpec spec : cfg.getMissions().values()) {
            if (qIdx >= MISSION_SLOTS.length) break;
            MissionProgress mp = sect.getMissionProgress().get(spec.id());
            long prog = mp == null ? 0L : mp.getProgress();
            boolean done = mp != null && mp.isCompleted();
            boolean claimed = mp != null && mp.getClaimedBy().contains(player.getUniqueId());

            List<String> lore = new ArrayList<>(spec.description());
            lore.add("");
            lore.add("&#67E8F9▸ &7Tiến độ: &f" + prog + "&7/&a" + spec.target() + " " + TextUtil.progressBar(prog, spec.target(), 10));
            lore.add("&#67E8F9▸ &7Thưởng Tông: &b+" + spec.rewardSectExp() + " EXP &8| &#FF8FA3+" + spec.rewardPower() + " Chiến Lực");
            lore.add("&#67E8F9▸ &7Thưởng Cá Nhân: &a+" + spec.rewardContribution() + " Cống Hiến &8| &#8CC9FB+" + spec.rewardLinhThach() + " LT");
            lore.add("");
            if (claimed) {
                lore.add("&#9BE8B0✔ Bạn đã nhận thưởng nhiệm vụ này!");
            } else if (done) {
                lore.add("&#FFD700➜ &fNhiệm vụ đã hoàn thành! Click để nhận thưởng!");
            } else {
                lore.add("&7Hãy cùng đồng môn thực hiện để hoàn thành!");
            }

            gui.setButton(MISSION_SLOTS[qIdx], ItemUtil.ofName(spec.icon(), Material.BOOK)
                    .name(spec.name())
                    .glow(done && !claimed)
                    .hideAll()
                    .lore(lore).build(), e -> {
                if (done && !claimed) {
                    plugin.getMissionManager().claimMissionReward(player, spec.id());
                    open(player);
                }
            });
            qIdx++;
        }

        gui.addBackButton(45, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(49);
        gui.open(player);
    }
}
