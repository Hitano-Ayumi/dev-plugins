package me.sfclog.tutiendokiep.recovery;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.entity.Player;

/**
 * Branch A (Economy) & shared mutations for Tam Ma cleansing.
 * Cleansing Tam Ma NEVER resets Ngo Dao (Pity).
 */
public class TammaService {

    private final Main plugin;

    public TammaService(Main plugin) {
        this.plugin = plugin;
    }

    public boolean cleanseWithCurrency(Player player, MainConfig.CurrencyType currency) {
        if (player == null || currency == null) return false;
        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());
        if (profile.tamMa <= 0) {
            plugin.getMessagesConfig().send(player, "recovery.tamma_already_zero");
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        int realmWeight = plugin.getTuTienHook().getRealmWeight(player);
        MainConfig.RealmConfig realmCfg = plugin.getMainConfig().getRealmConfig(realmWeight);
        MainConfig.ThanhTayOption opt = realmCfg.thanhTayOptions.get(currency);
        if (opt == null || !opt.enabled()) {
            plugin.getMessagesConfig().send(player, "recovery.currency_disabled");
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        if (!chargeCurrency(player, currency, opt.cost())) {
            plugin.getMessagesConfig().send(player, "recovery.not_enough_currency",
                    "cost", formatCurrencyCost(currency, opt.cost()));
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        int actualReduced = reduceTamMa(player, profile, opt.reduceAmount());
        double newPenalty = plugin.getMainConfig().getLinhKhiPenaltyPercent(profile.tamMa);
        EffectUtils.play(plugin, player, "thanh_tay_success",
                "reduced", actualReduced,
                "tamma", profile.tamMa);
        plugin.getMessagesConfig().send(player, "recovery.thanh_tay_success",
                "reduced", actualReduced,
                "tamma", profile.tamMa,
                "cost", formatCurrencyCost(currency, opt.cost()),
                "penalty", FormatUtils.formatPercent(newPenalty));
        return true;
    }

    public int reduceTamMa(Player player, DoKiepProfile profile, int amount) {
        if (profile == null || amount <= 0 || profile.tamMa <= 0) return 0;
        int before = profile.tamMa;
        profile.tamMa = Math.max(0, before - amount);
        profile.clamp();
        if (player != null && player.isOnline()) {
            plugin.getTuTienHook().syncProfileToScoreMeta(player, profile);
        }
        plugin.getProfileManager().saveAsync(profile);
        return before - profile.tamMa;
    }

    public void setTamMa(Player player, DoKiepProfile profile, int value) {
        if (profile == null) return;
        profile.tamMa = Math.max(0, Math.min(100, value));
        if (player != null && player.isOnline()) {
            plugin.getTuTienHook().syncProfileToScoreMeta(player, profile);
        }
        plugin.getProfileManager().saveAsync(profile);
    }

    public void setNgoDao(Player player, DoKiepProfile profile, int value) {
        if (profile == null) return;
        profile.ngoDao = Math.max(0, Math.min(100, value));
        if (player != null && player.isOnline()) {
            plugin.getTuTienHook().syncProfileToScoreMeta(player, profile);
        }
        plugin.getProfileManager().saveAsync(profile);
    }

    public boolean chargeCurrency(Player player, MainConfig.CurrencyType currency, double cost) {
        if (cost <= 0.0) return true;
        return switch (currency) {
            case MONEY -> plugin.getEconomyHook().isReady()
                    && plugin.getEconomyHook().has(player, cost)
                    && plugin.getEconomyHook().withdraw(player, cost);
            case LINHTHACH -> {
                long amt = Math.round(cost);
                yield plugin.getScoreHook().isReady()
                        && plugin.getScoreHook().has(player, "linhthach", amt)
                        && plugin.getScoreHook().buy(player, "linhthach", amt);
            }
            case CANDY -> {
                long amt = Math.round(cost);
                yield plugin.getScoreHook().isReady()
                        && plugin.getScoreHook().has(player, "candy", amt)
                        && plugin.getScoreHook().buy(player, "candy", amt);
            }
        };
    }

    public boolean hasCurrency(Player player, MainConfig.CurrencyType currency, double cost) {
        if (cost <= 0.0) return true;
        return switch (currency) {
            case MONEY -> plugin.getEconomyHook().isReady() && plugin.getEconomyHook().has(player, cost);
            case LINHTHACH -> plugin.getScoreHook().isReady() && plugin.getScoreHook().has(player, "linhthach", Math.round(cost));
            case CANDY -> plugin.getScoreHook().isReady() && plugin.getScoreHook().has(player, "candy", Math.round(cost));
        };
    }

    public String getPlayerBalanceText(Player player, MainConfig.CurrencyType currency) {
        return switch (currency) {
            case MONEY -> "&a" + FormatUtils.formatNumber(plugin.getEconomyHook().getBalance(player)) + "$";
            case LINHTHACH -> "&#8CC9FB" + FormatUtils.formatLong(plugin.getScoreHook().getAmount(player, "linhthach")) + " Linh Thạch";
            case CANDY -> "&#F699FB" + FormatUtils.formatLong(plugin.getScoreHook().getAmount(player, "candy")) + " Kẹo";
        };
    }

    public static String formatCurrencyCost(MainConfig.CurrencyType currency, double cost) {
        return switch (currency) {
            case MONEY -> "&a" + FormatUtils.formatNumber(cost) + "$";
            case LINHTHACH -> "&#8CC9FB" + FormatUtils.formatLong(Math.round(cost)) + " Linh Thạch";
            case CANDY -> "&#F699FB" + FormatUtils.formatLong(Math.round(cost)) + " Kẹo";
        };
    }
}
