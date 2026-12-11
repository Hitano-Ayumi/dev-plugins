package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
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

public class SectGui implements InventoryHolder {

    public enum Theme {
        EMERALD(Material.LIME_STAINED_GLASS_PANE, Material.GREEN_STAINED_GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE),
        CYAN(Material.CYAN_STAINED_GLASS_PANE, Material.LIGHT_BLUE_STAINED_GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE),
        GOLD(Material.YELLOW_STAINED_GLASS_PANE, Material.ORANGE_STAINED_GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE),
        CRIMSON(Material.RED_STAINED_GLASS_PANE, Material.MAGENTA_STAINED_GLASS_PANE, Material.PINK_STAINED_GLASS_PANE),
        AMETHYST(Material.PURPLE_STAINED_GLASS_PANE, Material.MAGENTA_STAINED_GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE);

        final Material primary;
        final Material secondary;
        final Material highlight;

        Theme(Material primary, Material secondary, Material highlight) {
            this.primary = primary;
            this.secondary = secondary;
            this.highlight = highlight;
        }
    }

    private final Inventory inventory;
    private final int rows;
    private final Theme theme;
    private final List<Integer> perimeterSlots = new ArrayList<>();
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    public SectGui(String title, int rows, Theme theme) {
        this.rows = Math.max(3, Math.min(6, rows));
        this.theme = theme == null ? Theme.EMERALD : theme;
        this.inventory = Bukkit.createInventory(this, this.rows * 9, TextUtil.comp(title));
        computePerimeter();
        fillBorderStatic();
    }

    private void computePerimeter() {
        // Top row left->right
        for (int c = 0; c < 9; c++) perimeterSlots.add(c);
        // Right column top->bottom
        for (int r = 1; r < rows - 1; r++) perimeterSlots.add(r * 9 + 8);
        // Bottom row right->left
        for (int c = 8; c >= 0; c--) perimeterSlots.add((rows - 1) * 9 + c);
        // Left column bottom->top
        for (int r = rows - 2; r >= 1; r--) perimeterSlots.add(r * 9);
    }

    private void fillBorderStatic() {
        ItemStack dark = ItemUtil.of(Material.BLACK_STAINED_GLASS_PANE).name("&r").build();
        for (int slot : perimeterSlots) {
            inventory.setItem(slot, dark);
        }
    }

    /**
     * Updates chasing-light perimeter border matching MagicMenu 3FMC aesthetic,
     * skipping any perimeter slot that has a functional button bound to it.
     */
    public void tickBorder(int frame) {
        int len = perimeterSlots.size();
        if (len == 0) return;
        int head1 = frame % len;
        int head2 = (frame + len / 2) % len;

        ItemStack dark = ItemUtil.of(Material.BLACK_STAINED_GLASS_PANE).name("&r").build();
        ItemStack p1 = ItemUtil.of(theme.primary).name("&r").build();
        ItemStack p2 = ItemUtil.of(theme.secondary).name("&r").build();
        ItemStack hi = ItemUtil.of(theme.highlight).name("&r").build();

        for (int i = 0; i < len; i++) {
            int slot = perimeterSlots.get(i);
            if (actions.containsKey(slot)) continue;
            int d1 = (i - head1 + len) % len;
            int d2 = (i - head2 + len) % len;
            int dist = Math.min(d1, d2);
            if (dist == 0) {
                inventory.setItem(slot, hi);
            } else if (dist == 1) {
                inventory.setItem(slot, p1);
            } else if (dist == 2) {
                inventory.setItem(slot, p2);
            } else {
                inventory.setItem(slot, dark);
            }
        }
    }

    public void setItem(int slot, ItemStack item) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        inventory.setItem(slot, item);
    }

    public void setButton(int slot, ItemStack item, Consumer<InventoryClickEvent> onClick) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        inventory.setItem(slot, item);
        actions.put(slot, onClick);
    }

    public void addBackButton(int slot, Runnable onBack) {
        setButton(slot, ItemUtil.of(Material.ARROW)
                .name("&#8CC9FB&l◀ Quay Lại")
                .lore("&7Trở về giao diện chính Tông Môn.")
                .build(), e -> {
            if (e.getWhoClicked() instanceof Player p) {
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.1f);
            }
            onBack.run();
        });
    }

    public void addCloseButton(int slot) {
        setButton(slot, ItemUtil.of(Material.BARRIER)
                .name("&#FF8FA3&l✖ Đóng Giao Diện")
                .lore("&7Nhấn để đóng menu.")
                .build(), e -> e.getWhoClicked().closeInventory());
    }

    public void handleClick(InventoryClickEvent e) {
        e.setCancelled(true);
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(inventory)) return;
        Consumer<InventoryClickEvent> action = actions.get(e.getSlot());
        if (action != null) {
            if (e.getWhoClicked() instanceof Player p) {
                p.playSound(p.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.55f, 1.3f);
            }
            action.accept(e);
        }
    }

    public void open(Player player) {
        player.openInventory(inventory);
        player.playSound(player.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.65f, 1.2f);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
