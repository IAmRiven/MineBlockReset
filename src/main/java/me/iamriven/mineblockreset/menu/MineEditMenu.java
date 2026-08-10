package me.iamriven.mineblockreset.menu;

import me.iamriven.mineblockreset.mine.Mine;
import me.iamriven.mineblockreset.mine.MineManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MineEditMenu implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final MineManager mineManager;
    private final Map<UUID, Mine> viewers = new HashMap<>();
    private final Map<UUID, Map<Material, Integer>> viewerWeights = new HashMap<>();
    private final Map<UUID, Map<Integer, Material>> slotMappings = new HashMap<>();

    public MineEditMenu(MineManager mineManager) {
        this.mineManager = mineManager;
    }

    public void open(Player player, Mine mine) {
        Inventory inventory = Bukkit.createInventory(null, 54, component("&8Editar mina: &b" + mine.getName()));
        viewers.put(player.getUniqueId(), mine);
        viewerWeights.put(player.getUniqueId(), new LinkedHashMap<>(mine.getMaterialWeights()));
        refreshInventory(player.getUniqueId(), inventory, mine);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Mine mine = viewers.get(player.getUniqueId());
        if (mine == null) {
            return;
        }

        if (event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            event.setCancelled(true);
            ItemStack current = event.getCurrentItem();
            if (current == null || current.getType().isAir()) {
                return;
            }
            Material material = current.getType();
            if (!isValidMineMaterial(material)) {
                player.sendMessage(ChatColor.RED + "Ese bloque no se puede usar en la mina.");
                return;
            }

            Map<Material, Integer> weights = viewerWeights.get(player.getUniqueId());
            if (weights == null) {
                return;
            }
            if (weights.containsKey(material)) {
                weights.put(material, weights.get(material) + 1);
                player.sendMessage(ChatColor.YELLOW + material.name() + ChatColor.GRAY + " ahora tiene peso " + ChatColor.WHITE + weights.get(material) + ChatColor.GRAY + ".");
            } else {
                if (weights.size() >= 45) {
                    player.sendMessage(ChatColor.RED + "No caben más materiales en el editor.");
                    return;
                }
                weights.put(material, 1);
                player.sendMessage(ChatColor.GREEN + "Añadido " + material.name() + ChatColor.GRAY + " con peso inicial " + ChatColor.WHITE + "1" + ChatColor.GRAY + ".");
            }
            refreshInventory(player.getUniqueId(), event.getView().getTopInventory(), mine);
            return;
        }

        if (event.getRawSlot() == 49) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= 45) {
            return;
        }

        Map<Integer, Material> mapping = slotMappings.get(player.getUniqueId());
        Map<Material, Integer> weights = viewerWeights.get(player.getUniqueId());
        if (mapping == null || weights == null) {
            return;
        }

        Material material = mapping.get(event.getRawSlot());
        if (material == null) {
            return;
        }

        if (event.isShiftClick() || event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP) {
            weights.remove(material);
            player.sendMessage(ChatColor.RED + "Has eliminado " + material.name() + " de la mina.");
            refreshInventory(player.getUniqueId(), event.getView().getTopInventory(), mine);
            return;
        }

        int currentWeight = weights.getOrDefault(material, 1);
        if (event.isLeftClick()) {
            weights.put(material, currentWeight + 1);
        } else if (event.isRightClick()) {
            if (currentWeight <= 1) {
                weights.remove(material);
            } else {
                weights.put(material, currentWeight - 1);
            }
        }
        refreshInventory(player.getUniqueId(), event.getView().getTopInventory(), mine);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !viewers.containsKey(player.getUniqueId())) {
            return;
        }

        if (event.getRawSlots().stream().anyMatch(slot -> slot < event.getView().getTopInventory().getSize() && slot != 49)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        Mine mine = viewers.remove(playerId);
        Map<Material, Integer> weights = viewerWeights.remove(playerId);
        slotMappings.remove(playerId);
        if (mine != null) {
            if (weights == null) {
                weights = new LinkedHashMap<>();
            }
            mineManager.updateMaterialWeights(mine, weights);
        }
    }

    private ItemStack createMaterialItem(Mine mine, Material material, int weight) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(component("&a" + material.name()));
        meta.lore(List.of(
                component("&7Peso: &f" + weight),
                component("&7Aparición aproximada: &f" + String.format("%.2f", mine.getMaterialPercentage(material)) + "%"),
                component("&aClick izquierdo: &7subir peso (+1)"),
                component("&6Click derecho: &7bajar peso (-1)"),
                component("&cShift click o Q: &7eliminar material")
        ));
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createInfoItem(Mine mine) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(component("&bResumen de la mina"));
        meta.lore(List.of(
                component("&7Materiales activos: &f" + mine.getMaterials().size()),
                component("&7Peso total: &f" + mine.getTotalWeight()),
                component("&7Bloques activos: &f" + mine.getMineBlocks().size()),
                component("&eClick en tu inventario para añadir bloques"),
                component("&eIzq/Der sobre un bloque para cambiar su %"),
                component("&eCierra el menú para guardar")
        ));
        item.setItemMeta(meta);
        return item;
    }

    private void refreshInventory(UUID playerId, Inventory inventory, Mine mine) {
        Map<Material, Integer> weights = viewerWeights.get(playerId);
        Map<Integer, Material> mapping = new HashMap<>();
        for (int slot = 0; slot < 45; slot++) {
            inventory.setItem(slot, null);
        }

        if (weights != null) {
            mine.setMaterialWeights(weights);
            int slot = 0;
            for (Map.Entry<Material, Integer> entry : weights.entrySet()) {
                if (slot >= 45) {
                    break;
                }
                inventory.setItem(slot, createMaterialItem(mine, entry.getKey(), entry.getValue()));
                mapping.put(slot, entry.getKey());
                slot++;
            }
        }

        inventory.setItem(49, createInfoItem(mine));
        slotMappings.put(playerId, mapping);
    }

    private boolean isValidMineMaterial(Material material) {
        return material != null && material.isBlock() && material.isItem() && material != Material.BEDROCK;
    }

    private Component component(String text) {
        return LEGACY.deserialize(text);
    }
}