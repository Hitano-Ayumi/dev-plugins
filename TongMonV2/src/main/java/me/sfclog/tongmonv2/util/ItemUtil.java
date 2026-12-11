package me.sfclog.tongmonv2.util;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public final class ItemUtil {

    private ItemUtil() {}

    public static Builder of(Material material) {
        return new Builder(material == null ? Material.STONE : material);
    }

    public static Builder ofName(String materialName, Material fallback) {
        Material m = Material.matchMaterial(materialName == null ? "" : materialName);
        return new Builder(m != null ? m : fallback);
    }

    public static Builder skull(UUID playerUuid) {
        Builder b = new Builder(Material.PLAYER_HEAD);
        if (playerUuid != null) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(playerUuid);
            b.skullOwner(op);
        }
        return b;
    }

    public static final class Builder {
        private final ItemStack stack;
        private final ItemMeta meta;

        private Builder(Material material) {
            this.stack = new ItemStack(material);
            this.meta = this.stack.getItemMeta();
        }

        public Builder amount(int amount) {
            stack.setAmount(Math.max(1, Math.min(64, amount)));
            return this;
        }

        public Builder name(String name) {
            if (meta != null && name != null) {
                meta.displayName(TextUtil.comp(name));
            }
            return this;
        }

        public Builder lore(List<String> lines) {
            if (meta != null && lines != null) {
                meta.lore(TextUtil.compList(lines));
            }
            return this;
        }

        public Builder lore(String... lines) {
            List<String> list = new ArrayList<>();
            if (lines != null) {
                for (String l : lines) list.add(l);
            }
            return lore(list);
        }

        public Builder glow(boolean enabled) {
            if (meta != null && enabled) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            return this;
        }

        public Builder hideAll() {
            if (meta != null) {
                meta.addItemFlags(ItemFlag.values());
            }
            return this;
        }

        public Builder skullOwner(OfflinePlayer owner) {
            if (meta instanceof SkullMeta sm && owner != null) {
                sm.setOwningPlayer(owner);
            }
            return this;
        }

        public ItemStack build() {
            if (meta != null) {
                stack.setItemMeta(meta);
            }
            return stack;
        }
    }

    /**
     * Lossless Paper 1.21 native byte serialization for Shared Sect Vault pages.
     */
    public static String serializeInventory(Inventory inv) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             DataOutputStream dos = new DataOutputStream(baos)) {
            int size = inv.getSize();
            dos.writeInt(size);
            for (int i = 0; i < size; i++) {
                ItemStack item = inv.getItem(i);
                if (item == null || item.getType().isAir()) {
                    dos.writeInt(0);
                } else {
                    byte[] bytes = item.serializeAsBytes();
                    dos.writeInt(bytes.length);
                    dos.write(bytes);
                }
            }
            dos.flush();
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (Exception e) {
            return "";
        }
    }

    public static void deserializeIntoInventory(String base64, Inventory inv) {
        if (base64 == null || base64.isEmpty()) return;
        try {
            byte[] raw = Base64.getDecoder().decode(base64);
            try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(raw))) {
                int size = dis.readInt();
                int limit = Math.min(size, inv.getSize());
                for (int i = 0; i < size; i++) {
                    int len = dis.readInt();
                    if (len > 0) {
                        byte[] bytes = new byte[len];
                        dis.readFully(bytes);
                        if (i < limit) {
                            inv.setItem(i, ItemStack.deserializeBytes(bytes));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }
}
