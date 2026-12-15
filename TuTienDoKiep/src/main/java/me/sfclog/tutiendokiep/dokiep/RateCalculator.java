package me.sfclog.tutiendokiep.dokiep;

import me.sfclog.tutiencore.tutien.canhgioi.CanhGioi;
import me.sfclog.tutiencore.tutien.thienphu.ThienPhu;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.ItemsConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.hook.TuTienHook;
import org.bukkit.entity.Player;

/**
 * Computes exact breakthrough success rate:
 *   BaseRate   = ThienPhu.dot_pha
 *   PillBonus  = DoKiepItem.bonus
 *   NgoDaoRate = ngoDao * ngodao_rate_multiplier
 *   If ngoDao >= pityThreshold (100): FinalRate = 100.0%
 *   Else: FinalRate = min(100.0, BaseRate + PillBonus + ProtBonus + NgoDaoRate)
 */
public final class RateCalculator {

    public record RateBreakdown(
            double baseRate,
            double pillBonus,
            double protectionBonus,
            double ngoDaoRate,
            double finalRate,
            boolean pityGuaranteed,
            String thienPhuName,
            TuTienHook.HeldPill heldPill,
            ItemsConfig.ProtectionItemRule protectionRule
    ) {}

    private RateCalculator() {}

    public static RateBreakdown calculate(Main plugin, Player player, DoKiepProfile profile) {
        TuTienHook hook = plugin.getTuTienHook();
        ThienPhu tp = hook.getThienPhu(player);
        double baseRate = tp != null ? Math.max(0.0, tp.dot_pha) : 0.0;
        String tpName = (tp != null && tp.name != null && !tp.name.isBlank()) ? tp.name : "Chưa thức tỉnh";

        CanhGioi next = hook.getNextCanhGioi(player);
        TuTienHook.HeldPill heldPill = hook.findHeldDoKiepPill(player, next);
        double pillBonus = (heldPill != null && heldPill.item() != null) ? Math.max(0.0, heldPill.item().bonus) : 0.0;

        ItemsConfig.ProtectionItemRule protRule = profile != null
                ? plugin.getItemsConfig().getProtectionById(profile.activeProtectionId)
                : null;
        double protBonus = protRule != null ? Math.max(0.0, protRule.extraSuccessRate()) : 0.0;

        int ngoDao = profile != null ? profile.ngoDao : 0;
        double ngoDaoMult = plugin.getMainConfig().getNgoDaoRateMultiplier();
        double ngoDaoRate = Math.max(0.0, ngoDao * ngoDaoMult);

        int pityThresh = plugin.getMainConfig().getNgoDaoPityThreshold();
        boolean pityGuaranteed = ngoDao >= pityThresh;
        double finalRate = pityGuaranteed
                ? 100.0
                : Math.min(100.0, Math.max(0.0, baseRate + pillBonus + protBonus + ngoDaoRate));

        return new RateBreakdown(
                baseRate, pillBonus, protBonus, ngoDaoRate, finalRate,
                pityGuaranteed, tpName, heldPill, protRule
        );
    }
}
