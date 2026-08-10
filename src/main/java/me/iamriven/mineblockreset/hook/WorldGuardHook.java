package me.iamriven.mineblockreset.hook;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import me.iamriven.mineblockreset.mine.BlockPosition;
import me.iamriven.mineblockreset.mine.Cuboid;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class WorldGuardHook {

    public boolean isAvailable() {
        return Bukkit.getPluginManager().getPlugin("WorldGuard") != null;
    }

    public Optional<ProtectedRegion> getRegion(String worldName, String regionId) {
        World world = Bukkit.getWorld(worldName);
        if (world == null || !isAvailable()) {
            return Optional.empty();
        }

        RegionManager regionManager = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        if (regionManager == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(regionManager.getRegion(regionId));
    }

    public boolean isInside(String worldName, String regionId, Location location) {
        if (location.getWorld() == null || !location.getWorld().getName().equals(worldName)) {
            return false;
        }

        return getRegion(worldName, regionId)
                .map(region -> region.contains(location.getBlockX(), location.getBlockY(), location.getBlockZ()))
                .orElse(false);
    }

    public Optional<Cuboid> getCuboid(String worldName, String regionId) {
        return getRegion(worldName, regionId)
                .map(region -> {
                    BlockVector3 min = region.getMinimumPoint();
                    BlockVector3 max = region.getMaximumPoint();
                    return new Cuboid(worldName, min.x(), min.y(), min.z(), max.x(), max.y(), max.z());
                });
    }

    public Map<BlockPosition, Material> scanCandidateBlocks(String worldName, String regionId) {
        Optional<Cuboid> cuboidOptional = getCuboid(worldName, regionId);
        World world = Bukkit.getWorld(worldName);
        if (cuboidOptional.isEmpty() || world == null) {
            return Map.of();
        }

        Cuboid cuboid = cuboidOptional.get();
        ProtectedRegion region = getRegion(worldName, regionId).orElse(null);
        if (region == null) {
            return Map.of();
        }

        Map<BlockPosition, Material> candidateBlocks = new LinkedHashMap<>();
        for (int x = cuboid.minX(); x <= cuboid.maxX(); x++) {
            for (int y = cuboid.minY(); y <= cuboid.maxY(); y++) {
                for (int z = cuboid.minZ(); z <= cuboid.maxZ(); z++) {
                    if (!region.contains(x, y, z)) {
                        continue;
                    }

                    Material material = world.getBlockAt(x, y, z).getType();
                    if (material.isBlock()
                            && material != Material.AIR
                            && material != Material.CAVE_AIR
                            && material != Material.VOID_AIR
                            && material != Material.BEDROCK) {
                        candidateBlocks.put(new BlockPosition(worldName, x, y, z), material);
                    }
                }
            }
        }

        return candidateBlocks;
    }
}