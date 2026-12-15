package me.sfclog.tutiendokiep.recovery;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

import java.util.Locale;

/**
 * Branch C — Tru Ma: Killing MyThatMobs2 custom mobs of tier_weight >= player's realm weight
 * reduces Tam Ma (with per-player anti-AFK spawner cooldown).
 */
public class TruMaListener implements Listener {

    private final Main plugin;

    public TruMaListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobDeath(EntityDeathEvent event) {
        if (!plugin.getMainConfig().isTruMaEnabled()) return;
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();
        if (killer == null || !killer.isOnline()) return;

        String mobId = plugin.getMobHook().getMyThatMobId(entity);
        if (mobId == null || mobId.isBlank()) return;

        MainConfig.TruMaMobRule matched = findMatchingMobRule(mobId);
        if (matched == null) return;

        DoKiepProfile profile = plugin.getProfileManager().get(killer.getUniqueId());
        if (profile == null || profile.tamMa <= 0) return;

        // Anti low-tier mob farming: mob.tier_weight MUST be >= player.canh_gioi
        int playerRealm = plugin.getTuTienHook().getRealmWeight(killer);
        if (matched.tierWeight() < playerRealm) {
            return;
        }

        // Anti AFK spawner cooldown
        long now = System.currentTimeMillis();
        long cdMs = matched.killCooldownSec() * 1000L;
        if (cdMs > 0L && (now - profile.lastMobTruMaEpochMs) < cdMs) {
            return;
        }

        profile.lastMobTruMaEpochMs = now;
        int reduced = plugin.getTammaService().reduceTamMa(killer, profile, matched.tamMaReduce());
        if (reduced > 0) {
            EffectUtils.play(plugin, killer, "tru_ma_mob_kill",
                    "mob", matched.displayName(),
                    "reduced", reduced,
                    "tamma", profile.tamMa);
            killer.sendActionBar(FormatUtils.comp(plugin.getMessagesConfig().raw("recovery.tru_ma_mob_actionbar",
                    "mob", matched.displayName(),
                    "reduced", reduced,
                    "tamma", profile.tamMa)));
        }
    }

    private MainConfig.TruMaMobRule findMatchingMobRule(String rawMobId) {
        String lower = rawMobId.trim().toLowerCase(Locale.ROOT);
        MainConfig.TruMaMobRule best = null;
        for (MainConfig.TruMaMobRule rule : plugin.getMainConfig().getMyThatMobRules()) {
            if (lower.startsWith(rule.prefix()) || lower.equals(rule.prefix())) {
                if (best == null || rule.prefix().length() > best.prefix().length()) {
                    best = rule;
                }
            }
        }
        return best;
    }
}
