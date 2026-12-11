package me.sfclog.smpitemsync;

import me.sfclog.paradoxenchant.customenchant.CustomLore;
import me.sfclog.paradoxenchant.pdc.ItemDataContainer;
import me.sfclog.paradoxenchant.pdc.ItemMagicData;
import net.Indyuce.mmoitems.api.event.MMOItemReforgeFinishEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Preserves ParadoxEnchant PDC payload and rendered lore whenever MMOItems
 * upgrades an item to a newer revision-id.
 */
public final class ReforgeSyncListener implements Listener {

    private final Main plugin;

    public ReforgeSyncListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onReforgeFinish(MMOItemReforgeFinishEvent event) {
        ItemStack oldItem = event.getReforger().getNBTItem().getItem();
        ItemStack finished = event.getFinishedItem();
        if (oldItem == null || finished == null || !oldItem.hasItemMeta()) {
            return;
        }

        NamespacedKey paradoxKey = ItemDataContainer.key;
        if (paradoxKey == null) {
            return;
        }

        ItemMeta oldMeta = oldItem.getItemMeta();
        PersistentDataContainer oldPdc = oldMeta.getPersistentDataContainer();
        if (!oldPdc.has(paradoxKey, PersistentDataType.STRING)) {
            return;
        }

        String rawJson = oldPdc.get(paradoxKey, PersistentDataType.STRING);
        if (rawJson == null || rawJson.isEmpty()) {
            return;
        }

        ItemMeta newMeta = finished.getItemMeta();
        if (newMeta == null) {
            return;
        }

        newMeta.getPersistentDataContainer().set(paradoxKey, PersistentDataType.STRING, rawJson);
        finished.setItemMeta(newMeta);

        ItemMagicData magicData = ItemDataContainer.getMagicData(finished);
        if (magicData != null && !magicData.is_empty()) {
            ItemMeta loreMeta = finished.getItemMeta();
            if (loreMeta != null) {
                CustomLore.setNewLore(magicData, loreMeta);
                finished.setItemMeta(loreMeta);
            }
        }

        event.setFinishedItem(finished);
        plugin.getLogger().fine("Preserved ParadoxEnchant data during revision update for " + event.getID());
    }
}
