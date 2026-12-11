package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;

public class GuiManager {

    private final Main plugin;
    private final MainSectGui mainGui;
    private final MemberListGui memberGui;
    private final UpgradeGui upgradeGui;
    private final BankGui bankGui;
    private final BuffGui buffGui;
    private final MissionGui missionGui;
    private final ShopGui shopGui;
    private final DiplomacyGui diplomacyGui;
    private final TopSectGui topGui;

    private int animFrame = 0;

    public GuiManager(Main plugin) {
        this.plugin = plugin;
        this.mainGui = new MainSectGui(plugin);
        this.memberGui = new MemberListGui(plugin);
        this.upgradeGui = new UpgradeGui(plugin);
        this.bankGui = new BankGui(plugin);
        this.buffGui = new BuffGui(plugin);
        this.missionGui = new MissionGui(plugin);
        this.shopGui = new ShopGui(plugin);
        this.diplomacyGui = new DiplomacyGui(plugin);
        this.topGui = new TopSectGui(plugin);
    }

    public void startAnimationTask() {
        if (!plugin.getConfigManager().getConfig().getBoolean("Gui.AnimatedBorder", true)) return;
        long interval = Math.max(2L, plugin.getConfigManager().getConfig().getLong("Gui.BorderTickInterval", 4L));
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            animFrame++;
            for (Player p : Bukkit.getOnlinePlayers()) {
                InventoryHolder holder = p.getOpenInventory().getTopInventory().getHolder();
                if (holder instanceof SectGui sectGui) {
                    sectGui.tickBorder(animFrame);
                }
            }
        }, interval, interval);
    }

    public void openMain(Player player) { mainGui.open(player); }
    public void openMembers(Player player, int page) { memberGui.open(player, page); }
    public void openUpgrade(Player player) { upgradeGui.open(player); }
    public void openBank(Player player) { bankGui.open(player); }
    public void openBuffs(Player player) { buffGui.open(player); }
    public void openMissions(Player player) { missionGui.open(player); }
    public void openShop(Player player) { shopGui.open(player); }
    public void openDiplomacy(Player player) { diplomacyGui.open(player); }
    public void openTop(Player player, int page) { topGui.open(player, page); }
}
