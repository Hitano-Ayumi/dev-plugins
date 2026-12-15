package me.sfclog.tutiendokiep.recovery;

import io.lumine.mythic.bukkit.events.MythicMobDeathEvent;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Locale;

/**
 * Branch C — Tru Ma (MythicMobs Bosses): Registered only when MythicMobs is enabled.
 * Bosses of tier_weight >= player.canh_gioi strongly reduce Tam Ma and also trim Dao Thuong cooldown.
 */
public class MythicTruMaListener implements Listener {

    private final Main plugin;

    public MythicTruMaListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMythicBossDeath(MythicMobDeathEvent event) {
        if (!plugin.getMainConfig().isTruMaEnabled()) return;
        if (!(event.getKiller() instanceof Player killer) || !killer.isOnline()) return;
        if (event.getMobType() == null) return;

        String internal = event.getMobType().getInternalName();
        if (internal == null || internal.isBlank()) return;

        MainConfig.TruMaBossRule rule = findMatchingBossRule(internal);
        if (rule == null) return;

        int playerRealm = plugin.getTuTienHook().getRealmWeight(killer);
        if (rule.tierWeight() < playerRealm) {
            return;
        }

        DoKiepProfile profile = plugin.getProfileManager().get(killer.getUniqueId());
        if (profile == null) return;

        int tmReduced = profile.tamMa > 0 ? plugin.getTammaService().reduceTamMa(killer, profile, rule.tamMaReduce()) : 0;
        long cdReduced = (profile.isOnDaoThuong() && rule.cooldownReduceSec() > 0L)
                ? plugin.getDaoThuongService().reduceCooldownSeconds(profile, rule.cooldownReduceSec())
                : 0L;

        if (tmReduced > 0 || cdReduced > 0L) {
            EffectUtils.play(plugin, killer, "tru_ma_boss_kill",
                    "boss", rule.displayName(),
                    "reduced", tmReduced,
                    "tamma", profile.tamMa,
                    "cd_reduced", FormatUtils.formatDuration(cdReduced));
            plugin.getMessagesConfig().send(killer, "recovery.tru_ma_boss_kill",
                    "boss", rule.displayName(),
                    "reduced", tmReduced,
                    "tamma", profile.tamMa,
                    "cd_reduced", FormatUtils.formatDuration(cdReduced));
        }
    }

    private MainConfig.TruMaBossRule findMatchingBossRule(String internalName) {
        String lower = internalName.trim().toLowerCase(Locale.ROOT);
        for (MainConfig.TruMaBossRule rule : plugin.getMainConfig().getMythicBossRules()) {
            String pat = rule.internalName().toLowerCase(Locale.ROOT);
            if (pat.endsWith("*")) {
                if (lower.startsWith(pat.substring(0, pat.length() - 1))) return rule;
            } else if (lower.equals(pat)) {
                return rule;
            }
        }
        return null;
    }
}
