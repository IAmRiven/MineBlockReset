package me.iamriven.mineblockreset.mine;

import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import me.iamriven.mineblockreset.hook.WorldGuardHook;
import me.iamriven.mineblockreset.MineBlockResetPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.time.Instant;

public final class MineManager {

    private final MineBlockResetPlugin plugin;
    private final WorldGuardHook worldGuardHook;
    private final File minesFile;
    private final Map<String, Mine> mines = new LinkedHashMap<>();
    private final Map<String, BukkitTask> resetTasks = new HashMap<>();
    private final Map<UUID, Selection> selections = new HashMap<>();

    public MineManager(MineBlockResetPlugin plugin) {
        this.plugin = plugin;
        this.worldGuardHook = plugin.getWorldGuardHook();
        this.minesFile = new File(plugin.getDataFolder(), "mines.yml");
    }

    public void load() {
        mines.clear();

        YamlConfiguration configuration = YamlConfiguration.loadConfiguration(minesFile);
        ConfigurationSection minesSection = configuration.getConfigurationSection("mines");
        if (minesSection == null) {
            return;
        }

        for (String mineName : minesSection.getKeys(false)) {
            ConfigurationSection section = minesSection.getConfigurationSection(mineName);
            if (section == null) {
                continue;
            }

            String world = section.getString("world");
            String displayName = section.getString("display-name", mineName);
            String worldGuardRegionId = section.getString("worldguard-region");
            if (world == null) {
                continue;
            }

            Map<Material, Integer> materialWeights = loadMaterialWeights(section);

            Cuboid cuboid = (worldGuardRegionId != null ? worldGuardHook.getCuboid(world, worldGuardRegionId).orElse(null) : null);
            if (cuboid == null) {
                cuboid = new Cuboid(
                        world,
                        section.getInt("minX"),
                        section.getInt("minY"),
                        section.getInt("minZ"),
                        section.getInt("maxX"),
                        section.getInt("maxY"),
                        section.getInt("maxZ")
                );
            }

            Map<BlockPosition, Material> candidateBlocks = new LinkedHashMap<>();
            for (String raw : section.getStringList("blocks")) {
                String[] parts = raw.split(":");
                if (parts.length != 4) {
                    continue;
                }
                Material material = Material.matchMaterial(parts[3], false);
                if (material == null || !material.isBlock() || material == Material.BEDROCK) {
                    continue;
                }
                candidateBlocks.put(new BlockPosition(world, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])), material);
            }

            if (candidateBlocks.isEmpty()) {
                candidateBlocks = scanCandidateBlocks(cuboid);
            }

            Mine mine = new Mine(mineName, displayName, worldGuardRegionId == null ? "" : worldGuardRegionId, cuboid, candidateBlocks, materialWeights, Math.max(1L, section.getLong("reset-seconds", 60L)));
            mines.put(normalize(mineName), mine);
            scheduleReset(mine);
        }
    }

    public void shutdown() {
        resetTasks.values().forEach(task -> {
            if (task != null) {
                task.cancel();
            }
        });
        resetTasks.clear();
        save();
    }

    public Selection getSelection(UUID playerId) {
        return selections.computeIfAbsent(playerId, ignored -> new Selection());
    }

    public Collection<Mine> getMines() {
        return Collections.unmodifiableCollection(mines.values());
    }

    public Optional<Mine> getMine(String name) {
        return Optional.ofNullable(mines.get(normalize(name)));
    }

    public Optional<Mine> getMineAt(Location location) {
        return mines.values().stream()
                .filter(mine -> isInsideMineRegion(mine, location))
                .findFirst();
    }

    public boolean isInsideMineRegion(Mine mine, Location location) {
        if (mine.getWorldGuardRegionId() != null && !mine.getWorldGuardRegionId().isBlank() && worldGuardHook.isAvailable()) {
            return worldGuardHook.isInside(mine.getRegion().worldName(), mine.getWorldGuardRegionId(), location);
        }
        return mine.getRegion().contains(location);
    }

    public long getRemainingSeconds(Mine mine) {
        long remaining = mine.getNextResetEpochSecond() - Instant.now().getEpochSecond();
        return Math.max(0L, remaining);
    }

    public String formatRemainingTime(Mine mine) {
        long totalSeconds = getRemainingSeconds(mine);
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }

    public Mine createMine(String name, String worldName, String worldGuardRegionId, long resetSeconds) {
        String normalized = normalize(name);
        if (mines.containsKey(normalized)) {
            throw new IllegalArgumentException("Ya existe una mina con ese nombre");
        }
        if (!worldGuardHook.isAvailable()) {
            throw new IllegalArgumentException("WorldGuard no está disponible en el servidor");
        }

        Cuboid cuboid = worldGuardHook.getCuboid(worldName, worldGuardRegionId)
                .orElseThrow(() -> new IllegalArgumentException("La región de WorldGuard no existe o no se pudo leer"));
        Map<BlockPosition, Material> candidateBlocks = worldGuardHook.scanCandidateBlocks(worldName, worldGuardRegionId);
        if (candidateBlocks.isEmpty()) {
            throw new IllegalArgumentException("No se encontraron bloques válidos dentro de la región");
        }

        Mine mine = new Mine(name, name, worldGuardRegionId, cuboid, candidateBlocks, Map.of(), Math.max(1L, resetSeconds));
        mines.put(normalized, mine);
        scheduleReset(mine);
        save();
        return mine;
    }

    public boolean deleteMine(String name) {
        String normalized = normalize(name);
        Mine removed = mines.remove(normalized);
        BukkitTask task = resetTasks.remove(normalized);
        if (task != null) {
            task.cancel();
        }

        if (removed == null) {
            return false;
        }

        save();
        return true;
    }

    public void updateReset(Mine mine, long resetSeconds) {
        mine.setResetIntervalSeconds(Math.max(1L, resetSeconds));
        scheduleReset(mine);
        save();
    }

    public void updateDisplayName(Mine mine, String displayName) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("El nombre visible no puede estar vacío");
        }
        mine.setDisplayName(displayName);
        save();
    }

    public void updateMaterials(Mine mine, List<Material> materials) {
        List<Material> validMaterials = materials.stream()
                .filter(material -> material != null
                        && material.isBlock()
                        && material.isItem()
                        && material != Material.BEDROCK)
                .distinct()
                .toList();
        if (validMaterials.size() != materials.size()) {
            throw new IllegalArgumentException("La lista contiene un material que no se puede usar como bloque de mina");
        }
        // El administrador puede elegir un bloque aunque ahora mismo no haya
        // ninguna unidad visible de ese material en la región (por ejemplo,
        // después de una rotura). En ese caso se usará cuando el reset lo genere.
        mine.setMaterials(validMaterials);
        save();
    }

    public void updateMaterialWeights(Mine mine, Map<Material, Integer> materialWeights) {
        Map<Material, Integer> validWeights = new LinkedHashMap<>();
        for (Map.Entry<Material, Integer> entry : materialWeights.entrySet()) {
            Material material = entry.getKey();
            Integer weight = entry.getValue();
            if (material == null || !material.isBlock() || !material.isItem() || material == Material.BEDROCK) {
                throw new IllegalArgumentException("La lista contiene un material que no se puede usar como bloque de mina");
            }
            if (weight == null || weight <= 0) {
                throw new IllegalArgumentException("Todos los porcentajes/pesos deben ser mayores que 0");
            }
            validWeights.put(material, weight);
        }
        mine.setMaterialWeights(validWeights);
        save();
    }

    public List<Material> scanMaterials(Cuboid cuboid) {
        return scanCandidateBlocks(cuboid).values().stream()
                .sorted(Comparator.comparing(Enum::name))
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public Map<BlockPosition, Material> scanCandidateBlocks(Cuboid cuboid) {
        World world = Bukkit.getWorld(cuboid.worldName());
        if (world == null) {
            return Map.of();
        }

        Map<BlockPosition, Material> candidateBlocks = new LinkedHashMap<>();
        for (int x = cuboid.minX(); x <= cuboid.maxX(); x++) {
            for (int y = cuboid.minY(); y <= cuboid.maxY(); y++) {
                for (int z = cuboid.minZ(); z <= cuboid.maxZ(); z++) {
                    Material material = world.getBlockAt(x, y, z).getType();
                    if (material.isBlock()
                            && material != Material.AIR
                            && material != Material.CAVE_AIR
                            && material != Material.VOID_AIR
                            && material != Material.BEDROCK) {
                        candidateBlocks.put(new BlockPosition(cuboid.worldName(), x, y, z), material);
                    }
                }
            }
        }

        return candidateBlocks;
    }

    public int resetMine(Mine mine) {
        return resetMine(mine, false);
    }

    public int resetMine(Mine mine, boolean scheduledReset) {
        World world = Bukkit.getWorld(mine.getRegion().worldName());
        if (world == null) {
            plugin.getLogger().warning("No se pudo resetear la mina '" + mine.getName() + "' porque el mundo no está cargado.");
            return 0;
        }

        int changed = 0;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (mine.getMaterialWeights().isEmpty()) {
            return 0;
        }

        for (BlockPosition position : mine.getMineBlocks()) {
            Block block = position.getBlock(world);
            // Solo se regeneran los bloques que fueron picados y quedaron en
            // bedrock. Los bloques que nunca se han picado se conservan.
            if (block.getType() != Material.BEDROCK) {
                continue;
            }
            Material selectedMaterial = mine.selectRandomMaterial(random);
            if (selectedMaterial == null) {
                continue;
            }
            block.setType(selectedMaterial, false);
            changed++;
        }

        if ((scheduledReset || changed > 0) && plugin.isMineResetBroadcastEnabled()) {
            Bukkit.broadcast(plugin.getMineResetBroadcastMessage(mine.getDisplayName(), changed));
        }
        return changed;
    }

    private void scheduleReset(Mine mine) {
        String normalized = normalize(mine.getName());
        BukkitTask existingTask = resetTasks.remove(normalized);
        if (existingTask != null) {
            existingTask.cancel();
        }

        long ticks = Math.max(20L, mine.getResetIntervalSeconds() * 20L);
        mine.setNextResetEpochSecond(Instant.now().plusSeconds(mine.getResetIntervalSeconds()).getEpochSecond());
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            resetMine(mine, true);
            mine.setNextResetEpochSecond(Instant.now().plusSeconds(mine.getResetIntervalSeconds()).getEpochSecond());
        }, ticks, ticks);
        resetTasks.put(normalized, task);
    }

    private void save() {
        YamlConfiguration configuration = new YamlConfiguration();

        for (Mine mine : mines.values()) {
            String base = "mines." + mine.getName();
            configuration.set(base + ".world", mine.getRegion().worldName());
            configuration.set(base + ".display-name", mine.getDisplayName());
            configuration.set(base + ".worldguard-region", mine.getWorldGuardRegionId());
            configuration.set(base + ".minX", mine.getRegion().minX());
            configuration.set(base + ".minY", mine.getRegion().minY());
            configuration.set(base + ".minZ", mine.getRegion().minZ());
            configuration.set(base + ".maxX", mine.getRegion().maxX());
            configuration.set(base + ".maxY", mine.getRegion().maxY());
            configuration.set(base + ".maxZ", mine.getRegion().maxZ());
            configuration.set(base + ".reset-seconds", mine.getResetIntervalSeconds());
            configuration.set(base + ".materials", mine.getMaterials().stream().map(Material::name).toList());
            configuration.set(base + ".material-weights", null);
            for (Map.Entry<Material, Integer> entry : mine.getMaterialWeights().entrySet()) {
                configuration.set(base + ".material-weights." + entry.getKey().name(), entry.getValue());
            }
            configuration.set(base + ".blocks", mine.getCandidateBlocks().entrySet().stream()
                    .map(entry -> entry.getKey().x() + ":" + entry.getKey().y() + ":" + entry.getKey().z() + ":" + entry.getValue().name())
                    .toList());
        }

        try {
            configuration.save(minesFile);
        } catch (IOException exception) {
            throw new IllegalStateException("No se pudo guardar mines.yml", exception);
        }
    }

    private String normalize(String input) {
        return input.toLowerCase(Locale.ROOT);
    }

    private Map<Material, Integer> loadMaterialWeights(ConfigurationSection section) {
        Map<Material, Integer> materialWeights = new LinkedHashMap<>();
        ConfigurationSection weightsSection = section.getConfigurationSection("material-weights");
        if (weightsSection != null) {
            for (String materialName : weightsSection.getKeys(false)) {
                Material material = Material.matchMaterial(materialName, false);
                if (material == null || !material.isBlock() || !material.isItem() || material == Material.BEDROCK) {
                    continue;
                }
                int weight = Math.max(1, weightsSection.getInt(materialName, 1));
                materialWeights.put(material, weight);
            }
            return materialWeights;
        }

        // Compatibilidad con configuraciones antiguas donde solo existía una lista
        // simple de materiales sin porcentajes.
        section.getStringList("materials").stream()
                .map(materialName -> Material.matchMaterial(materialName, false))
                .filter(material -> material != null && material.isBlock() && material.isItem() && material != Material.BEDROCK)
                .forEach(material -> materialWeights.putIfAbsent(material, 1));
        return materialWeights;
    }
}
