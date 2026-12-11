package me.sfclog.tongmonv2.hook;

import me.sfclog.tutiencore.data.PlayerData;
import me.sfclog.tutiencore.data.PlayerDataManage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public class TuTienHook {

    private boolean available;

    public boolean setup() {
        this.available = Bukkit.getPluginManager().getPlugin("TuTienCore") != null;
        return available;
    }

    public boolean isReady() {
        return available;
    }

    public int getCanhGioiWeight(Player player) {
        if (!available || player == null) return 999;
        try {
            PlayerData pd = PlayerDataManage.getData(player);
            if (pd != null && pd.score != null) {
                return pd.score.getCanhGioi_Weight();
            }
        } catch (Throwable ignored) {}
        return 1;
    }

    public String getCanhGioiName(Player player) {
        if (!available || player == null) return "&7Phàm Nhân";
        try {
            PlayerData pd = PlayerDataManage.getData(player);
            if (pd != null && pd.score != null) {
                String name = pd.score.getCanhGioi_Name();
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Throwable ignored) {}
        return "&7Phàm Nhân";
    }

    public String getCanhGioiNameByPlayerName(String playerName) {
        if (!available || playerName == null) return "&7Không rõ";
        try {
            PlayerData pd = PlayerDataManage.getData(playerName);
            if (pd != null && pd.score != null) {
                String name = pd.score.getCanhGioi_Name();
                if (name != null && !name.isEmpty()) return name;
            }
        } catch (Throwable ignored) {}
        return "&7Chưa trực tuyến";
    }

    public boolean giveLinhKhi(Player player, long amount) {
        if (!available || player == null || amount <= 0) return false;
        try {
            PlayerData pd = PlayerDataManage.getData(player);
            if (pd != null) {
                pd.giveLinhKhi(amount);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean giveLinhLuc(Player player, long amount) {
        if (!available || player == null || amount <= 0) return false;
        try {
            PlayerData pd = PlayerDataManage.getData(player);
            if (pd != null) {
                pd.giveLinhLuc(player, amount);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
}
