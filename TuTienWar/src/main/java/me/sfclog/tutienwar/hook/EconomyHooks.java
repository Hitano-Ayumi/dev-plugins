package me.sfclog.tutienwar.hook;

import me.sfclog.protocolscore2.api.ScoreAPI;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

public class EconomyHooks {

    private Economy vault;
    private boolean score2;

    public void setup() {
        setupVault();
        this.score2 = Bukkit.getPluginManager().getPlugin("ProtocolScore2") != null;
    }

    public boolean setupVault() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.vault = rsp.getProvider();
        }
        return this.vault != null;
    }

    public boolean hasVault() { return vault != null; }
    public boolean hasScore2() { return score2; }

    public boolean hasMoney(OfflinePlayer p, double amount) {
        return amount <= 0 || (vault != null && vault.has(p, amount));
    }

    public boolean takeMoney(OfflinePlayer p, double amount) {
        if (amount <= 0) return true;
        return vault != null && vault.withdrawPlayer(p, amount).transactionSuccess();
    }

    public void giveMoney(OfflinePlayer p, double amount) {
        if (amount > 0 && vault != null) vault.depositPlayer(p, amount);
    }

    public boolean hasLinhThach(OfflinePlayer p, long amount) {
        if (amount <= 0) return true;
        if (!score2) return false;
        try {
            return ScoreAPI.has_api(p, "linhthach", amount);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean takeLinhThach(OfflinePlayer p, long amount) {
        if (amount <= 0) return true;
        if (!score2) return false;
        try {
            return ScoreAPI.buy_silent_api(p, "linhthach", amount);
        } catch (Throwable t) {
            return false;
        }
    }

    public void giveLinhThach(OfflinePlayer p, long amount) {
        if (amount <= 0 || !score2) return;
        try {
            ScoreAPI.give_silent_api(p, "linhthach", amount);
        } catch (Throwable ignored) {}
    }
}
