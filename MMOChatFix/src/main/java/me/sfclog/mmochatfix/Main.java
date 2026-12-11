package me.sfclog.mmochatfix;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

public final class Main extends JavaPlugin implements CommandExecutor {

    private MMOInputDispatcher dispatcher;
    private PrimaryChatListener primaryListener;
    private boolean fallbackRegistered = false;

    @Override
    public void onEnable() {
        this.dispatcher = new MMOInputDispatcher(this);
        this.primaryListener = new PrimaryChatListener(this.dispatcher);

        // Layer 1: Register BEFORE ProtocolChat (via loadbefore: [ProtocolChat])
        Bukkit.getPluginManager().registerEvents(this.primaryListener, this);

        if (getCommand("mmochatfix") != null) {
            getCommand("mmochatfix").setExecutor(this);
        }

        // Layer 2: Register ProtocolChat PublicChatEvent fallback after all plugins enable
        Bukkit.getScheduler().runTask(this, this::initHooksAfterStartup);
    }

    private void initHooksAfterStartup() {
        this.dispatcher.refreshPluginHooks();

        Plugin protocolChat = Bukkit.getPluginManager().getPlugin("ProtocolChat");
        if (protocolChat != null && protocolChat.isEnabled()) {
            try {
                Class.forName("me.sfclog.protocolchat.api.PublicChatEvent");
                Bukkit.getPluginManager().registerEvents(new ProtocolChatFallbackListener(this.dispatcher), this);
                this.fallbackRegistered = true;
            } catch (Throwable ex) {
                getLogger().warning("Khong the dang ky fallback PublicChatEvent: " + ex.getMessage());
            }
        }

        boolean loadedBeforeProtocolChat = isRegisteredBeforeProtocolChat();
        getLogger().info(String.format(
                "MMOChatFix v%s da kich hoat! MMOItems=%s | MythicLib=%s | ProtocolChat=%s | UuTienTruocProtocolChat=%s | Fallback=%s",
                getPluginMeta().getVersion(),
                this.dispatcher.isMMOItemsAvailable() ? "OK" : "KHONG",
                this.dispatcher.isMythicLibAvailable() ? "OK" : "KHONG",
                (protocolChat != null && protocolChat.isEnabled()) ? "OK" : "KHONG",
                loadedBeforeProtocolChat ? "OK" : "FALLBACK",
                this.fallbackRegistered ? "OK" : "KHONG"
        ));
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
        if (this.dispatcher != null) {
            this.dispatcher.clearAll();
        }
    }

    @SuppressWarnings("deprecation")
    private boolean isRegisteredBeforeProtocolChat() {
        int myIndex = -1;
        int protocolChatIndex = -1;
        RegisteredListener[] listeners = AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners();
        for (int i = 0; i < listeners.length; i++) {
            String owner = listeners[i].getPlugin().getName();
            if ("MMOChatFix".equals(owner) && myIndex == -1) {
                myIndex = i;
            } else if ("ProtocolChat".equals(owner) && protocolChatIndex == -1) {
                protocolChatIndex = i;
            }
        }
        return myIndex != -1 && (protocolChatIndex == -1 || myIndex < protocolChatIndex);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mmochatfix.admin")) {
            sender.sendMessage(Component.text("Ban khong co quyen su dung lenh nay.", NamedTextColor.RED));
            return true;
        }

        this.dispatcher.refreshPluginHooks();
        Plugin protocolChat = Bukkit.getPluginManager().getPlugin("ProtocolChat");
        boolean beforePC = isRegisteredBeforeProtocolChat();
        int activeSessions = this.dispatcher.countActiveSessions();

        Component prefix = Component.text("(", NamedTextColor.DARK_GRAY)
                .append(Component.text("MMOCHATFIX", TextColor.color(0x48FB6A), TextDecoration.BOLD))
                .append(Component.text(") ", NamedTextColor.DARK_GRAY));

        sender.sendMessage(prefix.append(Component.text("Trang thai bridge MMOItems <-> ProtocolChat:", NamedTextColor.WHITE)));
        sender.sendMessage(Component.text(" - MMOItems: ", NamedTextColor.GRAY)
                .append(statusText(this.dispatcher.isMMOItemsAvailable())));
        sender.sendMessage(Component.text(" - MythicLib: ", NamedTextColor.GRAY)
                .append(statusText(this.dispatcher.isMythicLibAvailable())));
        sender.sendMessage(Component.text(" - ProtocolChat: ", NamedTextColor.GRAY)
                .append(statusText(protocolChat != null && protocolChat.isEnabled())));
        sender.sendMessage(Component.text(" - Thu tu uu tien (truoc ProtocolChat): ", NamedTextColor.GRAY)
                .append(beforePC
                        ? Component.text("CHUAN (Layer 1)", NamedTextColor.GREEN)
                        : Component.text("DUNG FALLBACK (Layer 2)", NamedTextColor.YELLOW)));
        sender.sendMessage(Component.text(" - Phien nhap chat MMO dang mo: ", NamedTextColor.GRAY)
                .append(Component.text(String.valueOf(activeSessions), NamedTextColor.AQUA)));
        sender.sendMessage(Component.text(" - So lan chuyen tiep thanh cong: ", NamedTextColor.GRAY)
                .append(Component.text(String.valueOf(this.dispatcher.getInterceptedCount()), NamedTextColor.GREEN)));
        return true;
    }

    private Component statusText(boolean ok) {
        return ok
                ? Component.text("DA KET NOI", NamedTextColor.GREEN)
                : Component.text("CHUA TIM THAY", NamedTextColor.RED);
    }
}
