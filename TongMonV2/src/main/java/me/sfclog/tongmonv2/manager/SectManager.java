package me.sfclog.tongmonv2.manager;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.model.SectRole;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class SectManager {

    private static final Pattern TAG_PATTERN = Pattern.compile("^[A-Za-z0-9]+$");

    public record PendingInvite(String sectId, UUID inviterUuid, String inviterName, long expiresAt) {}

    private final Main plugin;
    private final Map<String, Sect> sectsById = new ConcurrentHashMap<>();
    private final Map<UUID, String> playerToSect = new ConcurrentHashMap<>();
    private final Map<String, String> nameToSectId = new ConcurrentHashMap<>();
    private final Map<String, String> tagToSectId = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, PendingInvite>> pendingInvites = new ConcurrentHashMap<>();

    public SectManager(Main plugin) {
        this.plugin = plugin;
    }

    public void load() {
        sectsById.clear();
        playerToSect.clear();
        nameToSectId.clear();
        tagToSectId.clear();

        Map<String, Sect> loaded = plugin.getStorage().loadAll();
        for (Sect sect : loaded.values()) {
            registerInMemory(sect);
        }
        plugin.getLogger().info("Loaded " + sectsById.size() + " sect(s) into memory.");
    }

    private void registerInMemory(Sect sect) {
        sectsById.put(sect.getId(), sect);
        nameToSectId.put(normalizeKey(sect.getName()), sect.getId());
        tagToSectId.put(normalizeKey(sect.getTag()), sect.getId());
        for (UUID uuid : sect.getMembers().keySet()) {
            playerToSect.put(uuid, sect.getId());
        }
    }

    public void save(Sect sect) {
        plugin.getStorage().saveSectAsync(sect);
    }

    public void saveAllSync() {
        plugin.getVaultManager().saveAllLoadedVaults();
        plugin.getStorage().saveAllSync(sectsById.values());
    }

    public Collection<Sect> getAllSects() {
        return sectsById.values();
    }

    public Sect getSectById(String id) {
        return id == null ? null : sectsById.get(id);
    }

    public Sect getSectByPlayer(UUID uuid) {
        if (uuid == null) return null;
        String id = playerToSect.get(uuid);
        return id == null ? null : sectsById.get(id);
    }

    public Sect findSect(String query) {
        if (query == null || query.isBlank()) return null;
        String key = normalizeKey(query);
        String id = nameToSectId.get(key);
        if (id == null) id = tagToSectId.get(key);
        if (id != null) return sectsById.get(id);
        for (Sect s : sectsById.values()) {
            if (s.getName().equalsIgnoreCase(query) || s.getTag().equalsIgnoreCase(query)) {
                return s;
            }
        }
        return null;
    }

    public List<Sect> getTopByPower() {
        List<Sect> list = new ArrayList<>(sectsById.values());
        list.sort(Comparator.comparingLong(Sect::getPower).reversed()
                .thenComparingInt(Sect::getLevel).reversed()
                .thenComparing(Sect::getName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public int countOnline(Sect sect) {
        int count = 0;
        for (UUID u : sect.getMembers().keySet()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline()) count++;
        }
        return count;
    }

    public List<Player> getOnlineMembers(Sect sect) {
        List<Player> list = new ArrayList<>();
        for (UUID u : sect.getMembers().keySet()) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && p.isOnline()) list.add(p);
        }
        return list;
    }

    public int getMaxMembers(Sect sect) {
        int base = plugin.getConfigManager().getLevel(sect.getLevel()).maxMembers();
        if (plugin.getConfigManager().getConfig().getBoolean("Sect.UseRankBonusSlots", false)) {
            Player leader = Bukkit.getPlayer(sect.getLeaderUuid());
            if (leader != null) {
                ConfigurationSection sec = plugin.getConfigManager().getConfig().getConfigurationSection("Sect.RankBonusSlots");
                if (sec != null) {
                    int bonus = 0;
                    for (String perm : sec.getKeys(false)) {
                        if (leader.hasPermission(perm)) {
                            bonus = Math.max(bonus, sec.getInt(perm, 0));
                        }
                    }
                    base += bonus;
                }
            }
        }
        return base;
    }

    public void broadcastSect(Sect sect, String message) {
        broadcastSect(sect, message, null);
    }

    public void broadcastSect(Sect sect, String message, Sound sound) {
        var comp = TextUtil.comp(plugin.getConfigManager().getPrefix() + message);
        for (Player p : getOnlineMembers(sect)) {
            p.sendMessage(comp);
            if (sound != null) p.playSound(p.getLocation(), sound, 0.85f, 1.15f);
        }
    }

    public boolean createSect(Player player, String rawName, String rawTag) {
        ConfigManager cfg = plugin.getConfigManager();
        if (!player.hasPermission("tongmonv2.create")) {
            cfg.send(player, "Common.NoPermission");
            return false;
        }
        if (getSectByPlayer(player.getUniqueId()) != null) {
            cfg.send(player, "Common.AlreadyInSect");
            return false;
        }

        String name = TextUtil.stripColor(rawName).trim();
        int minName = cfg.getConfig().getInt("Creation.MinNameLength", 3);
        int maxName = cfg.getConfig().getInt("Creation.MaxNameLength", 20);
        if (name.length() < minName || name.length() > maxName) {
            cfg.send(player, "Create.InvalidName", "min", minName, "max", maxName);
            return false;
        }

        String tag;
        if (rawTag == null || rawTag.isBlank()) {
            String stripped = name.replaceAll("[^A-Za-z0-9]", "");
            if (stripped.length() < 2) stripped = "TM" + (sectsById.size() + 1);
            tag = stripped.substring(0, Math.min(4, stripped.length())).toUpperCase(Locale.ROOT);
        } else {
            tag = TextUtil.stripColor(rawTag).trim().toUpperCase(Locale.ROOT);
        }
        int minTag = cfg.getConfig().getInt("Creation.MinTagLength", 2);
        int maxTag = cfg.getConfig().getInt("Creation.MaxTagLength", 5);
        if (tag.length() < minTag || tag.length() > maxTag || !TAG_PATTERN.matcher(tag).matches()) {
            cfg.send(player, "Create.InvalidTag", "min", minTag, "max", maxTag);
            return false;
        }

        if (nameToSectId.containsKey(normalizeKey(name)) || tagToSectId.containsKey(normalizeKey(tag))) {
            cfg.send(player, "Create.NameExists");
            return false;
        }

        // TuTienCore Cảnh Giới check
        int minRealm = cfg.getConfig().getInt("Creation.MinCanhGioiWeight", 2);
        if (minRealm > 0 && plugin.getTuTienHook().isReady()) {
            int weight = plugin.getTuTienHook().getCanhGioiWeight(player);
            if (weight < minRealm) {
                cfg.send(player, "Create.NeedCanhGioi",
                        "realm", cfg.getConfig().getString("Creation.MinCanhGioiDisplay", "Trúc Cơ"),
                        "weight", minRealm);
                return false;
            }
        }

        double costMoney = cfg.getConfig().getDouble("Creation.CostMoney", 250000.0);
        long costLt = cfg.getConfig().getLong("Creation.CostLinhThach", 100L);

        if (costMoney > 0 && plugin.getVaultHook().isReady() && !plugin.getVaultHook().has(player, costMoney)) {
            cfg.send(player, "Create.NotEnoughMoney", "amount", TextUtil.formatMoney(costMoney));
            return false;
        }
        if (costLt > 0 && plugin.getScoreHook().isReady() && !plugin.getScoreHook().has(player, "linhthach", costLt)) {
            cfg.send(player, "Create.NotEnoughLinhThach", "amount", TextUtil.formatLong(costLt));
            return false;
        }

        // Charge currencies atomically
        if (costMoney > 0 && plugin.getVaultHook().isReady()) {
            if (!plugin.getVaultHook().withdraw(player, costMoney)) {
                cfg.send(player, "Create.NotEnoughMoney", "amount", TextUtil.formatMoney(costMoney));
                return false;
            }
        }
        if (costLt > 0 && plugin.getScoreHook().isReady()) {
            if (!plugin.getScoreHook().take(player, "linhthach", costLt)) {
                if (costMoney > 0 && plugin.getVaultHook().isReady()) plugin.getVaultHook().deposit(player, costMoney);
                cfg.send(player, "Create.NotEnoughLinhThach", "amount", TextUtil.formatLong(costLt));
                return false;
            }
        }

        String id = UUID.randomUUID().toString();
        Sect sect = new Sect(id, name, tag, player.getUniqueId(), player.getName());
        sect.setPower(cfg.getLevel(1).powerBonus());
        sect.addAuditLog(player.getName(), "LAP_PHAI", "Khai Sơn Lập Phái " + name, cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        registerInMemory(sect);
        save(sect);

        plugin.getBuffManager().applyBuffs(player);
        cfg.send(player, "Create.Success", "name", name, "tag", tag);
        Bukkit.broadcast(TextUtil.comp(cfg.formatLang("Create.Broadcast", "player", player.getName(), "name", name, "tag", tag)));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        return true;
    }

    public void invitePlayer(Player sender, Player target) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(sender.getUniqueId());
        if (sect == null) { cfg.send(sender, "Common.NotInSect"); return; }
        SectMember sm = sect.getMember(sender.getUniqueId());
        if (sm == null || !sm.getRole().canInvite()) { cfg.send(sender, "Common.NoRolePerm"); return; }
        if (getSectByPlayer(target.getUniqueId()) != null) { cfg.send(sender, "Member.TargetInSect", "player", target.getName()); return; }
        int max = getMaxMembers(sect);
        if (sect.getMembers().size() >= max) {
            cfg.send(sender, "Member.SectFull", "current", sect.getMembers().size(), "max", max);
            return;
        }

        int expireSec = cfg.getConfig().getInt("Sect.InviteExpireSeconds", 60);
        pendingInvites.computeIfAbsent(target.getUniqueId(), k -> new ConcurrentHashMap<>())
                .put(sect.getId(), new PendingInvite(sect.getId(), sender.getUniqueId(), sender.getName(), System.currentTimeMillis() + expireSec * 1000L));

        cfg.send(sender, "Member.InviteSent", "player", target.getName());
        cfg.send(target, "Member.InviteReceived", "sect", sect.getName(), "sender", sender.getName(), "sec", expireSec);
        target.playSound(target.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
    }

    public void acceptInvite(Player player, String sectQuery) {
        ConfigManager cfg = plugin.getConfigManager();
        if (getSectByPlayer(player.getUniqueId()) != null) { cfg.send(player, "Common.AlreadyInSect"); return; }

        Map<String, PendingInvite> map = pendingInvites.get(player.getUniqueId());
        if (map == null || map.isEmpty()) { cfg.send(player, "Member.NoInvite"); return; }

        long now = System.currentTimeMillis();
        map.entrySet().removeIf(e -> e.getValue().expiresAt() < now);
        if (map.isEmpty()) { cfg.send(player, "Member.NoInvite"); return; }

        PendingInvite chosen = null;
        if (sectQuery != null && !sectQuery.isBlank()) {
            Sect s = findSect(sectQuery);
            if (s != null) chosen = map.get(s.getId());
        } else {
            chosen = map.values().iterator().next();
        }
        if (chosen == null) { cfg.send(player, "Member.NoInvite"); return; }

        Sect sect = getSectById(chosen.sectId());
        if (sect == null) { map.remove(chosen.sectId()); cfg.send(player, "Member.NoInvite"); return; }

        int max = getMaxMembers(sect);
        if (sect.getMembers().size() >= max) {
            cfg.send(player, "Member.SectFull", "current", sect.getMembers().size(), "max", max);
            return;
        }

        map.clear();
        sect.getJoinRequests().remove(player.getUniqueId());
        sect.getMembers().put(player.getUniqueId(), new SectMember(player.getUniqueId(), player.getName(), SectRole.NGOAI_MON));
        playerToSect.put(player.getUniqueId(), sect.getId());
        sect.addAuditLog(player.getName(), "NHAP_MON", "Gia nhập Tông Môn", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);

        plugin.getBuffManager().applyBuffs(player);
        broadcastSect(sect, cfg.formatLang("Member.Joined", "player", player.getName(), "sect", sect.getName()));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
    }

    public void requestJoin(Player player, Sect sect) {
        ConfigManager cfg = plugin.getConfigManager();
        if (getSectByPlayer(player.getUniqueId()) != null) { cfg.send(player, "Common.AlreadyInSect"); return; }
        int max = getMaxMembers(sect);
        if (sect.getMembers().size() >= max) {
            cfg.send(player, "Member.SectFull", "current", sect.getMembers().size(), "max", max);
            return;
        }
        sect.getJoinRequests().put(player.getUniqueId(), player.getName());
        save(sect);
        cfg.send(player, "Member.RequestSent", "sect", sect.getName());
        String notify = cfg.formatLang("Member.RequestNotify", "player", player.getName());
        for (Player p : getOnlineMembers(sect)) {
            SectMember m = sect.getMember(p.getUniqueId());
            if (m != null && m.getRole().canAcceptRequest()) {
                p.sendMessage(TextUtil.comp(cfg.getPrefix() + notify));
            }
        }
    }

    public void approveJoinRequest(Player officer, UUID applicantUuid) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(officer.getUniqueId());
        if (sect == null) { cfg.send(officer, "Common.NotInSect"); return; }
        SectMember om = sect.getMember(officer.getUniqueId());
        if (om == null || !om.getRole().canAcceptRequest()) { cfg.send(officer, "Common.NoRolePerm"); return; }

        String applicantName = sect.getJoinRequests().remove(applicantUuid);
        if (applicantName == null) return;
        if (getSectByPlayer(applicantUuid) != null) {
            cfg.send(officer, "Member.TargetInSect", "player", applicantName);
            save(sect);
            return;
        }
        int max = getMaxMembers(sect);
        if (sect.getMembers().size() >= max) {
            cfg.send(officer, "Member.SectFull", "current", sect.getMembers().size(), "max", max);
            save(sect);
            return;
        }

        sect.getMembers().put(applicantUuid, new SectMember(applicantUuid, applicantName, SectRole.NGOAI_MON));
        playerToSect.put(applicantUuid, sect.getId());
        sect.addAuditLog(officer.getName(), "DUYET_DON", "Duyệt " + applicantName + " nhập môn", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);

        Player online = Bukkit.getPlayer(applicantUuid);
        if (online != null) {
            plugin.getBuffManager().applyBuffs(online);
        }
        broadcastSect(sect, cfg.formatLang("Member.Joined", "player", applicantName, "sect", sect.getName()));
    }

    public void rejectJoinRequest(Player officer, UUID applicantUuid) {
        Sect sect = getSectByPlayer(officer.getUniqueId());
        if (sect == null) return;
        SectMember om = sect.getMember(officer.getUniqueId());
        if (om == null || !om.getRole().canAcceptRequest()) return;
        sect.getJoinRequests().remove(applicantUuid);
        save(sect);
    }

    public void leaveSect(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return; }
        if (sect.getLeaderUuid().equals(player.getUniqueId())) {
            cfg.send(player, "Member.LeaderCannotLeave");
            return;
        }

        sect.getMembers().remove(player.getUniqueId());
        playerToSect.remove(player.getUniqueId());
        plugin.getChatManager().clearMode(player.getUniqueId());
        plugin.getBuffManager().removeBuffs(player);
        sect.addAuditLog(player.getName(), "XUAT_MON", "Rời khỏi Tông Môn", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);

        cfg.send(player, "Member.Left", "player", player.getName(), "sect", sect.getName());
        broadcastSect(sect, cfg.formatLang("Member.Left", "player", player.getName(), "sect", sect.getName()));
    }

    public void kickMember(Player actor, UUID targetUuid) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(actor.getUniqueId());
        if (sect == null) { cfg.send(actor, "Common.NotInSect"); return; }
        SectMember am = sect.getMember(actor.getUniqueId());
        SectMember tm = sect.getMember(targetUuid);
        if (am == null || tm == null) return;
        if (!am.getRole().canKick(tm.getRole())) { cfg.send(actor, "Common.NoRolePerm"); return; }

        sect.getMembers().remove(targetUuid);
        playerToSect.remove(targetUuid);
        plugin.getChatManager().clearMode(targetUuid);
        Player targetOnline = Bukkit.getPlayer(targetUuid);
        if (targetOnline != null) {
            plugin.getBuffManager().removeBuffs(targetOnline);
            cfg.send(targetOnline, "Member.YouWereKicked", "sect", sect.getName());
        }
        sect.addAuditLog(actor.getName(), "TRUC_XUAT", "Trục xuất " + tm.getName(), cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Member.Kicked", "player", tm.getName()), Sound.BLOCK_BEACON_DEACTIVATE);
    }

    public void promoteMember(Player actor, UUID targetUuid) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(actor.getUniqueId());
        if (sect == null) { cfg.send(actor, "Common.NotInSect"); return; }
        SectMember am = sect.getMember(actor.getUniqueId());
        SectMember tm = sect.getMember(targetUuid);
        if (am == null || tm == null) return;
        if (!am.getRole().canManageRoles() || am.getRole().getWeight() <= tm.getRole().getWeight()) {
            cfg.send(actor, "Common.NoRolePerm");
            return;
        }
        SectRole next = tm.getRole().promoteNext();
        if (next == tm.getRole() || next.getWeight() >= am.getRole().getWeight()) {
            cfg.send(actor, "Common.NoRolePerm");
            return;
        }
        tm.setRole(next);
        sect.addAuditLog(actor.getName(), "SAC_PHONG", tm.getName() + " -> " + next.getDisplayName(), cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Member.Promoted", "player", tm.getName(), "role", next.getPrefix()), Sound.ENTITY_VILLAGER_TRADE);
    }

    public void demoteMember(Player actor, UUID targetUuid) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(actor.getUniqueId());
        if (sect == null) { cfg.send(actor, "Common.NotInSect"); return; }
        SectMember am = sect.getMember(actor.getUniqueId());
        SectMember tm = sect.getMember(targetUuid);
        if (am == null || tm == null) return;
        if (!am.getRole().canManageRoles() || am.getRole().getWeight() <= tm.getRole().getWeight()) {
            cfg.send(actor, "Common.NoRolePerm");
            return;
        }
        SectRole prev = tm.getRole().demotePrev();
        if (prev == tm.getRole()) return;
        tm.setRole(prev);
        sect.addAuditLog(actor.getName(), "GIANG_CHUC", tm.getName() + " -> " + prev.getDisplayName(), cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Member.Demoted", "player", tm.getName(), "role", prev.getPrefix()), Sound.ENTITY_VILLAGER_TRADE);
    }

    public void transferLeadership(Player leader, UUID targetUuid) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(leader.getUniqueId());
        if (sect == null) { cfg.send(leader, "Common.NotInSect"); return; }
        if (!sect.getLeaderUuid().equals(leader.getUniqueId())) { cfg.send(leader, "Common.NoRolePerm"); return; }
        SectMember tm = sect.getMember(targetUuid);
        SectMember lm = sect.getMember(leader.getUniqueId());
        if (tm == null || lm == null || targetUuid.equals(leader.getUniqueId())) return;

        lm.setRole(SectRole.PHO_TONG_CHU);
        tm.setRole(SectRole.TONG_CHU);
        sect.setLeaderUuid(targetUuid);
        sect.addAuditLog(leader.getName(), "TRUYEN_VI", "Truyền ngôi Tông Chủ cho " + tm.getName(), cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Member.Transferred", "player", tm.getName()), Sound.UI_TOAST_CHALLENGE_COMPLETE);
    }

    public void disbandSect(Sect sect, String actorName) {
        ConfigManager cfg = plugin.getConfigManager();
        plugin.getWarManager().forceEndWarsInvolving(sect.getId());
        plugin.getVaultManager().closeAndRemoveVaults(sect.getId());
        plugin.getBuffManager().clearArrayBossBar(sect.getId());

        List<Player> online = getOnlineMembers(sect);
        String msg = cfg.formatLang("Member.Disbanded", "player", actorName, "sect", sect.getName());
        for (UUID u : new ArrayList<>(sect.getMembers().keySet())) {
            playerToSect.remove(u);
            plugin.getChatManager().clearMode(u);
        }
        for (Player p : online) {
            plugin.getBuffManager().removeBuffs(p);
            p.sendMessage(TextUtil.comp(cfg.getPrefix() + msg));
        }

        // Clean references in other sects' diplomacy maps
        for (Sect other : sectsById.values()) {
            if (other.getRelations().remove(sect.getId()) != null) {
                save(other);
            }
        }

        sectsById.remove(sect.getId());
        nameToSectId.remove(normalizeKey(sect.getName()));
        tagToSectId.remove(normalizeKey(sect.getTag()));
        plugin.getStorage().deleteSectAsync(sect.getId());
    }

    public boolean renameSect(Player player, String newRawName) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canEditInfo()) { cfg.send(player, "Common.NoRolePerm"); return false; }

        String newName = TextUtil.stripColor(newRawName).trim();
        int min = cfg.getConfig().getInt("Creation.MinNameLength", 3);
        int max = cfg.getConfig().getInt("Creation.MaxNameLength", 20);
        if (newName.length() < min || newName.length() > max) {
            cfg.send(player, "Create.InvalidName", "min", min, "max", max);
            return false;
        }
        String key = normalizeKey(newName);
        if (nameToSectId.containsKey(key) && !sect.getId().equals(nameToSectId.get(key))) {
            cfg.send(player, "Create.NameExists");
            return false;
        }

        double costMoney = cfg.getConfig().getDouble("Creation.RenameCostMoney", 100000.0);
        long costLt = cfg.getConfig().getLong("Creation.RenameCostLinhThach", 50L);
        if (sect.getBankMoney() < costMoney || sect.getBankLinhThach() < costLt) {
            cfg.send(player, "Economy.BankInsufficient");
            return false;
        }
        sect.setBankMoney(sect.getBankMoney() - costMoney);
        sect.setBankLinhThach(sect.getBankLinhThach() - costLt);

        nameToSectId.remove(normalizeKey(sect.getName()));
        sect.setName(newName);
        nameToSectId.put(key, sect.getId());
        sect.addAuditLog(player.getName(), "DOI_TEN", "Đổi tên thành " + newName, cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, "&#9BE8B0✔ &fTông Môn đã đổi danh xưng thành &#48FB6A&l" + newName + "&f!");
        return true;
    }

    public boolean changeTag(Player player, String newRawTag) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canEditInfo()) { cfg.send(player, "Common.NoRolePerm"); return false; }

        String tag = TextUtil.stripColor(newRawTag).trim().toUpperCase(Locale.ROOT);
        int min = cfg.getConfig().getInt("Creation.MinTagLength", 2);
        int max = cfg.getConfig().getInt("Creation.MaxTagLength", 5);
        if (tag.length() < min || tag.length() > max || !TAG_PATTERN.matcher(tag).matches()) {
            cfg.send(player, "Create.InvalidTag", "min", min, "max", max);
            return false;
        }
        String key = normalizeKey(tag);
        if (tagToSectId.containsKey(key) && !sect.getId().equals(tagToSectId.get(key))) {
            cfg.send(player, "Create.NameExists");
            return false;
        }
        long costLt = cfg.getConfig().getLong("Creation.TagChangeCostLinhThach", 30L);
        if (sect.getBankLinhThach() < costLt) {
            cfg.send(player, "Economy.BankInsufficient");
            return false;
        }
        sect.setBankLinhThach(sect.getBankLinhThach() - costLt);
        tagToSectId.remove(normalizeKey(sect.getTag()));
        sect.setTag(tag);
        tagToSectId.put(key, sect.getId());
        sect.addAuditLog(player.getName(), "DOI_TAG", "Đổi ký hiệu thành [" + tag + "]", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, "&#9BE8B0✔ &fKý hiệu Tông Môn đã đổi thành &8[&e" + tag + "&8]&f!");
        return true;
    }

    public boolean depositMoney(Player player, double amount) {
        ConfigManager cfg = plugin.getConfigManager();
        if (amount <= 0) { cfg.send(player, "Common.InvalidNumber"); return false; }
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        if (!plugin.getVaultHook().isReady() || !plugin.getVaultHook().withdraw(player, amount)) {
            cfg.send(player, "Create.NotEnoughMoney", "amount", TextUtil.formatMoney(amount));
            return false;
        }

        double mPerC = Math.max(1.0, cfg.getConfig().getDouble("Sect.MoneyPerContribution", 1000.0));
        double mPerE = Math.max(1.0, cfg.getConfig().getDouble("Sect.MoneyPerSectExp", 500.0));
        double contribMult = sect.isArrayActive() ? cfg.getBuffsCfg().getDouble("TuLinhTran.ContributionMultiplier", 1.5) : 1.0;

        long contrib = Math.max(1L, Math.round((amount / mPerC) * contribMult));
        long exp = Math.max(1L, Math.round(amount / mPerE));

        sect.setBankMoney(sect.getBankMoney() + amount);
        sect.addExp(exp);
        SectMember m = sect.getMember(player.getUniqueId());
        if (m != null) {
            m.addContribution(contrib);
            m.addDonatedMoney(amount);
        }
        sect.addAuditLog(player.getName(), "NAP_TIEN", "+" + TextUtil.formatMoney(amount) + "$", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Economy.DepositedMoney",
                "player", player.getName(), "amount", TextUtil.formatMoney(amount), "contrib", contrib, "exp", exp), Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
        return true;
    }

    public boolean depositLinhThach(Player player, long amount) {
        ConfigManager cfg = plugin.getConfigManager();
        if (amount <= 0) { cfg.send(player, "Common.InvalidNumber"); return false; }
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        if (!plugin.getScoreHook().isReady() || !plugin.getScoreHook().take(player, "linhthach", amount)) {
            cfg.send(player, "Create.NotEnoughLinhThach", "amount", TextUtil.formatLong(amount));
            return false;
        }

        long ltPerC = Math.max(1L, cfg.getConfig().getLong("Sect.LinhThachPerContribution", 1L));
        long ltPerE = Math.max(1L, cfg.getConfig().getLong("Sect.LinhThachPerSectExp", 5L));
        double contribMult = sect.isArrayActive() ? cfg.getBuffsCfg().getDouble("TuLinhTran.ContributionMultiplier", 1.5) : 1.0;

        long contrib = Math.max(1L, Math.round(amount * ltPerC * contribMult));
        long exp = amount * ltPerE;

        sect.setBankLinhThach(sect.getBankLinhThach() + amount);
        sect.addExp(exp);
        SectMember m = sect.getMember(player.getUniqueId());
        if (m != null) {
            m.addContribution(contrib);
            m.addDonatedLinhThach(amount);
        }
        sect.addAuditLog(player.getName(), "NAP_LT", "+" + amount + " Linh Thạch", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Economy.DepositedLinhThach",
                "player", player.getName(), "amount", TextUtil.formatLong(amount), "contrib", contrib, "exp", exp), Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
        return true;
    }

    public boolean withdrawMoney(Player player, double amount) {
        ConfigManager cfg = plugin.getConfigManager();
        if (amount <= 0) { cfg.send(player, "Common.InvalidNumber"); return false; }
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canWithdrawBank()) { cfg.send(player, "Common.NoRolePerm"); return false; }
        if (sect.getBankMoney() < amount) { cfg.send(player, "Economy.BankInsufficient"); return false; }
        if (!plugin.getVaultHook().isReady()) return false;

        sect.setBankMoney(sect.getBankMoney() - amount);
        plugin.getVaultHook().deposit(player, amount);
        sect.addAuditLog(player.getName(), "RUT_TIEN", "-" + TextUtil.formatMoney(amount) + "$", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Economy.WithdrewMoney", "player", player.getName(), "amount", TextUtil.formatMoney(amount)));
        return true;
    }

    public boolean withdrawLinhThach(Player player, long amount) {
        ConfigManager cfg = plugin.getConfigManager();
        if (amount <= 0) { cfg.send(player, "Common.InvalidNumber"); return false; }
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canWithdrawBank()) { cfg.send(player, "Common.NoRolePerm"); return false; }
        if (sect.getBankLinhThach() < amount) { cfg.send(player, "Economy.BankInsufficient"); return false; }
        if (!plugin.getScoreHook().isReady()) return false;

        sect.setBankLinhThach(sect.getBankLinhThach() - amount);
        plugin.getScoreHook().give(player, "linhthach", amount);
        sect.addAuditLog(player.getName(), "RUT_LT", "-" + amount + " Linh Thạch", cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);
        broadcastSect(sect, cfg.formatLang("Economy.WithdrewLinhThach", "player", player.getName(), "amount", TextUtil.formatLong(amount)));
        return true;
    }

    public boolean upgradeSect(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canUpgradeSect()) { cfg.send(player, "Common.NoRolePerm"); return false; }

        ConfigManager.LevelSpec next = cfg.getNextLevel(sect.getLevel());
        if (next == null) { cfg.send(player, "Upgrade.MaxLevel"); return false; }

        if (sect.getExp() < next.requiredExp() || sect.getBankMoney() < next.costMoney() || sect.getBankLinhThach() < next.costLinhThach()) {
            cfg.send(player, "Upgrade.NeedMore",
                    "exp", TextUtil.formatLong(next.requiredExp()),
                    "money", TextUtil.formatMoney(next.costMoney()),
                    "lt", TextUtil.formatLong(next.costLinhThach()));
            return false;
        }

        sect.setBankMoney(sect.getBankMoney() - next.costMoney());
        sect.setBankLinhThach(sect.getBankLinhThach() - next.costLinhThach());
        sect.setLevel(next.level());
        sect.addPower(next.powerBonus());
        sect.addAuditLog(player.getName(), "DOT_PHA", "Đột phá Tông Môn Cấp " + next.level(), cfg.getConfig().getInt("Sect.MaxAuditLogs", 40));
        save(sect);

        Bukkit.broadcast(TextUtil.comp(cfg.formatLang("Upgrade.SuccessBroadcast",
                "sect", sect.getName(), "level", next.level(), "tier", next.name())));
        for (Player p : getOnlineMembers(sect)) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.1f);
        }
        return true;
    }

    /**
     * Migrates legacy guilds from plugins/TuTienCore/tongmon/*.yml (Json-in-YAML) into TongMonV2 safely.
     */
    public int migrateFromTuTienCore() {
        File legacyDir = new File(plugin.getDataFolder().getParentFile(), "TuTienCore/tongmon");
        if (!legacyDir.exists() || !legacyDir.isDirectory()) return 0;

        File[] files = legacyDir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) return 0;

        int imported = 0;
        for (File f : files) {
            try {
                YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
                String jsonStr = yml.getString("Json");
                if (jsonStr == null || jsonStr.isBlank()) continue;
                JsonObject obj = JsonParser.parseString(jsonStr).getAsJsonObject();
                String ownerName = obj.has("owner") ? obj.get("owner").getAsString() : null;
                String rawName = obj.has("name") ? obj.get("name").getAsString() : ownerName;
                String desc = obj.has("describe") ? obj.get("describe").getAsString() : "";
                if (ownerName == null || rawName == null) continue;

                String cleanName = TextUtil.stripColor(rawName).trim();
                if (cleanName.length() < 2) cleanName = ownerName;
                if (nameToSectId.containsKey(normalizeKey(cleanName))) continue;

                UUID ownerUuid = resolveUuid(ownerName);
                if (playerToSect.containsKey(ownerUuid)) continue;

                // Generate unique tag
                String baseTag = cleanName.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
                if (baseTag.length() < 2) baseTag = "TM";
                if (baseTag.length() > 4) baseTag = baseTag.substring(0, 4);
                String tag = baseTag;
                int suffix = 1;
                while (tagToSectId.containsKey(normalizeKey(tag))) {
                    tag = baseTag.substring(0, Math.min(3, baseTag.length())) + (suffix++);
                }

                Sect sect = new Sect(UUID.randomUUID().toString(), cleanName, tag, ownerUuid, ownerName);
                if (desc != null && !desc.isBlank()) sect.setDescription(desc);

                if (obj.has("stats") && obj.get("stats").isJsonObject()) {
                    JsonObject stats = obj.getAsJsonObject("stats");
                    if (stats.has("power")) {
                        sect.setPower(Math.max(10L, stats.get("power").getAsLong()));
                    }
                }

                if (obj.has("member") && obj.get("member").isJsonObject()) {
                    JsonObject mWrap = obj.getAsJsonObject("member");
                    if (mWrap.has("member") && mWrap.get("member").isJsonObject()) {
                        JsonObject mMap = mWrap.getAsJsonObject("member");
                        for (Map.Entry<String, JsonElement> entry : mMap.entrySet()) {
                            String mName = entry.getKey();
                            String oldRole = entry.getValue().getAsString();
                            UUID mUuid = resolveUuid(mName);
                            if (mUuid.equals(ownerUuid) || playerToSect.containsKey(mUuid)) continue;
                            SectRole mapped = switch (oldRole.toUpperCase(Locale.ROOT)) {
                                case "LEADER" -> SectRole.TONG_CHU;
                                case "CO_LEADER" -> SectRole.PHO_TONG_CHU;
                                default -> SectRole.NOI_MON;
                            };
                            sect.getMembers().put(mUuid, new SectMember(mUuid, mName, mapped));
                        }
                    }
                }

                sect.addAuditLog("SYSTEM", "MIGRATE", "Nhập từ TuTienCore cũ", 40);
                registerInMemory(sect);
                save(sect);
                imported++;
            } catch (Exception e) {
                plugin.getLogger().warning("Skipped legacy guild file " + f.getName() + ": " + e.getMessage());
            }
        }
        return imported;
    }

    private UUID resolveUuid(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) return cached.getUniqueId();
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private String normalizeKey(String s) {
        return TextUtil.stripColor(s == null ? "" : s).trim().toLowerCase(Locale.ROOT);
    }
}
