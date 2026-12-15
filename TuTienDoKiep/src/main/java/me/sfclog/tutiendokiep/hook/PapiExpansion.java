package me.sfclog.tutiendokiep.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.dokiep.RateCalculator;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * PlaceholderAPI expansion: %tutiendokiep_*%
 * Placeholders: tamma, tamma_bar, ngodao, ngodao_bar, rate, cooldown, cooldown_sec, linhkhi_penalty, status
 */
public class PapiExpansion extends PlaceholderExpansion {

    private final Main plugin;

    public PapiExpansion(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() { return "tutiendokiep"; }

    @Override
    public @NotNull String getAuthor() { return "SMP-Dev"; }

    @Override
    public @NotNull String getVersion() { return plugin.getPluginMeta().getVersion(); }

    @Override
    public boolean persist() { return true; }

    @Override
    public @Nullable String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null) return "";
        String key = params.toLowerCase(Locale.ROOT);
        DoKiepProfile profile = plugin.getProfileManager().get(offlinePlayer.getUniqueId());
        if (profile == null) return "";

        Player online = offlinePlayer.isOnline() ? offlinePlayer.getPlayer() : null;
        int lockThresh = plugin.getMainConfig().getTamMaLockThreshold();

        return switch (key) {
            case "tamma" -> String.valueOf(profile.tamMa);
            case "tamma_bar" -> FormatUtils.buildTamMaBar(profile.tamMa);
            case "ngodao" -> String.valueOf(profile.ngoDao);
            case "ngodao_bar" -> FormatUtils.buildNgoDaoBar(profile.ngoDao);
            case "cooldown_sec" -> String.valueOf(profile.getRemainingDaoThuongSec());
            case "cooldown" -> profile.isOnDaoThuong()
                    ? FormatUtils.formatDuration(profile.getRemainingDaoThuongSec())
                    : "Sẵn sàng";
            case "linhkhi_penalty" -> FormatUtils.formatPercent(plugin.getMainConfig().getLinhKhiPenaltyPercent(profile.tamMa));
            case "rate" -> {
                if (online == null) yield "0%";
                RateCalculator.RateBreakdown rb = plugin.getDoKiepService().calculateRate(online, profile);
                yield FormatUtils.formatPercent(rb.finalRate());
            }
            case "status" -> {
                if (online != null && plugin.getDoKiepService().isInSession(online)) {
                    yield "Đang Độ Kiếp";
                }
                if (profile.tamMa >= lockThresh) {
                    yield "Tẩu Hỏa Nhập Ma";
                }
                if (profile.isOnDaoThuong()) {
                    yield "Đạo Thương (" + FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()) + ")";
                }
                if (online != null && plugin.getDoKiepService().checkEligibility(online, profile).eligible()) {
                    yield "Sẵn Sàng Độ Kiếp";
                }
                yield "Đang Tu Luyện";
            }
            default -> null;
        };
    }
}
