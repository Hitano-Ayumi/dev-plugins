package me.sfclog.tongmonv2.manager;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BuffManager {

    private final Main plugin;
    private final NamespacedKey keyMaxHealth;
    private final NamespacedKey keyAttackDamage;
    private final NamespacedKey keyArmor;
    private final Map<String, BossBar> arrayBossBars = new ConcurrentHashMap<>();

    public BuffManager(Main plugin) {
        this.plugin = plugin;
        this.keyMaxHealth = new NamespacedKey(plugin, "tamphap_max_health");
        this.keyAttackDamage = new NamespacedKey(plugin, "tamphap_attack_damage");
        this.keyArmor = new NamespacedKey(plugin, "tamphap_armor");
    }

    public void startTasks() {
        int pulseSec = Math.max(15, plugin.getConfigManager().getBuffsCfg().getInt("LinhKhiPulseSeconds", 60));
        Bukkit.getScheduler().runTaskTimer(plugin, this::pulseLinhKhi, pulseSec * 20L, pulseSec * 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickArrayBossBars, 20L, 20L);
    }

    public void applyAllOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            applyBuffs(p);
        }
    }

    public void removeAllOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            removeBuffs(p);
        }
        for (String sectId : arrayBossBars.keySet()) {
            clearArrayBossBar(sectId);
        }
    }

    public void applyBuffs(Player player) {
        removeBuffs(player);
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;

        for (ConfigManager.BuffSpec spec : plugin.getConfigManager().getBuffs().values()) {
            int lv = sect.getBuffLevel(spec.id());
            if (lv <= 0) continue;
            double val = spec.valueAt(lv);
            if (val <= 0) continue;

            switch (spec.type().toUpperCase()) {
                case "MAX_HEALTH" -> addModifier(player, Attribute.MAX_HEALTH, keyMaxHealth, val);
                case "ATTACK_DAMAGE" -> addModifier(player, Attribute.ATTACK_DAMAGE, keyAttackDamage, val);
                case "ARMOR" -> addModifier(player, Attribute.ARMOR, keyArmor, val);
                default -> {}
            }
        }
    }

    public void removeBuffs(Player player) {
        removeModifier(player, Attribute.MAX_HEALTH, keyMaxHealth);
        removeModifier(player, Attribute.ATTACK_DAMAGE, keyAttackDamage);
        removeModifier(player, Attribute.ARMOR, keyArmor);
    }

    private void addModifier(Player player, Attribute attribute, NamespacedKey key, double value) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst == null) return;
        inst.removeModifier(key);
        inst.addModifier(new AttributeModifier(key, value, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void removeModifier(Player player, Attribute attribute, NamespacedKey key) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst == null) return;
        inst.removeModifier(key);
        if (attribute == Attribute.MAX_HEALTH && player.getHealth() > inst.getValue()) {
            player.setHealth(Math.max(1.0, inst.getValue()));
        }
    }

    public void refreshSectOnlineBuffs(Sect sect) {
        for (Player p : plugin.getSectManager().getOnlineMembers(sect)) {
            applyBuffs(p);
        }
    }

    public boolean upgradeBuff(Player player, String buffId) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canUpgradeBuff()) { cfg.send(player, "Common.NoRolePerm"); return false; }

        ConfigManager.BuffSpec spec = cfg.getBuff(buffId);
        if (spec == null) return false;

        int curLv = sect.getBuffLevel(buffId);
        int allowedMax = Math.min(spec.maxLevels(), cfg.getLevel(sect.getLevel()).maxBuffLevel());
        if (curLv >= spec.maxLevels()) {
            cfg.send(player, "Buff.MaxBuffLevel");
            return false;
        }
        if (curLv >= allowedMax) {
            cfg.send(player, "Buff.NeedSectLevel", "level", sect.getLevel() + 1);
            return false;
        }

        double costMoney = spec.nextCostMoney(curLv);
        long costLt = spec.nextCostLt(curLv);
        if (sect.getBankMoney() < costMoney || sect.getBankLinhThach() < costLt) {
            cfg.send(player, "Economy.BankInsufficient");
            return false;
        }

        sect.setBankMoney(sect.getBankMoney() - costMoney);
        sect.setBankLinhThach(sect.getBankLinhThach() - costLt);
        int newLv = curLv + 1;
        sect.getBuffLevels().put(buffId, newLv);
        sect.addPower(25);
        sect.addAuditLog(player.getName(), "TAM_PHAP", "Nâng " + TextUtil.stripColor(spec.name()) + " cấp " + newLv,
                cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        plugin.getSectManager().save(sect);

        refreshSectOnlineBuffs(sect);
        plugin.getSectManager().broadcastSect(sect, cfg.formatLang("Buff.Upgraded", "buff", spec.name(), "level", newLv));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
        return true;
    }

    public boolean activateTuLinhTran(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canStartArray()) { cfg.send(player, "Common.NoRolePerm"); return false; }

        int reqLv = cfg.getBuffsCfg().getInt("TuLinhTran.RequiredSectLevel", 3);
        if (sect.getLevel() < reqLv) {
            cfg.send(player, "Buff.NeedSectLevel", "level", reqLv);
            return false;
        }

        long now = System.currentTimeMillis();
        if (sect.isArrayActive()) {
            long remain = (sect.getArrayEndTime() - now) / 1000L;
            cfg.send(player, "Buff.ArrayActive", "time", TextUtil.formatDuration(remain));
            return false;
        }
        if (now < sect.getArrayCooldownEnd()) {
            long remain = (sect.getArrayCooldownEnd() - now) / 1000L;
            cfg.send(player, "Buff.ArrayCooldown", "time", TextUtil.formatDuration(remain));
            return false;
        }

        double costMoney = cfg.getBuffsCfg().getDouble("TuLinhTran.CostMoney", 300000.0);
        long costLt = cfg.getBuffsCfg().getLong("TuLinhTran.CostLinhThach", 150L);
        if (sect.getBankMoney() < costMoney || sect.getBankLinhThach() < costLt) {
            cfg.send(player, "Economy.BankInsufficient");
            return false;
        }

        long durationSec = cfg.getBuffsCfg().getLong("TuLinhTran.DurationSeconds", 1800L);
        long cooldownSec = cfg.getBuffsCfg().getLong("TuLinhTran.CooldownSeconds", 7200L);

        sect.setBankMoney(sect.getBankMoney() - costMoney);
        sect.setBankLinhThach(sect.getBankLinhThach() - costLt);
        sect.setArrayEndTime(now + durationSec * 1000L);
        sect.setArrayCooldownEnd(now + (durationSec + cooldownSec) * 1000L);
        sect.addAuditLog(player.getName(), "TU_LINH_TRAN", "Kích hoạt Tụ Linh Trận (" + TextUtil.formatDuration(durationSec) + ")",
                cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        plugin.getSectManager().save(sect);

        String msg = cfg.formatLang("Buff.ArrayStarted",
                "player", player.getName(), "sect", sect.getName(), "time", TextUtil.formatDuration(durationSec));
        Bukkit.broadcast(TextUtil.comp(msg));
        for (Player p : plugin.getSectManager().getOnlineMembers(sect)) {
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.2f);
        }
        return true;
    }

    private void pulseLinhKhi() {
        if (!plugin.getTuTienHook().isReady()) return;
        ConfigManager cfg = plugin.getConfigManager();
        double arrayMult = cfg.getBuffsCfg().getDouble("TuLinhTran.LinhKhiMultiplier", 2.0);
        long arrayFlatBonus = cfg.getBuffsCfg().getLong("TuLinhTran.BonusLinhKhiPerMinute", 25L);

        for (Sect sect : plugin.getSectManager().getAllSects()) {
            long basePulse = 0L;
            for (ConfigManager.BuffSpec spec : cfg.getBuffs().values()) {
                if ("LINH_KHI_PULSE".equalsIgnoreCase(spec.type())) {
                    int lv = sect.getBuffLevel(spec.id());
                    if (lv > 0) basePulse += Math.round(spec.valueAt(lv));
                }
            }
            boolean arrayActive = sect.isArrayActive();
            long totalGrant = basePulse;
            if (arrayActive) {
                totalGrant = Math.round(totalGrant * arrayMult) + arrayFlatBonus;
            }
            if (totalGrant <= 0) continue;

            for (Player p : plugin.getSectManager().getOnlineMembers(sect)) {
                plugin.getTuTienHook().giveLinhKhi(p, totalGrant);
            }
        }
    }

    private void tickArrayBossBars() {
        long now = System.currentTimeMillis();
        long fullDur = Math.max(1L, plugin.getConfigManager().getBuffsCfg().getLong("TuLinhTran.DurationSeconds", 1800L) * 1000L);
        String template = plugin.getConfigManager().getBuffsCfg().getString(
                "TuLinhTran.BossBarTitle",
                "&#48FB6A✦ &fTụ Linh Trận &#A6FB8C<sect_name> &8| &b+x2 Linh Khí &8| &e<time>");

        for (Sect sect : plugin.getSectManager().getAllSects()) {
            if (sect.isArrayActive()) {
                long remainMs = sect.getArrayEndTime() - now;
                float progress = (float) Math.max(0.0, Math.min(1.0, (double) remainMs / fullDur));
                String title = template
                        .replace("<sect_name>", sect.getName())
                        .replace("<time>", TextUtil.formatDuration(remainMs / 1000L));

                BossBar bar = arrayBossBars.computeIfAbsent(sect.getId(), id ->
                        BossBar.bossBar(TextUtil.comp(title), progress, BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_10));
                bar.name(TextUtil.comp(title));
                bar.progress(progress);

                for (Player p : plugin.getSectManager().getOnlineMembers(sect)) {
                    p.showBossBar(bar);
                }
            } else if (arrayBossBars.containsKey(sect.getId())) {
                clearArrayBossBar(sect.getId());
            }
        }
    }

    public void clearArrayBossBar(String sectId) {
        BossBar bar = arrayBossBars.remove(sectId);
        if (bar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.hideBossBar(bar);
            }
        }
    }

    public void hideBossBarsFor(Player player) {
        for (BossBar bar : arrayBossBars.values()) {
            player.hideBossBar(bar);
        }
    }
}
