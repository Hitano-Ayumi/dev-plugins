package me.sfclog.tutiendokiep.config;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MessagesConfig {

    private final Main plugin;
    private YamlConfiguration cfg;

    public MessagesConfig(Main plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        MainConfig.mergeMissingDefaults(file, "messages.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
    }

    public String prefix() {
        return cfg.getString("prefix", "&8(&#48FB6A&lĐ&#62FB74&lộ &#7CFC7E&lᴋ&#96FC88&lɪ&#B0FD92&lế&#CAFD9C&lᴘ&8) &f");
    }

    public String raw(String path, Object... kv) {
        String s = cfg.getString(path, "&cMissing message: " + path);
        return FormatUtils.applyPlaceholders(s, kv);
    }

    public String rawOrDefault(String path, String def, Object... kv) {
        String s = cfg.getString(path, def);
        return FormatUtils.applyPlaceholders(s, kv);
    }

    public List<String> lines(String path, Object... kv) {
        List<String> src = cfg.getStringList(path);
        List<String> out = new ArrayList<>(src.size());
        for (String line : src) {
            out.add(FormatUtils.applyPlaceholders(line, kv));
        }
        return out;
    }

    public void send(CommandSender sender, String path, Object... kv) {
        if (sender == null) return;
        sender.sendMessage(FormatUtils.comp(prefix() + raw(path, kv)));
    }

    public void sendNoPrefix(CommandSender sender, String path, Object... kv) {
        if (sender == null) return;
        sender.sendMessage(FormatUtils.comp(raw(path, kv)));
    }

    public void sendLines(CommandSender sender, String path, Object... kv) {
        if (sender == null) return;
        for (String line : lines(path, kv)) {
            sender.sendMessage(FormatUtils.comp(line));
        }
    }

    public void broadcast(String path, Object... kv) {
        var comp = FormatUtils.comp(raw(path, kv));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(comp);
        }
        Bukkit.getConsoleSender().sendMessage(comp);
    }
}
