package me.sfclog.tutienwar.util;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.Arrays;
import java.util.List;

public final class ItemUtil {

    private ItemUtil() {}

    public static Builder of(Material mat) {
        return new Builder(mat == null ? Material.STONE : mat);
    }

    public static Builder skullByName(String playerName) {
        Builder b = new Builder(Material.PLAYER_HEAD);
        if (playerName != null && !playerName.isBlank()) {
            OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(playerName);
            if (op == null) {
                op = Bukkit.getPlayerExact(playerName);
            }
            if (op != null) b.skullOwner(op);
        }
        return b;
    }

    public static final class Builder {
        private final ItemStack stack;
        private final ItemMeta meta;

        private Builder(Material mat) {
            this.stack = new ItemStack(mat);
            this.meta = stack.getItemMeta();
        }

        public Builder name(String name) {
            if (meta != null && name != null) meta.displayName(TextUtil.comp(name));
            return this;
        }

        public Builder lore(List<String> lines) {
            if (meta != null && lines != null) meta.lore(TextUtil.compList(lines));
            return this;
        }

        public Builder lore(String... lines) {
            return lore(Arrays.asList(lines));
        }

        public Builder glow(boolean enabled) {
            if (meta != null && enabled) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            return this;
        }

        public Builder hideAll() {
            if (meta != null) meta.addItemFlags(ItemFlag.values());
            return this;
        }

        public Builder skullOwner(OfflinePlayer owner) {
            if (meta instanceof SkullMeta sm && owner != null) sm.setOwningPlayer(owner);
            return this;
        }

        public ItemStack build() {
            if (meta != null) stack.setItemMeta(meta);
            return stack;
        }
    }
}
