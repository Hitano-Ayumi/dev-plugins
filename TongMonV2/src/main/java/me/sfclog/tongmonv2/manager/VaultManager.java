package me.sfclog.tongmonv2.manager;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared live Inventory per sect page to prevent concurrent item duplication.
 */
public class VaultManager {

    public static final class VaultHolder implements InventoryHolder {
        private final String sectId;
        private final int page;
        private Inventory inventory;

        public VaultHolder(String sectId, int page) {
            this.sectId = sectId;
            this.page = page;
        }

        public String getSectId() { return sectId; }
        public int getPage() { return page; }
        public void setInventory(Inventory inventory) { this.inventory = inventory; }

        @Override
        public @NotNull Inventory getInventory() { return inventory; }
    }

    private final Main plugin;
    // Key: sectId + ":" + page
    private final Map<String, Inventory> liveVaults = new ConcurrentHashMap<>();

    public VaultManager(Main plugin) {
        this.plugin = plugin;
    }

    public void openVault(Player player, int page) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) {
            plugin.getConfigManager().send(player, "Common.NotInSect");
            return;
        }
        int unlocked = plugin.getConfigManager().getLevel(sect.getLevel()).vaultPages();
        if (page < 1 || page > unlocked) {
            player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                    + "&#FF8FA3✘ &fKho Tông Môn trang &e" + page + " &fchưa mở khóa! (Hiện mở: &a" + unlocked + " trang&f)"));
            return;
        }

        String key = sect.getId() + ":" + page;
        Inventory inv = liveVaults.computeIfAbsent(key, k -> {
            VaultHolder holder = new VaultHolder(sect.getId(), page);
            Inventory created = Bukkit.createInventory(holder, 54,
                    TextUtil.comp("<grad:#48FB6A:#A6FB8C>&l✦ KHO TÔNG MÔN (TRANG " + page + ") ✦</grad>"));
            holder.setInventory(created);
            String data = sect.getVaultPages().get(page);
            if (data != null && !data.isEmpty()) {
                ItemUtil.deserializeIntoInventory(data, created);
            }
            return created;
        });

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.7f, 1.1f);
    }

    public void handleVaultClick(InventoryClickEvent e, VaultHolder holder) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        Sect sect = plugin.getSectManager().getSectById(holder.getSectId());
        if (sect == null) {
            e.setCancelled(true);
            player.closeInventory();
            return;
        }
        SectMember member = sect.getMember(player.getUniqueId());
        if (member == null) {
            e.setCancelled(true);
            player.closeInventory();
            return;
        }

        // NGOAI_MON: read-only viewer
        if (!member.getRole().canDepositVault()) {
            e.setCancelled(true);
            player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                    + "&#FF8FA3✘ &fĐệ Tử Ngoại Môn chỉ được xem Kho Tông Môn! Cần chức vị &aNội Môn+ &fđể cất vật phẩm."));
            return;
        }

        // NOI_MON: can deposit into top vault, cannot withdraw from top vault
        if (!member.getRole().canWithdrawVault()) {
            boolean clickedTop = e.getClickedInventory() != null && e.getClickedInventory().equals(holder.getInventory());
            boolean takingFromTop = clickedTop && e.getCurrentItem() != null && !e.getCurrentItem().getType().isAir();
            if (takingFromTop || (clickedTop && e.isShiftClick())) {
                e.setCancelled(true);
                player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                        + "&#FF8FA3✘ &fChỉ &#C9BAFFTrưởng Lão &ftrở lên mới có quyền rút vật phẩm khỏi Kho Tông Môn!"));
            }
        }
    }

    public void handleVaultDrag(InventoryDragEvent e, VaultHolder holder) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        Sect sect = plugin.getSectManager().getSectById(holder.getSectId());
        if (sect == null) { e.setCancelled(true); return; }
        SectMember member = sect.getMember(player.getUniqueId());
        if (member == null || !member.getRole().canDepositVault()) {
            e.setCancelled(true);
        }
    }

    public void saveVault(VaultHolder holder) {
        Sect sect = plugin.getSectManager().getSectById(holder.getSectId());
        if (sect == null) return;
        String serialized = ItemUtil.serializeInventory(holder.getInventory());
        sect.getVaultPages().put(holder.getPage(), serialized);
        plugin.getSectManager().save(sect);
    }

    public void saveAllLoadedVaults() {
        for (Map.Entry<String, Inventory> entry : liveVaults.entrySet()) {
            Inventory inv = entry.getValue();
            if (inv.getHolder() instanceof VaultHolder vh) {
                Sect sect = plugin.getSectManager().getSectById(vh.getSectId());
                if (sect != null) {
                    sect.getVaultPages().put(vh.getPage(), ItemUtil.serializeInventory(inv));
                }
            }
        }
    }

    public void closeAndRemoveVaults(String sectId) {
        for (String key : new ArrayList<>(liveVaults.keySet())) {
            if (key.startsWith(sectId + ":")) {
                Inventory inv = liveVaults.remove(key);
                if (inv != null) {
                    for (HumanEntity viewer : new ArrayList<>(inv.getViewers())) {
                        viewer.closeInventory();
                    }
                }
            }
        }
    }
}
