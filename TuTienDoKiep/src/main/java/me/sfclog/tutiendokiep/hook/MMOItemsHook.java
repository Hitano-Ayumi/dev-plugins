package me.sfclog.tutiendokiep.hook;

import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.Type;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/**
 * Optional MMOItems bridge for Phase 1 item hook listener (items.yml).
 */
public class MMOItemsHook {

    private boolean ready;

    public boolean setup() {
        this.ready = Bukkit.getPluginManager().getPlugin("MMOItems") != null;
        return ready;
    }

    public boolean isReady() {
        return ready;
    }

    public String getTypeId(ItemStack item) {
        if (!ready || item == null || item.getType().isAir()) return null;
        try {
            Type t = MMOItems.getType(item);
            return t != null ? t.getId().toUpperCase(Locale.ROOT) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public String getItemId(ItemStack item) {
        if (!ready || item == null || item.getType().isAir()) return null;
        try {
            String id = MMOItems.getID(item);
            return (id != null && !id.isBlank()) ? id.toUpperCase(Locale.ROOT) : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
