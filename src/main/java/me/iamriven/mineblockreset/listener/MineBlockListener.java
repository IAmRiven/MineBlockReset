package me.iamriven.mineblockreset.listener;

import me.iamriven.mineblockreset.MineBlockResetPlugin;
import me.iamriven.mineblockreset.mine.BlockPosition;
import me.iamriven.mineblockreset.mine.Mine;
import me.iamriven.mineblockreset.mine.MineManager;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public final class MineBlockListener implements Listener {

    private final MineBlockResetPlugin plugin;
    private final MineManager mineManager;

    public MineBlockListener(MineBlockResetPlugin plugin, MineManager mineManager) {
        this.plugin = plugin;
        this.mineManager = mineManager;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onBlockBreakStart(BlockBreakEvent event) {
        if (!plugin.isDebugEnabled()) {
            return;
        }
        debug("BREAK LOWEST: jugador=" + event.getPlayer().getName()
                + " modo=" + event.getPlayer().getGameMode()
                + " bloque=" + event.getBlock().getType()
                + " cancelled=" + event.isCancelled());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onBlockDamage(BlockDamageEvent event) {
        if (!plugin.isDebugEnabled()) {
            return;
        }
        Mine mine = mineManager.getMineAt(event.getBlock().getLocation()).orElse(null);
        debug("DAMAGE MONITOR: jugador=" + event.getPlayer().getName()
                + " modo=" + event.getPlayer().getGameMode()
                + " bloque=" + event.getBlock().getType()
                + " cancelled=" + event.isCancelled()
                + " mina=" + (mine == null ? "ninguna" : mine.getName()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Mine mine = mineManager.getMineAt(block.getLocation()).orElse(null);
        debug("MONITOR: jugador=" + event.getPlayer().getName()
                + " bloque=" + block.getType() + " ubicación=" + format(block)
                + " cancelledInicial=" + event.isCancelled()
                + " mina=" + (mine == null ? "ninguna" : mine.getName()));
        if (mine == null) {
            return;
        }

        BlockPosition position = BlockPosition.fromBlock(block);
        boolean candidate = mine.getCandidateBlocks().containsKey(position);
        boolean active = mine.isMineBlock(position, block.getType());
        debug("Mina=" + mine.getName()
                + " wgRegion=" + mine.getWorldGuardRegionId()
                + " candidate=" + candidate
                + " active=" + active
                + " materialesActivos=" + mine.getMaterials());
        if (!candidate || !active) {
            debug("CANCELADO por MineBlockReset: bloque no activo");
            event.setCancelled(true);
            return;
        }

        // En MONITOR se ejecuta después de WorldGuard y permite ignorar su
        // cancelación únicamente para bloques activos de una mina registrada.
        event.setCancelled(false);
        debug("AUTORIZADO por MineBlockReset: cancelledFinal=" + event.isCancelled());

        if (block.getType() == Material.BEDROCK) {
            debug("CANCELADO por MineBlockReset: es BEDROCK");
            event.setCancelled(true);
            return;
        }

        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (block.getType() != Material.BEDROCK) {
                    block.setType(Material.BEDROCK, false);
                }
            });
        }
    }

    private void debug(String message) {
        if (plugin.isDebugEnabled()) {
            plugin.getLogger().info("[DEBUG] " + message);
        }
    }

    private String format(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (mineManager.getMineAt(event.getBlockPlaced().getLocation()).isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null) {
            return;
        }

        Mine mine = mineManager.getMineAt(event.getClickedBlock().getLocation()).orElse(null);
        if (mine == null) {
            return;
        }

        if (event.getAction().isLeftClick()) {
            BlockPosition position = BlockPosition.fromBlock(event.getClickedBlock());
            boolean active = mine.isMineBlock(position, event.getClickedBlock().getType());
            debug("INTERACT LEFT_CLICK: bloque=" + event.getClickedBlock().getType()
                    + " mina=" + mine.getName() + " active=" + active
                    + " cancelledAntes=" + event.isCancelled());
            // No cancelar el click de un bloque activo: así Bukkit puede crear
            // el BlockBreakEvent, que es donde se procesa la mina.
            if (active) {
                event.setCancelled(false);
                return;
            }
            event.setCancelled(true);
            debug("CANCELADO interact: bloque no activo");
            return;
        }

        switch (event.getAction()) {
            case RIGHT_CLICK_BLOCK, PHYSICAL -> event.setCancelled(true);
            default -> {
            }
        }
    }
}
