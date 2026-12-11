package me.sfclog.tutienwar.gui;

import me.sfclog.tutienwar.util.ItemUtil;
import me.sfclog.tutienwar.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class WarGui implements InventoryHolder {

    public enum Theme {
        CRIMSON(Material.RED_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE, Material.YELLOW_STAINED_GLASS_PANE),
        GOLD(Material.YELLOW_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE),
        EMERALD(Material.LIME_STAINED_GLASS_PANE, Material.GREEN_STAINED_GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE);

        final Material p1, p2, hi;
        Theme(Material p1, Material p2, Material hi) { this.p1 = p1; this.p2 = p2; this.hi = hi; }
    }

    private final Inventory inventory;
    private final int rows;
    private final Theme theme;
    private final List<Integer> perimeter = new ArrayList<>();
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    public WarGui(String title, int rows, Theme theme) {
        this.rows = Math.max(3, Math.min(6, rows));
        this.theme = theme == null ? Theme.CRIMSON : theme;
        this.inventory = Bukkit.createInventory(this, this.rows * 9, TextUtil.comp(title));
        for (int c = 0; c < 9; c++) perimeter.add(c);
        for (int r = 1; r < this.rows - 1; r++) perimeter.add(r * 9 + 8);
        for (int c = 8; c >= 0; c--) perimeter.add((this.rows - 1) * 9 + c);
        for (int r = this.rows - 2; r >= 1; r--) perimeter.add(r * 9);
        ItemStack dark = ItemUtil.of(Material.BLACK_STAINED_GLASS_PANE).name("&r").build();
        for (int s : perimeter) inventory.setItem(s, dark);
    }

    public void tickBorder(int frame) {
        int len = perimeter.size();
        if (len == 0) return;
        int h1 = frame % len;
        int h2 = (frame + len / 2) % len;
        ItemStack dark = ItemUtil.of(Material.BLACK_STAINED_GLASS_PANE).name("&r").build();
        ItemStack p1 = ItemUtil.of(theme.p1).name("&r").build();
        ItemStack p2 = ItemUtil.of(theme.p2).name("&r").build();
        ItemStack hi = ItemUtil.of(theme.hi).name("&r").build();
        for (int i = 0; i < len; i++) {
            int slot = perimeter.get(i);
            if (actions.containsKey(slot)) continue;
            int d = Math.min((i - h1 + len) % len, (i - h2 + len) % len);
            inventory.setItem(slot, d == 0 ? hi : (d == 1 ? p1 : (d == 2 ? p2 : dark)));
        }
    }

    public void setButton(int slot, ItemStack item, Consumer<InventoryClickEvent> onClick) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        inventory.setItem(slot, item);
        actions.put(slot, onClick);
    }

    public void addBackButton(int slot, Runnable onBack) {
        setButton(slot, ItemUtil.of(Material.ARROW).name("&#8CC9FB&l◀ Quay Lại").lore("&7Về Trung Tâm Tông Môn Chiến.").build(), e -> {
            if (e.getWhoClicked() instanceof Player p) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            onBack.run();
        });
    }

    public void addCloseButton(int slot) {
        setButton(slot, ItemUtil.of(Material.BARRIER).name("&#FF8FA3&l✖ Đóng").build(), e -> e.getWhoClicked().closeInventory());
    }

    public void handleClick(InventoryClickEvent e) {
        e.setCancelled(true);
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(inventory)) return;
        Consumer<InventoryClickEvent> act = actions.get(e.getSlot());
        if (act != null) act.accept(e);
    }

    public void open(Player p) {
        p.openInventory(inventory);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
