package me.sfclog.tutiendokiep.hook;

import me.sfclog.mythatmobs2.custom.CustomMob;
import me.sfclog.mythatmobs2.pdc.CustomEntityStorage;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;

/**
 * Optional bridge to MyThatMobs2 for Tru Ma mob identification.
 */
public class MobHook {

    private boolean myThatMobsReady;
    private boolean mythicMobsReady;

    public void setup() {
        this.myThatMobsReady = Bukkit.getPluginManager().getPlugin("MyThatMobs2") != null;
        this.mythicMobsReady = Bukkit.getPluginManager().getPlugin("MythicMobs") != null;
    }

    public boolean isMyThatMobsReady() { return myThatMobsReady; }
    public boolean isMythicMobsReady() { return mythicMobsReady; }

    public String getMyThatMobId(LivingEntity entity) {
        if (!myThatMobsReady || entity == null) return null;
        try {
            CustomMob mob = CustomEntityStorage.getStorage(entity);
            return mob != null ? mob.id : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
