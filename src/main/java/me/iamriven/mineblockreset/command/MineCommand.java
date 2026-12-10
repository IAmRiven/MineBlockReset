package me.iamriven.mineblockreset.command;

import me.iamriven.mineblockreset.mine.Cuboid;
import me.iamriven.mineblockreset.mine.BlockPosition;
import me.iamriven.mineblockreset.mine.Mine;
import me.iamriven.mineblockreset.mine.MineManager;
import me.iamriven.mineblockreset.mine.Selection;
import me.iamriven.mineblockreset.menu.MineEditMenu;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

public final class MineCommand implements CommandExecutor, TabCompleter {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final me.iamriven.mineblockreset.MineBlockResetPlugin plugin;
    private final MineManager mineManager;
    private final MineEditMenu mineEditMenu;

    public MineCommand(me.iamriven.mineblockreset.MineBlockResetPlugin plugin, MineManager mineManager, MineEditMenu mineEditMenu) {
        this.plugin = plugin;
        this.mineManager = mineManager;
        this.mineEditMenu = mineEditMenu;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede usarlo un jugador.");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(player);
            return true;
        }

        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "create" -> handleCreate(player, args);
                case "list" -> handleList(player);
                case "info" -> handleInfo(player, args);
                case "edit" -> handleEdit(player, args);
                case "delete" -> handleDelete(player, args);
                case "reset" -> handleReset(player, args);
                case "setreset" -> handleSetReset(player, args);
                case "setdisplayname" -> handleSetDisplayName(player, args);
                case "setmaterials" -> handleSetMaterials(player, args);
                case "reload" -> handleReload(player);
                case "broadcast" -> handleBroadcast(player, args);
                case "debug" -> handleDebug(player, args);
                default -> sendHelp(player);
            }
        } catch (IllegalArgumentException exception) {
            player.sendMessage(component("&c" + exception.getMessage()));
        }

        return true;
    }

    private void handleCreate(Player player, String[] args) {
        if (args.length < 4) {
            throw new IllegalArgumentException("Uso: /mbr create <nombreMina> <regionWorldGuard> <segundosReset>");
        }

        long resetSeconds = parsePositiveLong(args[3], "El tiempo de reset debe ser un número positivo");
        Mine mine = mineManager.createMine(args[1], player.getWorld().getName(), args[2], resetSeconds);

        player.sendMessage(component("&aMina creada: &e" + mine.getName()));
        player.sendMessage(component("&7Región WorldGuard: &f" + mine.getWorldGuardRegionId()));
        player.sendMessage(component("&7Bloques candidatos detectados: &f" + mine.getCandidateBlocks().size()));
        player.sendMessage(component("&7La mina se ha creado sin materiales permitidos."));
        player.sendMessage(component("&eUsa &f/mbr edit " + mine.getName() + " &epara colocar los bloques que sí se podrán picar."));
    }

    private void handleList(Player player) {
        if (mineManager.getMines().isEmpty()) {
            player.sendMessage(component("&eNo hay minas creadas."));
            return;
        }

        String names = mineManager.getMines().stream()
                .map(Mine::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
        player.sendMessage(component("&bMinas: &f" + names));
    }

    private void handleInfo(Player player, String[] args) {
        if (args.length < 2) {
            throw new IllegalArgumentException("Uso: /mbr info <mina>");
        }

        Mine mine = requireMine(args[1]);
        player.sendMessage(component("&bInformación de la mina &e" + mine.getName()));
        player.sendMessage(component("&7Nombre visible: &f" + mine.getDisplayName()));
        player.sendMessage(component("&7Mundo: &f" + mine.getRegion().worldName()));
        player.sendMessage(component("&7Región WorldGuard: &f" + mine.getWorldGuardRegionId()));
        player.sendMessage(component("&7Esquina 1: &f" + mine.getRegion().minX() + ", " + mine.getRegion().minY() + ", " + mine.getRegion().minZ()));
        player.sendMessage(component("&7Esquina 2: &f" + mine.getRegion().maxX() + ", " + mine.getRegion().maxY() + ", " + mine.getRegion().maxZ()));
        player.sendMessage(component("&7Bloques candidatos: &f" + mine.getCandidateBlocks().size()));
        player.sendMessage(component("&7Bloques activos: &f" + mine.getMineBlocks().size()));
        player.sendMessage(component("&7Reset: &f" + mine.getResetIntervalSeconds() + " segundos"));
        player.sendMessage(component("&7Materiales activos: &f" + (mine.getMaterials().isEmpty()
                ? "ninguno"
                : mine.getMaterials().stream()
                .map(material -> material.name() + " (" + String.format("%.2f", mine.getMaterialPercentage(material)) + "%)")
                .collect(Collectors.joining(", ")))));
        player.sendMessage(component("&7Materiales disponibles: &f" + mine.getAvailableMaterials().stream().map(Material::name).sorted().collect(Collectors.joining(", "))));
    }

    private void handleEdit(Player player, String[] args) {
        if (args.length < 2) {
            throw new IllegalArgumentException("Uso: /mbr edit <mina>");
        }

        Mine mine = requireMine(args[1]);
        mineEditMenu.open(player, mine);
    }

    private void handleDelete(Player player, String[] args) {
        if (args.length < 2) {
            throw new IllegalArgumentException("Uso: /mbr delete <mina>");
        }

        if (!mineManager.deleteMine(args[1])) {
            throw new IllegalArgumentException("No existe ninguna mina con ese nombre");
        }

        player.sendMessage(component("&aMina eliminada correctamente."));
    }

    private void handleReset(Player player, String[] args) {
        if (args.length < 2) {
            throw new IllegalArgumentException("Uso: /mbr reset <mina>");
        }

        Mine mine = requireMine(args[1]);
        int changed = mineManager.resetMine(mine);
        player.sendMessage(component("&aMina reseteada. Bloques actualizados: &e" + changed));
    }

    private void handleSetReset(Player player, String[] args) {
        if (args.length < 3) {
            throw new IllegalArgumentException("Uso: /mbr setreset <mina> <segundos>");
        }

        Mine mine = requireMine(args[1]);
        long seconds = parsePositiveLong(args[2], "El tiempo debe ser un número positivo");
        mineManager.updateReset(mine, seconds);
        player.sendMessage(component("&aTiempo de reset actualizado a &e" + seconds + "&a segundos."));
    }

    private void handleSetMaterials(Player player, String[] args) {
        if (args.length < 3) {
            throw new IllegalArgumentException("Uso: /mbr setmaterials <mina> <material1,material2,...>");
        }

        Mine mine = requireMine(args[1]);
        List<Material> materials = parseMaterials(args[2]);
        mineManager.updateMaterials(mine, materials);
        player.sendMessage(component("&aMateriales actualizados para &e" + mine.getName() + "&a con pesos iguales."));
    }

    private void handleSetDisplayName(Player player, String[] args) {
        if (args.length < 3) {
            throw new IllegalArgumentException("Uso: /mbr setdisplayname <mina> <nombre visible>");
        }

        Mine mine = requireMine(args[1]);
        String displayName = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).trim();
        mineManager.updateDisplayName(mine, displayName);
        player.sendMessage(component("&aNombre visible actualizado para &e" + mine.getName() + "&a: &f" + mine.getDisplayName()));
    }

    private void handleReload(Player player) {
        plugin.reloadPlugin();
        player.sendMessage(component("&aMineBlockReset recargado correctamente."));
    }

    private void handleBroadcast(Player player, String[] args) {
        if (args.length < 2 || (!args[1].equalsIgnoreCase("on") && !args[1].equalsIgnoreCase("off"))) {
            throw new IllegalArgumentException("Uso: /mbr broadcast <on|off>");
        }

        boolean enabled = args[1].equalsIgnoreCase("on");
        plugin.setMineResetBroadcastEnabled(enabled);
        player.sendMessage(component("&aBroadcast de reset " + (enabled ? "activado" : "desactivado") + "."));
    }

    private void handleDebug(Player player, String[] args) {
        if (args.length < 2 || (!args[1].equalsIgnoreCase("on") && !args[1].equalsIgnoreCase("off"))) {
            throw new IllegalArgumentException("Uso: /mbr debug <on|off>");
        }

        boolean enabled = args[1].equalsIgnoreCase("on");
        ((me.iamriven.mineblockreset.MineBlockResetPlugin) player.getServer().getPluginManager().getPlugin("MineBlockReset"))
                .setDebugEnabled(enabled);
        player.sendMessage(component("&aDebug " + (enabled ? "activado" : "desactivado") + ". Revisa la consola al intentar romper un bloque."));
    }

    private List<Material> parseMaterials(String input) {
        List<Material> materials = new ArrayList<>();
        for (String token : input.split(",")) {
            Material material = Material.matchMaterial(token.trim(), false);
            if (material == null || !material.isBlock() || material == Material.BEDROCK) {
                throw new IllegalArgumentException("Material inválido: " + token);
            }
            materials.add(material);
        }
        return materials;
    }

    private Mine requireMine(String name) {
        Optional<Mine> mine = mineManager.getMine(name);
        if (mine.isEmpty()) {
            throw new IllegalArgumentException("No existe ninguna mina con ese nombre");
        }
        return mine.get();
    }

    private long parsePositiveLong(String input, String error) {
        try {
            long value = Long.parseLong(input);
            if (value <= 0) {
                throw new IllegalArgumentException(error);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(error);
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(component("&bMineBlockReset &7- comandos"));
        player.sendMessage(component("&f/mbr create <nombre> <regionWG> <segundos> &7- Crea una mina usando una región de WorldGuard"));
        player.sendMessage(component("&f/mbr edit <mina> &7- Abre el menú para añadir materiales y ajustar su % de aparición"));
        player.sendMessage(component("&f/mbr list &7- Lista todas las minas"));
        player.sendMessage(component("&f/mbr info <mina> &7- Muestra la configuración de la mina"));
        player.sendMessage(component("&f/mbr reset <mina> &7- Fuerza el reseteo ahora"));
        player.sendMessage(component("&f/mbr setreset <mina> <segundos> &7- Cambia el intervalo de reset"));
        player.sendMessage(component("&f/mbr setdisplayname <mina> <nombre> &7- Cambia el nombre visible del broadcast"));
        player.sendMessage(component("&f/mbr setmaterials <mina> <m1,m2,...> &7- Cambia los bloques aleatorios"));
        player.sendMessage(component("&f/mbr reload &7- Recarga la configuración y las minas"));
        player.sendMessage(component("&f/mbr broadcast <on|off> &7- Activa o desactiva el aviso global de reset"));
        player.sendMessage(component("&f/mbr delete <mina> &7- Elimina una mina"));
        player.sendMessage(component("&f/mbr debug <on|off> &7- Registra en consola por qué se permite o bloquea una rotura"));
        player.sendMessage(component("&fPlaceholderAPI: &7%mineblockreset_current_time% &f| &7%mineblockreset_time_<mina>%"));
    }

    private String format(Location location) {
        return location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ();
    }

    private Component component(String message) {
        return LEGACY.deserialize(message);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(List.of("help", "create", "edit", "list", "info", "delete", "reset", "setreset", "setdisplayname", "setmaterials", "reload", "broadcast", "debug"), args[0]);
        }

        if (args.length == 2 && (args[0].equalsIgnoreCase("broadcast") || args[0].equalsIgnoreCase("debug"))) {
            return filter(List.of("on", "off"), args[1]);
        }

        if (args.length == 2 && Arrays.asList("info", "edit", "delete", "reset", "setreset", "setdisplayname", "setmaterials").contains(args[0].toLowerCase(Locale.ROOT))) {
            return filter(mineManager.getMines().stream().map(Mine::getName).toList(), args[1]);
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("setmaterials")) {
            return filter(Arrays.stream(Material.values())
                    .filter(Material::isBlock)
                    .filter(material -> material != Material.BEDROCK)
                    .map(Material::name)
                    .toList(), args[2]);
        }

        return Collections.emptyList();
    }

    private List<String> filter(List<String> source, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        return source.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .limit(30)
                .collect(Collectors.toList());
    }
}
