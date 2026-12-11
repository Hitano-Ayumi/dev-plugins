package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class BuffGui {

    private static final int[] BUFF_SLOTS = {19, 21, 23, 25};

    private final Main plugin;

    public BuffGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        ConfigManager cfg = plugin.getConfigManager();
        int maxAllowedBySect = cfg.getLevel(sect.getLevel()).maxBuffLevel();

        SectGui gui = new SectGui("<grad:#8CC9FB:#48FB6A>&l✦ TÂM PHÁP & TỤ LINH TRẬN ✦</grad>", 5, SectGui.Theme.CYAN);

        // Slot 4: Tu Linh Tran Active Buff
        long now = System.currentTimeMillis();
        int reqLv = cfg.getBuffsCfg().getInt("TuLinhTran.RequiredSectLevel", 3);
        double arrayMoney = cfg.getBuffsCfg().getDouble("TuLinhTran.CostMoney", 300000.0);
        long arrayLt = cfg.getBuffsCfg().getLong("TuLinhTran.CostLinhThach", 150L);
        long arrayDur = cfg.getBuffsCfg().getLong("TuLinhTran.DurationSeconds", 1800L);

        List<String> arrayLore = new ArrayList<>();
        arrayLore.add("&7Kích hoạt Đại Trận toàn Tông Môn:");
        arrayLore.add(" &8• &bNhân đôi Linh Khí &7từ Hấp Linh Đại Pháp + thưởng thêm mỗi phút");
        arrayLore.add(" &8• &aTăng x1.5 Điểm Cống Hiến &7khi điểm danh & nạp quỹ");
        arrayLore.add(" &8• &eThời lượng: &f" + TextUtil.formatDuration(arrayDur));
        arrayLore.add("");
        arrayLore.add("&#67E8F9▸ &7Yêu cầu: &eTông Môn Cấp " + reqLv + "+");
        arrayLore.add("&#67E8F9▸ &7Chi phí quỹ: &a" + TextUtil.formatMoney(arrayMoney) + "$ &8| &#8CC9FB" + arrayLt + " LT");
        arrayLore.add("");
        if (sect.isArrayActive()) {
            arrayLore.add("&#48FB6A&l● ĐANG HOẠT ĐỘNG &7(Còn " + TextUtil.formatDuration((sect.getArrayEndTime() - now) / 1000L) + ")");
        } else if (now < sect.getArrayCooldownEnd()) {
            arrayLore.add("&#FFC98A⏳ Đang hồi linh mạch (" + TextUtil.formatDuration((sect.getArrayCooldownEnd() - now) / 1000L) + ")");
        } else {
            arrayLore.add("&#48FB6A➜ &fClick để kích hoạt Tụ Linh Trận! &7(Phó Tông Chủ+)");
        }

        gui.setButton(4, ItemUtil.of(Material.BEACON)
                .name("<grad:#48FB6A:#8CC9FB>&l✦ TỤ LINH ĐẠI TRẬN ✦</grad>")
                .glow(sect.isArrayActive())
                .lore(arrayLore).build(), e -> {
            plugin.getBuffManager().activateTuLinhTran(player);
            open(player);
        });

        // 4 Passive Tam Phap Buffs
        int idx = 0;
        for (ConfigManager.BuffSpec spec : cfg.getBuffs().values()) {
            if (idx >= BUFF_SLOTS.length) break;
            int curLv = sect.getBuffLevel(spec.id());
            int cap = Math.min(spec.maxLevels(), maxAllowedBySect);

            List<String> lore = new ArrayList<>(spec.description());
            lore.add("");
            lore.add("&#67E8F9▸ &7Cấp hiện tại: &e" + curLv + "&7/&a" + spec.maxLevels() + " &8(Mở tối đa: " + cap + ")");
            lore.add("&#67E8F9▸ &7Hiệu lực hiện tại: &#48FB6A+" + spec.valueAt(curLv));
            if (curLv < spec.maxLevels()) {
                lore.add("&#67E8F9▸ &7Cấp kế tiếp: &e+" + spec.valueAt(curLv + 1));
                lore.add("&#67E8F9▸ &7Chi phí quỹ: &a" + TextUtil.formatMoney(spec.nextCostMoney(curLv)) + "$ &8| &#8CC9FB" + spec.nextCostLt(curLv) + " LT");
                lore.add("");
                if (curLv >= cap) {
                    lore.add("&#FF8FA3✖ Cần đột phá cấp Tông Môn cao hơn để nâng tiếp!");
                } else {
                    lore.add("&#48FB6A➜ &fClick để nâng cấp Tâm Pháp! &7(Phó Tông Chủ+)");
                }
            } else {
                lore.add("");
                lore.add("&#FFD700✔ Đã đạt Viên Mãn (MAX)");
            }

            gui.setButton(BUFF_SLOTS[idx], ItemUtil.ofName(spec.icon(), Material.BOOK)
                    .name(spec.name() + " &8[&eLv." + curLv + "&8]")
                    .glow(curLv > 0)
                    .hideAll()
                    .lore(lore).build(), e -> {
                plugin.getBuffManager().upgradeBuff(player, spec.id());
                open(player);
            });
            idx++;
        }

        gui.addBackButton(36, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(40);
        gui.open(player);
    }
}
