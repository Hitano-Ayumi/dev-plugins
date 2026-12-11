package me.sfclog.tongmonv2.manager;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.model.SectRelation;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class ChatManager {

    public enum ChatMode { PUBLIC, SECT, ALLY }

    private final Main plugin;
    private final Map<UUID, ChatMode> chatModes = new ConcurrentHashMap<>();
    private final Map<UUID, Consumer<String>> chatPrompts = new ConcurrentHashMap<>();

    public ChatManager(Main plugin) {
        this.plugin = plugin;
    }

    public ChatMode getMode(UUID uuid) {
        return chatModes.getOrDefault(uuid, ChatMode.PUBLIC);
    }

    public void clearMode(UUID uuid) {
        chatModes.remove(uuid);
        chatPrompts.remove(uuid);
    }

    public void setPublicMode(Player player) {
        chatModes.remove(player.getUniqueId());
        player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                + "&#FFC98Aℹ &fĐã chuyển về kênh chat &fThế Giới (Chat Tổng)&f."));
        player.playSound(player.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_OFF, 1.0f, 0.95f);
    }

    public void toggleMode(Player player, ChatMode target) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) {
            plugin.getConfigManager().send(player, "Common.NotInSect");
            return;
        }
        ChatMode current = getMode(player.getUniqueId());
        ChatMode next = (current == target) ? ChatMode.PUBLIC : target;
        if (next == ChatMode.PUBLIC) {
            setPublicMode(player);
        } else {
            chatModes.put(player.getUniqueId(), next);
            String label = next == ChatMode.SECT ? "&#48FB6AThiên Lý Truyền Âm (Tông Môn)" : "&#8CC9FBKênh Liên Minh";
            player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                    + "&#9BE8B0✔ &fĐã khai mở " + label + "&f! Gõ lại lệnh (hoặc &e/tongmon chat&f) để quay về Chat Tổng."));
            player.playSound(player.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 1.0f, 1.15f);
        }
    }

    public void promptInput(Player player, String promptMessage, Consumer<String> handler) {
        player.closeInventory();
        player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + promptMessage
                + " &7(Gõ &chuy &7để hủy)"));
        player.playSound(player.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.8f, 1.2f);
        chatPrompts.put(player.getUniqueId(), handler);
    }

    /**
     * Unified chat interceptor called by ProtocolChat's PublicChatEvent (or Paper AsyncChatEvent fallback).
     * Returns true if the message was consumed (must cancel global broadcast).
     */
    public boolean handleIncomingChat(Player player, String plainMessage) {
        if (player == null || plainMessage == null) return false;

        // 1. Pending interactive GUI chat prompt takes highest priority
        Consumer<String> promptHandler = chatPrompts.remove(player.getUniqueId());
        if (promptHandler != null) {
            String trimmed = plainMessage.trim();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (trimmed.equalsIgnoreCase("huy") || trimmed.equalsIgnoreCase("cancel")) {
                    player.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix() + "&#FFC98Aℹ &fĐã hủy thao tác."));
                    player.playSound(player.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_OFF, 0.8f, 1.0f);
                } else {
                    promptHandler.accept(trimmed);
                }
            });
            return true;
        }

        // 2. Quick prefix shortcuts (@ for Sect, ! for Ally)
        String sectChar = plugin.getConfigManager().getConfig().getString("Chat.SectPrefixChar", "@");
        String allyChar = plugin.getConfigManager().getConfig().getString("Chat.AllyPrefixChar", "!");

        if (!sectChar.isEmpty() && plainMessage.startsWith(sectChar) && plainMessage.length() > sectChar.length()) {
            if (plugin.getSectManager().getSectByPlayer(player.getUniqueId()) != null) {
                String body = plainMessage.substring(sectChar.length()).trim();
                Bukkit.getScheduler().runTask(plugin, () -> sendSectMessage(player, body));
                return true;
            }
        }
        if (!allyChar.isEmpty() && plainMessage.startsWith(allyChar) && plainMessage.length() > allyChar.length()) {
            if (plugin.getSectManager().getSectByPlayer(player.getUniqueId()) != null) {
                String body = plainMessage.substring(allyChar.length()).trim();
                Bukkit.getScheduler().runTask(plugin, () -> sendAllyMessage(player, body));
                return true;
            }
        }

        // 3. Toggled Sect / Ally chat mode
        ChatMode mode = getMode(player.getUniqueId());
        if (mode == ChatMode.SECT) {
            if (plugin.getSectManager().getSectByPlayer(player.getUniqueId()) == null) {
                chatModes.remove(player.getUniqueId());
                return false;
            }
            Bukkit.getScheduler().runTask(plugin, () -> sendSectMessage(player, plainMessage));
            return true;
        }
        if (mode == ChatMode.ALLY) {
            if (plugin.getSectManager().getSectByPlayer(player.getUniqueId()) == null) {
                chatModes.remove(player.getUniqueId());
                return false;
            }
            Bukkit.getScheduler().runTask(plugin, () -> sendAllyMessage(player, plainMessage));
            return true;
        }

        return false;
    }

    public void sendSectMessage(Player sender, String message) {
        Sect sect = plugin.getSectManager().getSectByPlayer(sender.getUniqueId());
        if (sect == null) {
            plugin.getConfigManager().send(sender, "Common.NotInSect");
            return;
        }
        SectMember m = sect.getMember(sender.getUniqueId());
        String rolePrefix = m != null ? m.getRole().getPrefix() : "";
        String fmt = plugin.getConfigManager().getConfig().getString(
                "Chat.SectFormat",
                "&8[&#48FB6A&lᴛʀᴜʏềɴ âᴍ&8] <role_prefix> &f<player>&8 » &#E8FFEE<message>");
        String rendered = fmt
                .replace("<role_prefix>", rolePrefix)
                .replace("<player>", sender.getName())
                .replace("<sect_tag>", sect.getTag())
                .replace("<message>", message);
        var comp = TextUtil.comp(rendered);
        for (Player p : plugin.getSectManager().getOnlineMembers(sect)) {
            p.sendMessage(comp);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BIT, 0.85f, 1.25f);
        }
    }

    public void sendAllyMessage(Player sender, String message) {
        Sect sect = plugin.getSectManager().getSectByPlayer(sender.getUniqueId());
        if (sect == null) {
            plugin.getConfigManager().send(sender, "Common.NotInSect");
            return;
        }
        SectMember m = sect.getMember(sender.getUniqueId());
        String rolePrefix = m != null ? m.getRole().getPrefix() : "";
        String fmt = plugin.getConfigManager().getConfig().getString(
                "Chat.AllyFormat",
                "&8[&#8CC9FB&lʟɪêɴ ᴍɪɴʜ&8] &7[<sect_tag>] <role_prefix> &f<player>&8 » &#E0F2FE<message>");
        String rendered = fmt
                .replace("<role_prefix>", rolePrefix)
                .replace("<player>", sender.getName())
                .replace("<sect_tag>", sect.getTag())
                .replace("<message>", message);
        var comp = TextUtil.comp(rendered);

        for (Player p : plugin.getSectManager().getOnlineMembers(sect)) {
            p.sendMessage(comp);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.85f, 1.2f);
        }
        for (Map.Entry<String, SectRelation> e : sect.getRelations().entrySet()) {
            if (e.getValue() == SectRelation.ALLY) {
                Sect ally = plugin.getSectManager().getSectById(e.getKey());
                if (ally != null && ally.getRelation(sect.getId()) == SectRelation.ALLY) {
                    for (Player p : plugin.getSectManager().getOnlineMembers(ally)) {
                        p.sendMessage(comp);
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.85f, 1.2f);
                    }
                }
            }
        }
    }
}
