package me.iamriven.mineblockreset.mine;

import org.bukkit.Location;
import org.bukkit.World;

public record Cuboid(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public static Cuboid fromLocations(Location first, Location second) {
        if (first.getWorld() == null || second.getWorld() == null) {
            throw new IllegalArgumentException("Las posiciones deben pertenecer a un mundo");
        }
        if (!first.getWorld().getName().equals(second.getWorld().getName())) {
            throw new IllegalArgumentException("Las dos posiciones deben estar en el mismo mundo");
        }

        return new Cuboid(
                first.getWorld().getName(),
                Math.min(first.getBlockX(), second.getBlockX()),
                Math.min(first.getBlockY(), second.getBlockY()),
                Math.min(first.getBlockZ(), second.getBlockZ()),
                Math.max(first.getBlockX(), second.getBlockX()),
                Math.max(first.getBlockY(), second.getBlockY()),
                Math.max(first.getBlockZ(), second.getBlockZ())
        );
    }

    public boolean contains(Location location) {
        World world = location.getWorld();
        if (world == null || !world.getName().equals(worldName)) {
            return false;
        }

        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public int volume() {
        return (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }
}
