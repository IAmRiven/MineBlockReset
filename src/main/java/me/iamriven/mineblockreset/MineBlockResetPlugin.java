package me.iamriven.mineblockreset;

import me.iamriven.mineblockreset.command.MineCommand;
import me.iamriven.mineblockreset.hook.WorldGuardHook;
import me.iamriven.mineblockreset.listener.MineBlockListener;
import me.iamriven.mineblockreset.menu.MineEditMenu;
import me.iamriven.mineblockreset.mine.MineManager;
import me.iamriven.mineblockreset.placeholder.MinePlaceholderExpansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class MineBlockResetPlugin extends JavaPlugin {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private MineManager mineManager;
    private MinePlaceholderExpansion placeholderExpansion;
    private MineEditMenu mineEditMenu;
    private WorldGuardHook worldGuardHook;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResourceIfNotExists("mines.yml");

        this.worldGuardHook = new WorldGuardHook();
        this.mineManager = new MineManager(this);
        this.mineManager.load();
        this.mineEditMenu = new MineEditMenu(mineManager);

        PluginCommand command = getCommand("mbr");
        if (command == null) {
            throw new IllegalStateException("No se pudo registrar el comando /mbr");
        }

        MineCommand mineCommand = new MineCommand(this, mineManager, mineEditMenu);
        command.setExecutor(mineCommand);
        command.setTabCompleter(mineCommand);

        getServer().getPluginManager().registerEvents(new MineBlockListener(this, mineManager), this);
        getServer().getPluginManager().registerEvents(mineEditMenu, this);

        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            this.placeholderExpansion = new MinePlaceholderExpansion(this, mineManager);
            this.placeholderExpansion.register();
            getLogger().info("PlaceholderAPI detectado. Placeholders registrados correctamente.");
        }
    }

    @Override
    public void onDisable() {
        if (placeholderExpansion != null) {
            placeholderExpansion.unregister();
        }
        if (mineManager != null) {
            mineManager.shutdown();
        }
    }

    private void saveResourceIfNotExists(String resourcePath) {
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            throw new IllegalStateException("No se pudo crear la carpeta de datos del plugin");
        }

        java.io.File file = new java.io.File(getDataFolder(), resourcePath);
        if (!file.exists()) {
            saveResource(resourcePath, false);
        }
    }

    public WorldGuardHook getWorldGuardHook() {
        return worldGuardHook;
    }

    public boolean isDebugEnabled() {
        return getConfig().getBoolean("debug", false);
    }

    public void setDebugEnabled(boolean enabled) {
        getConfig().set("debug", enabled);
        saveConfig();
    }

    public boolean isMineResetBroadcastEnabled() {
        return getConfig().getBoolean("messages.mine-reset-broadcast-enabled", true);
    }

    public void setMineResetBroadcastEnabled(boolean enabled) {
        getConfig().set("messages.mine-reset-broadcast-enabled", enabled);
        saveConfig();
    }

    public Component getMineResetBroadcastMessage(String mineName, int blocks) {
        String message = getConfig().getString("messages.mine-reset-broadcast", "&aLa mina &e{mine} &ase ha reiniciado. &7Bloques regenerados: &f{blocks}");
        return LEGACY.deserialize(message
                .replace("{mine}", mineName)
                .replace("{blocks}", String.valueOf(blocks)));
    }

    public void reloadPlugin() {
        reloadConfig();
        if (mineManager != null) {
            mineManager.shutdown();
            mineManager.load();
        }
    }
}
