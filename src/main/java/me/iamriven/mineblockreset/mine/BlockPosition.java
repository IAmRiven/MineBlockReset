package me.iamriven.mineblockreset.mine;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

public record BlockPosition(String worldName, int x, int y, int z) {

    public static BlockPosition fromBlock(Block block) {
        return new BlockPosition(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    public static BlockPosition fromLocation(Location location) {
        if (location.getWorld() == null) {
            throw new IllegalArgumentException("La localización no tiene mundo");
        }
        return new BlockPosition(location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public Block getBlock(World world) {
        return world.getBlockAt(x, y, z);
    }
}
