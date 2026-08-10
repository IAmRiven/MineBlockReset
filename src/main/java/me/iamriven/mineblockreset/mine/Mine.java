package me.iamriven.mineblockreset.mine;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class Mine {

    private final String name;
    private String displayName;
    private final String worldGuardRegionId;
    private final Cuboid region;
    private final Map<BlockPosition, Material> candidateBlocks;
    private final Map<Material, Integer> materialWeights;
    private long resetIntervalSeconds;
    private long nextResetEpochSecond;

    public Mine(String name, String displayName, String worldGuardRegionId, Cuboid region, Map<BlockPosition, Material> candidateBlocks, Map<Material, Integer> materialWeights, long resetIntervalSeconds) {
        this.name = name;
        this.displayName = (displayName == null || displayName.isBlank()) ? name : displayName;
        this.worldGuardRegionId = worldGuardRegionId;
        this.region = region;
        this.candidateBlocks = new LinkedHashMap<>(candidateBlocks);
        this.materialWeights = new LinkedHashMap<>();
        setMaterialWeights(materialWeights);
        this.resetIntervalSeconds = resetIntervalSeconds;
        this.nextResetEpochSecond = 0L;
    }

    public String getName() {
        return name;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = (displayName == null || displayName.isBlank()) ? name : displayName;
    }

    public String getWorldGuardRegionId() {
        return worldGuardRegionId;
    }

    public Cuboid getRegion() {
        return region;
    }

    public Map<BlockPosition, Material> getCandidateBlocks() {
        return Collections.unmodifiableMap(candidateBlocks);
    }

    public Set<Material> getAvailableMaterials() {
        return new LinkedHashSet<>(materialWeights.keySet());
    }

    public Set<BlockPosition> getMineBlocks() {
        return new LinkedHashSet<>(candidateBlocks.keySet());
    }

    public boolean isMineBlock(BlockPosition position) {
        return candidateBlocks.containsKey(position) && !materialWeights.isEmpty();
    }

    /**
     * A position belongs to the mine, but only the currently displayed
     * material may be broken. The configured materials are the reset pool.
     */
    public boolean isMineBlock(BlockPosition position, Material currentMaterial) {
        return isMineBlock(position) && materialWeights.containsKey(currentMaterial);
    }

    public List<Material> getMaterials() {
        return Collections.unmodifiableList(new ArrayList<>(materialWeights.keySet()));
    }

    public Map<Material, Integer> getMaterialWeights() {
        return Collections.unmodifiableMap(materialWeights);
    }

    public int getMaterialWeight(Material material) {
        return materialWeights.getOrDefault(material, 0);
    }

    public int getTotalWeight() {
        return materialWeights.values().stream().mapToInt(Integer::intValue).sum();
    }

    public double getMaterialPercentage(Material material) {
        int totalWeight = getTotalWeight();
        if (totalWeight <= 0) {
            return 0D;
        }
        return (getMaterialWeight(material) * 100D) / totalWeight;
    }

    public void setMaterials(List<Material> materials) {
        Map<Material, Integer> weights = new LinkedHashMap<>();
        for (Material material : materials) {
            if (material != null) {
                weights.putIfAbsent(material, 1);
            }
        }
        setMaterialWeights(weights);
    }

    public void setMaterialWeights(Map<Material, Integer> materialWeights) {
        this.materialWeights.clear();
        for (Map.Entry<Material, Integer> entry : materialWeights.entrySet()) {
            Material material = entry.getKey();
            Integer weight = entry.getValue();
            if (material != null && weight != null && weight > 0) {
                this.materialWeights.put(material, weight);
            }
        }
    }

    public void toggleMaterial(Material material) {
        if (materialWeights.containsKey(material)) {
            materialWeights.remove(material);
            return;
        }
        if (candidateBlocks.containsValue(material)) {
            materialWeights.put(material, 1);
        }
    }

    public Material selectRandomMaterial(ThreadLocalRandom random) {
        int totalWeight = getTotalWeight();
        if (totalWeight <= 0) {
            return null;
        }

        int roll = random.nextInt(totalWeight) + 1;
        int accumulated = 0;
        for (Map.Entry<Material, Integer> entry : materialWeights.entrySet()) {
            accumulated += entry.getValue();
            if (roll <= accumulated) {
                return entry.getKey();
            }
        }
        return materialWeights.keySet().stream().findFirst().orElse(null);
    }

    public long getResetIntervalSeconds() {
        return resetIntervalSeconds;
    }

    public void setResetIntervalSeconds(long resetIntervalSeconds) {
        this.resetIntervalSeconds = resetIntervalSeconds;
    }

    public long getNextResetEpochSecond() {
        return nextResetEpochSecond;
    }

    public void setNextResetEpochSecond(long nextResetEpochSecond) {
        this.nextResetEpochSecond = nextResetEpochSecond;
    }
}
