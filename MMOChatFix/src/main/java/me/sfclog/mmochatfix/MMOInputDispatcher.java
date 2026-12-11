package me.sfclog.mmochatfix;

import io.lumine.mythic.lib.util.ChatInput;
import net.Indyuce.mmoitems.api.edition.input.ChatEdition;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class MMOInputDispatcher {

    private static final long DEDUP_WINDOW_MS = 150L;

    private final Main plugin;
    private final ConcurrentHashMap<UUID, InterceptRecord> recentInterceptions = new ConcurrentHashMap<>();
    private final AtomicLong interceptedCount = new AtomicLong(0L);

    private volatile boolean mmoItemsAvailable = false;
    private volatile boolean mythicLibAvailable = false;
    private volatile Field chatInputPlayerField = null;

    public MMOInputDispatcher(Main plugin) {
        this.plugin = plugin;
        refreshPluginHooks();
    }

    public void refreshPluginHooks() {
        Plugin mi = Bukkit.getPluginManager().getPlugin("MMOItems");
        if (mi != null && mi.isEnabled()) {
            try {
                Class.forName("net.Indyuce.mmoitems.api.edition.input.ChatEdition");
                this.mmoItemsAvailable = true;
            } catch (Throwable ignored) {
                this.mmoItemsAvailable = false;
            }
        } else {
            this.mmoItemsAvailable = false;
        }

        Plugin ml = Bukkit.getPluginManager().getPlugin("MythicLib");
        if (ml != null && ml.isEnabled()) {
            try {
                Class<?> cls = Class.forName("io.lumine.mythic.lib.util.ChatInput");
                Field f = cls.getDeclaredField("player");
                f.setAccessible(true);
                this.chatInputPlayerField = f;
                this.mythicLibAvailable = true;
            } catch (Throwable ignored) {
                this.mythicLibAvailable = false;
                this.chatInputPlayerField = null;
            }
        } else {
            this.mythicLibAvailable = false;
            this.chatInputPlayerField = null;
        }
    }

    public boolean isMMOItemsAvailable() {
        return this.mmoItemsAvailable;
    }

    public boolean isMythicLibAvailable() {
        return this.mythicLibAvailable;
    }

    public long getInterceptedCount() {
        return this.interceptedCount.get();
    }

    /**
     * Checks whether the same (player, message) was already intercepted in the last 150ms
     * (handles Paper firing both AsyncChatEvent and AsyncPlayerChatEvent for a single chat packet).
     */
    public boolean wasRecentlyIntercepted(UUID uuid, String message) {
        InterceptRecord rec = this.recentInterceptions.get(uuid);
        if (rec == null) {
            return false;
        }
        long age = System.currentTimeMillis() - rec.timestampMs;
        if (age > DEDUP_WINDOW_MS) {
            this.recentInterceptions.remove(uuid, rec);
            return false;
        }
        return rec.message.equals(message);
    }

    /**
     * Inspects active MMOItems ChatEdition and MythicLib ChatInput listeners for this player.
     * If any match, delivers the raw message to them and returns true (caller must cancel the event).
     */
    @SuppressWarnings("deprecation")
    public boolean tryDispatch(Player player, String message) {
        if (!this.mmoItemsAvailable && !this.mythicLibAvailable) {
            return false;
        }

        List<Listener> matched = findActiveListeners(player);
        if (matched.isEmpty()) {
            return false;
        }

        this.recentInterceptions.put(player.getUniqueId(), new InterceptRecord(message, System.currentTimeMillis()));
        this.interceptedCount.incrementAndGet();

        boolean async = !Bukkit.isPrimaryThread();
        AsyncPlayerChatEvent synthetic = new AsyncPlayerChatEvent(async, player, message, Collections.emptySet());

        for (Listener listener : matched) {
            try {
                if (this.mmoItemsAvailable && isChatEdition(listener)) {
                    dispatchChatEdition(listener, synthetic);
                } else if (this.mythicLibAvailable && isChatInput(listener)) {
                    dispatchChatInput(listener, synthetic);
                }
            } catch (Throwable ex) {
                this.plugin.getLogger().warning("Loi chuyen tiep chat input cho " + player.getName() + ": " + ex.getMessage());
            }
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    public int countActiveSessions() {
        if (!this.mmoItemsAvailable && !this.mythicLibAvailable) {
            return 0;
        }
        int count = 0;
        RegisteredListener[] registered = AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners();
        for (RegisteredListener rl : registered) {
            Listener l = rl.getListener();
            if ((this.mmoItemsAvailable && isChatEdition(l)) || (this.mythicLibAvailable && isChatInput(l))) {
                count++;
            }
        }
        return count;
    }

    public void clearPlayer(UUID uuid) {
        this.recentInterceptions.remove(uuid);
    }

    public void clearAll() {
        this.recentInterceptions.clear();
    }

    @SuppressWarnings("deprecation")
    private List<Listener> findActiveListeners(Player player) {
        List<Listener> matched = null;
        RegisteredListener[] registered = AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners();

        for (RegisteredListener rl : registered) {
            Listener l = rl.getListener();
            boolean hit = false;

            if (this.mmoItemsAvailable && isChatEdition(l)) {
                Player owner = getChatEditionPlayer(l);
                if (owner != null && owner.getUniqueId().equals(player.getUniqueId())) {
                    hit = true;
                }
            } else if (this.mythicLibAvailable && isChatInput(l)) {
                Player owner = getChatInputPlayer(l);
                if (owner != null && owner.getUniqueId().equals(player.getUniqueId())) {
                    hit = true;
                }
            }

            if (hit) {
                if (matched == null) {
                    matched = new ArrayList<>(1);
                }
                if (!matched.contains(l)) {
                    matched.add(l);
                }
            }
        }
        return matched != null ? matched : Collections.emptyList();
    }

    private boolean isChatEdition(Listener listener) {
        return listener instanceof ChatEdition;
    }

    private Player getChatEditionPlayer(Listener listener) {
        return ((ChatEdition) listener).getPlayer();
    }

    @SuppressWarnings("deprecation")
    private void dispatchChatEdition(Listener listener, AsyncPlayerChatEvent synthetic) {
        ((ChatEdition) listener).a(synthetic);
    }

    private boolean isChatInput(Listener listener) {
        return listener instanceof ChatInput;
    }

    private Player getChatInputPlayer(Listener listener) {
        Field f = this.chatInputPlayerField;
        if (f == null) {
            return null;
        }
        try {
            return (Player) f.get(listener);
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private void dispatchChatInput(Listener listener, AsyncPlayerChatEvent synthetic) {
        ((ChatInput) listener).a(synthetic);
    }

    private record InterceptRecord(String message, long timestampMs) {}
}
