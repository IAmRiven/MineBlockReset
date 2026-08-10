package me.iamriven.mineblockreset.placeholder;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.iamriven.mineblockreset.MineBlockResetPlugin;
import me.iamriven.mineblockreset.mine.Mine;
import me.iamriven.mineblockreset.mine.MineManager;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;

public final class MinePlaceholderExpansion extends PlaceholderExpansion {

    private final MineBlockResetPlugin plugin;
    private final MineManager mineManager;

    public MinePlaceholderExpansion(MineBlockResetPlugin plugin, MineManager mineManager) {
        this.plugin = plugin;
        this.mineManager = mineManager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "mineblockreset";
    }

    @Override
    public @NotNull String getAuthor() {
        return "IAmRiven";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        String lower = params.toLowerCase(Locale.ROOT);

        if (lower.equals("current_time") || lower.equals("current_remaining")) {
            if (!(offlinePlayer instanceof Player player)) {
                return "NoMine";
            }
            Optional<Mine> mine = mineManager.getMineAt(player.getLocation());
            return mine.map(mineManager::formatRemainingTime).orElse("NoMine");
        }

        if (lower.equals("current_name")) {
            if (!(offlinePlayer instanceof Player player)) {
                return "NoMine";
            }
            return mineManager.getMineAt(player.getLocation()).map(Mine::getName).orElse("NoMine");
        }

        if (lower.startsWith("time_")) {
            String mineName = params.substring("time_".length());
            return mineManager.getMine(mineName)
                    .map(mineManager::formatRemainingTime)
                    .orElse("UnknownMine");
        }

        if (lower.startsWith("seconds_")) {
            String mineName = params.substring("seconds_".length());
            return mineManager.getMine(mineName)
                    .map(mine -> String.valueOf(mineManager.getRemainingSeconds(mine)))
                    .orElse("0");
        }

        return null;
    }
}