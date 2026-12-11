package me.sfclog.tutienwar.hook;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;

public class WorldGuardHook {

    private boolean available;
    private String lastError = "";

    public boolean setup() {
        this.available = Bukkit.getPluginManager().getPlugin("WorldGuard") != null;
        return available;
    }

    public boolean isReady() {
        return available;
    }

    public String getLastError() {
        return lastError;
    }

    public List<String> getRegionNamesAt(Location loc) {
        List<String> names = new ArrayList<>();
        if (!available || loc == null || loc.getWorld() == null) return names;
        try {
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            ApplicableRegionSet set = query.getApplicableRegions(BukkitAdapter.adapt(loc));
            for (ProtectedRegion r : set) {
                names.add(r.getId());
            }
            lastError = "";
        } catch (Throwable t) {
            lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
        return names;
    }

    public boolean isInRegion(Location loc, String regionId) {
        if (loc == null || loc.getWorld() == null) return false;
        if (regionId == null || regionId.isBlank()) return true;
        if (!available) return false;
        for (String id : getRegionNamesAt(loc)) {
            if (id.equalsIgnoreCase(regionId)) return true;
        }
        return false;
    }
}
