package me.sfclog.tutiendokiep.recovery;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.entity.Player;

/**
 * Branch A (Economy) & shared mutations for Dao Thuong cooldown reduction.
 * Strictly enforces 1 economy reduction per failed breakthrough cycle (cooldownReducedThisCycle).
 */
public class DaoThuongService {

    private final Main plugin;

    public DaoThuongService(Main plugin) {
        this.plugin = plugin;
    }

    public boolean reduceWithCurrency(Player player, MainConfig.CurrencyType currency) {
        if (player == null || currency == null) return false;
        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());

        if (!profile.isOnDaoThuong()) {
            plugin.getMessagesConfig().send(player, "recovery.no_dao_thuong");
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }
        if (profile.cooldownReducedThisCycle) {
            plugin.getMessagesConfig().send(player, "recovery.already_reduced_cycle");
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        int realmWeight = plugin.getTuTienHook().getRealmWeight(player);
        MainConfig.RealmConfig realmCfg = plugin.getMainConfig().getRealmConfig(realmWeight);
        MainConfig.HoiThuongOption opt = realmCfg.hoiThuongOptions.get(currency);
        if (opt == null || !opt.enabled()) {
            plugin.getMessagesConfig().send(player, "recovery.currency_disabled");
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        if (!plugin.getTammaService().chargeCurrency(player, currency, opt.cost())) {
            plugin.getMessagesConfig().send(player, "recovery.not_enough_currency",
                    "cost", TammaService.formatCurrencyCost(currency, opt.cost()));
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        long remainBefore = profile.getRemainingDaoThuongSec();
        long cutSec = Math.max(1L, Math.round(remainBefore * (realmCfg.daoThuongReducePercent / 100.0)));
        long actualCut = reduceCooldownSeconds(profile, cutSec);
        profile.cooldownReducedThisCycle = true;
        plugin.getProfileManager().saveAsync(profile);

        EffectUtils.play(plugin, player, "hoi_thuong_success",
                "reduced", FormatUtils.formatDuration(actualCut),
                "remain", FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()));
        plugin.getMessagesConfig().send(player, "recovery.hoi_thuong_success",
                "reduced", FormatUtils.formatDuration(actualCut),
                "percent", FormatUtils.formatPercent(realmCfg.daoThuongReducePercent),
                "remain", FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()),
                "cost", TammaService.formatCurrencyCost(currency, opt.cost()));
        return true;
    }

    public long reduceCooldownSeconds(DoKiepProfile profile, long seconds) {
        if (profile == null || seconds <= 0L || !profile.isOnDaoThuong()) return 0L;
        long now = System.currentTimeMillis();
        long beforeMs = Math.max(0L, profile.daoThuongEndEpochMs - now);
        long cutMs = Math.min(beforeMs, seconds * 1000L);
        long afterMs = Math.max(0L, beforeMs - cutMs);
        profile.daoThuongEndEpochMs = afterMs > 0L ? (now + afterMs) : 0L;
        plugin.getProfileManager().saveAsync(profile);
        return Math.round(cutMs / 1000.0);
    }

    public void clearCooldown(DoKiepProfile profile) {
        if (profile == null) return;
        profile.daoThuongEndEpochMs = 0L;
        profile.daoThuongTotalDurationSec = 0L;
        profile.cooldownReducedThisCycle = false;
        plugin.getProfileManager().saveAsync(profile);
    }
}
