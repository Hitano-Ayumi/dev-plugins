package me.sfclog.tutiendokiep.hook;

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

    public boolean setup() {
        this.available = Bukkit.getPluginManager().getPlugin("WorldGuard") != null;
        return available;
    }

    public boolean isReady() {
        return available;
    }

    public List<String> getRegionsAt(Location loc) {
        List<String> out = new ArrayList<>();
        if (!available || loc == null || loc.getWorld() == null) return out;
        try {
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            ApplicableRegionSet set = query.getApplicableRegions(BukkitAdapter.adapt(loc));
            for (ProtectedRegion r : set) {
                out.add(r.getId());
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public boolean isInAnyRegion(Location loc, List<String> allowedRegions) {
        if (allowedRegions == null || allowedRegions.isEmpty()) return true;
        if (!available) return true;
        List<String> current = getRegionsAt(loc);
        for (String target : allowedRegions) {
            if (target == null || target.isBlank()) continue;
            for (String cur : current) {
                if (cur.equalsIgnoreCase(target.trim())) return true;
            }
        }
        return false;
    }
}
