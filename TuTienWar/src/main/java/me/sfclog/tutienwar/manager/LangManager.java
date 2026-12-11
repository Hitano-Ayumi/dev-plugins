package me.sfclog.tutienwar.manager;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.util.TextUtil;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class LangManager {

    private static final Title.Times EVENT_TIMES = Title.Times.times(
            Duration.ofMillis(400),
            Duration.ofMillis(4000),
            Duration.ofMillis(800)
    );

    private final Main plugin;
    private FileConfiguration lang;

    public LangManager(Main plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File f = new File(plugin.getDataFolder(), "lang.yml");
        if (!f.exists()) plugin.saveResource("lang.yml", false);
        this.lang = YamlConfiguration.loadConfiguration(f);

        // Deep-merge every missing nested key (e.g. Event.AntiFarmBlocked, Titles.*) into existing lang.yml
        try (InputStream is = plugin.getResource("lang.yml")) {
            if (is != null) {
                YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(is, StandardCharsets.UTF_8));
                boolean changed = false;
                for (String key : def.getKeys(true)) {
                    if (!def.isConfigurationSection(key) && !this.lang.isSet(key)) {
                        this.lang.set(key, def.get(key));
                        changed = true;
                    }
                }
                if (changed) {
                    this.lang.save(f);
                }
            }
        } catch (Exception ignored) {}
    }

    public boolean isAllowedParticipant(Player p) {
        if (p == null) return false;
        if (!plugin.getConfig().getBoolean("Testing.TesterOnlyMode", false)) return true;
        return p.isOp() || p.hasPermission("tutienwar.tester") || p.hasPermission("tutienwar.admin");
    }

    public Collection<Player> getAudience() {
        List<Player> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isAllowedParticipant(p)) list.add(p);
        }
        return list;
    }

    public String prefix() {
        return lang.getString("Prefix", "&8(&#FF8FA3&lᴛôɴɢ ᴍôɴ ᴄʜɪếɴ&8) &f");
    }

    public String raw(String path, Object... kv) {
        String s = lang.getString(path, "&cMissing lang: " + path);
        return apply(s, kv);
    }

    public void send(CommandSender sender, String path, Object... kv) {
        sender.sendMessage(TextUtil.comp(prefix() + raw(path, kv)));
    }

    public void broadcast(String path, Object... kv) {
        var comp = TextUtil.comp(raw(path, kv));
        for (Player p : getAudience()) {
            p.sendMessage(comp);
        }
        Bukkit.getConsoleSender().sendMessage(comp);
    }

    public void broadcastRaw(String message) {
        var comp = TextUtil.comp(message);
        for (Player p : getAudience()) {
            p.sendMessage(comp);
        }
        Bukkit.getConsoleSender().sendMessage(comp);
    }

    public void broadcastLines(String path, Object... kv) {
        List<String> lines = lang.getStringList(path);
        for (String l : lines) {
            var comp = TextUtil.comp(apply(l, kv));
            for (Player p : getAudience()) {
                p.sendMessage(comp);
            }
            Bukkit.getConsoleSender().sendMessage(comp);
        }
    }

    public void showTitleGlobal(String baseKey, String defTitle, String defSubtitle, Object... kv) {
        String t = apply(lang.getString(baseKey + ".Title", defTitle), kv);
        String s = apply(lang.getString(baseKey + ".Subtitle", defSubtitle), kv);
        if (t.isEmpty() && s.isEmpty()) return;
        Title title = Title.title(TextUtil.comp(t), TextUtil.comp(s), EVENT_TIMES);
        for (Player p : getAudience()) {
            p.showTitle(title);
        }
    }

    public void showTitleToGuild(GuildData guild, String baseKey, String defTitle, String defSubtitle, Object... kv) {
        if (guild == null) return;
        String t = apply(lang.getString(baseKey + ".Title", defTitle), kv);
        String s = apply(lang.getString(baseKey + ".Subtitle", defSubtitle), kv);
        if (t.isEmpty() && s.isEmpty()) return;
        Title title = Title.title(TextUtil.comp(t), TextUtil.comp(s), EVENT_TIMES);
        for (Player p : plugin.getTuTienBridge().getOnlineMembers(guild)) {
            if (isAllowedParticipant(p)) {
                p.showTitle(title);
            }
        }
    }

    private String apply(String s, Object... kv) {
        if (s == null) return "";
        if (kv != null) {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                s = s.replace("<" + kv[i] + ">", String.valueOf(kv[i + 1]));
            }
        }
        return s;
    }
}
