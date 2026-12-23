package ru.reallyworld.clone;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public final class ReallyWorldClone extends JavaPlugin implements Listener {
    private final Map<UUID, Location> pos1 = new HashMap<>(), pos2 = new HashMap<>();
    private final Map<UUID, String> rankCache = new HashMap<>();
    private final Set<String> ranks = Set.of("GOD","DRAGON","IMPERATOR","MAGISTER","WARRIOR","AVENGER","TITAN","PLAYER");

    @Override public void onEnable() {
        saveDefaultConfig();
        for (String name : List.of("grant","rank","setwarp","warp","delwarp","warps","region")) {
            Objects.requireNonNull(getCommand(name)).setExecutor(this::command);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("ReallyWorldClone enabled.");
    }

    private String rank(UUID id) {
        return getConfig().getString("ranks." + id, "PLAYER").toUpperCase(Locale.ROOT);
    }
    private boolean admin(CommandSender s) {
        return s.hasPermission("reallyworld.admin") ||
            (s instanceof Player p && p.getName().equalsIgnoreCase("LITVIN01"));
    }
    private boolean allowedWarp(Player p) { return rank(p.getUniqueId()).equals("GOD") || rank(p.getUniqueId()).equals("DRAGON"); }
    private int warpLimit(Player p) { return rank(p.getUniqueId()).equals("DRAGON") ? 3 : Integer.MAX_VALUE; }

    private boolean command(CommandSender sender, Command cmd, String label, String[] a) {
        String c = cmd.getName().toLowerCase(Locale.ROOT);
        if (c.equals("rank")) {
            if (sender instanceof Player p) p.sendMessage("§eВаш ранг: §f" + rank(p.getUniqueId()));
            return true;
        }
        if (c.equals("grant")) {
            if (!admin(sender)) return deny(sender);
            if (a.length != 2 || !ranks.contains(a[1].toUpperCase(Locale.ROOT))) {
                sender.sendMessage("§cИспользование: /grant <игрок> <ранг>"); return true;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(a[0]);
            getConfig().set("ranks." + target.getUniqueId(), a[1].toUpperCase(Locale.ROOT));
            saveConfig();
            sender.sendMessage("§aИгроку " + a[0] + " выдан ранг " + a[1].toUpperCase(Locale.ROOT) + " навсегда.");
            if (target.isOnline()) target.getPlayer().sendMessage("§aВам выдан ранг §e" + a[1].toUpperCase(Locale.ROOT));
            return true;
        }
        if (c.equals("setwarp")) {
            if (!(sender instanceof Player p)) return true;
            if (!allowedWarp(p)) { p.sendMessage("§cСоздавать варпы могут только DRAGON (3 варпа) и GOD (без лимита)."); return true; }
            if (a.length != 1) { p.sendMessage("§cИспользование: /setwarp <название>"); return true; }
            String key = a[0].toLowerCase(Locale.ROOT);
            if (!admin(p) && !getConfig().contains("warps." + key) &&
                getConfig().getConfigurationSection("warps") != null &&
                getConfig().getConfigurationSection("warps").getKeys(false).stream().filter(k -> getConfig().getString("warps."+k+".owner","").equals(p.getUniqueId().toString())).count() >= warpLimit(p)) {
                p.sendMessage("§cДостигнут лимит варпов."); return true;
            }
            String base = "warps." + key;
            getConfig().set(base + ".world", p.getWorld().getName());
            getConfig().set(base + ".x", p.getLocation().getX());
            getConfig().set(base + ".y", p.getLocation().getY());
            getConfig().set(base + ".z", p.getLocation().getZ());
            getConfig().set(base + ".yaw", p.getLocation().getYaw());
            getConfig().set(base + ".pitch", p.getLocation().getPitch());
            getConfig().set(base + ".owner", p.getUniqueId().toString());
            saveConfig(); p.sendMessage("§aВарп " + key + " создан."); return true;
        }
        if (c.equals("warp")) {
            if (!(sender instanceof Player p) || a.length != 1) return true;
            String b = "warps." + a[0].toLowerCase(Locale.ROOT);
            World w = Bukkit.getWorld(getConfig().getString(b+".world", ""));
            if (w == null || !getConfig().contains(b+".x")) { p.sendMessage("§cВарп не найден."); return true; }
            p.teleport(new Location(w, getConfig().getDouble(b+".x"), getConfig().getDouble(b+".y"), getConfig().getDouble(b+".z"), (float)getConfig().getDouble(b+".yaw"), (float)getConfig().getDouble(b+".pitch")));
            return true;
        }
        if (c.equals("warps")) {
            var sec = getConfig().getConfigurationSection("warps");
            sender.sendMessage("§eВарпы: §f" + (sec == null ? "нет" : String.join(", ", sec.getKeys(false))));
            return true;
        }
        if (c.equals("delwarp")) {
            if (a.length != 1) return true;
            String b = "warps." + a[0].toLowerCase(Locale.ROOT);
            if (!admin(sender) && sender instanceof Player p && !p.getUniqueId().toString().equals(getConfig().getString(b+".owner"))) return deny(sender);
            getConfig().set(b, null); saveConfig(); sender.sendMessage("§aВарп удалён."); return true;
        }
        if (c.equals("region")) return regionCommand(sender, a);
        return false;
    }

    private boolean regionCommand(CommandSender s, String[] a) {
        if (!(s instanceof Player p) || a.length == 0) return true;
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("wand")) {
            ItemStack item = new ItemStack(Material.GOLDEN_SHOVEL);
            var meta = item.getItemMeta(); meta.setDisplayName("§6Лопата регионов"); meta.setLore(List.of("§7ЛКМ: первая точка", "§7ПКМ: вторая точка")); item.setItemMeta(meta);
            p.getInventory().addItem(item); p.sendMessage("§aЛопата выдана."); return true;
        }
        if (sub.equals("create") && a.length == 2) {
            Location x = pos1.get(p.getUniqueId()), y = pos2.get(p.getUniqueId());
            if (x == null || y == null || !x.getWorld().equals(y.getWorld())) { p.sendMessage("§cСначала выделите две точки: /region wand"); return true; }
            String b = "regions." + a[1].toLowerCase(Locale.ROOT);
            if (getConfig().contains(b)) { p.sendMessage("§cРегион с таким именем уже существует."); return true; }
            getConfig().set(b+".world", x.getWorld().getName());
            getConfig().set(b+".x1", Math.min(x.getBlockX(), y.getBlockX())); getConfig().set(b+".x2", Math.max(x.getBlockX(), y.getBlockX()));
            getConfig().set(b+".y1", Math.min(x.getBlockY(), y.getBlockY())); getConfig().set(b+".y2", Math.max(x.getBlockY(), y.getBlockY()));
            getConfig().set(b+".z1", Math.min(x.getBlockZ(), y.getBlockZ())); getConfig().set(b+".z2", Math.max(x.getBlockZ(), y.getBlockZ()));
            getConfig().set(b+".owner", p.getUniqueId().toString()); getConfig().set(b+".members", List.of()); saveConfig();
            p.sendMessage("§aРегион создан и защищён от чужого строительства и взрывов."); return true;
        }
        if (sub.equals("delete") && a.length == 2) {
            String b="regions."+a[1].toLowerCase(Locale.ROOT);
            if (!admin(p) && !p.getUniqueId().toString().equals(getConfig().getString(b+".owner"))) return deny(p);
            getConfig().set(b,null); saveConfig(); p.sendMessage("§aРегион удалён."); return true;
        }
        if (sub.equals("list")) {
            var sec=getConfig().getConfigurationSection("regions"); p.sendMessage("§eРегионы: §f"+(sec==null?"нет":String.join(", ",sec.getKeys(false)))); return true;
        }
        if (sub.equals("info") && a.length==2) {
            String b="regions."+a[1].toLowerCase(Locale.ROOT);
            p.sendMessage(getConfig().contains(b) ? "§eРегион §f"+a[1]+" §eвладелец: §f"+getConfig().getString(b+".owner") : "§cРегион не найден."); return true;
        }
        p.sendMessage("§e/region wand, create <имя>, delete <имя>, info <имя>, list"); return true;
    }

    @EventHandler public void onInteract(PlayerInteractEvent e) {
        ItemStack it=e.getItem(); if (it==null || it.getType()!=Material.GOLDEN_SHOVEL || !it.hasItemMeta() || !"§6Лопата регионов".equals(it.getItemMeta().getDisplayName())) return;
        if (e.getClickedBlock()==null) return;
        e.setCancelled(true);
        if (e.getAction()==org.bukkit.event.block.Action.LEFT_CLICK_BLOCK) { pos1.put(e.getPlayer().getUniqueId(), e.getClickedBlock().getLocation()); e.getPlayer().sendMessage("§aТочка 1 выбрана."); }
        if (e.getAction()==org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) { pos2.put(e.getPlayer().getUniqueId(), e.getClickedBlock().getLocation()); e.getPlayer().sendMessage("§aТочка 2 выбрана."); }
    }

    private boolean inRegion(Location l) {
        var sec=getConfig().getConfigurationSection("regions"); if(sec==null) return false;
        for(String k:sec.getKeys(false)) {
            String b="regions."+k;
            if (!Objects.equals(l.getWorld().getName(),getConfig().getString(b+".world"))) continue;
            if(l.getBlockX()>=getConfig().getInt(b+".x1") && l.getBlockX()<=getConfig().getInt(b+".x2") &&
               l.getBlockY()>=getConfig().getInt(b+".y1") && l.getBlockY()<=getConfig().getInt(b+".y2") &&
               l.getBlockZ()>=getConfig().getInt(b+".z1") && l.getBlockZ()<=getConfig().getInt(b+".z2")) return true;
        }
        return false;
    }
    private boolean canBuild(Player p, Location l) {
        if(admin(p) || p.hasPermission("reallyworld.region.bypass")) return true;
        var sec=getConfig().getConfigurationSection("regions"); if(sec==null) return true;
        for(String k:sec.getKeys(false)) {
            String b="regions."+k;
            if(!Objects.equals(l.getWorld().getName(),getConfig().getString(b+".world"))) continue;
            if(l.getBlockX()<getConfig().getInt(b+".x1") || l.getBlockX()>getConfig().getInt(b+".x2") ||
               l.getBlockY()<getConfig().getInt(b+".y1") || l.getBlockY()>getConfig().getInt(b+".y2") ||
               l.getBlockZ()<getConfig().getInt(b+".z1") || l.getBlockZ()>getConfig().getInt(b+".z2")) continue;
            if(p.getUniqueId().toString().equals(getConfig().getString(b+".owner")) ||
               getConfig().getStringList(b+".members").contains(p.getUniqueId().toString())) return true;
            return false;
        }
        return true;
    }
    @EventHandler public void onBreak(BlockBreakEvent e) { if(!canBuild(e.getPlayer(),e.getBlock().getLocation())) {e.setCancelled(true);e.getPlayer().sendMessage("§cЭто чужой регион.");} }
    @EventHandler public void onPlace(BlockPlaceEvent e) { if(!canBuild(e.getPlayer(),e.getBlock().getLocation())) {e.setCancelled(true);e.getPlayer().sendMessage("§cЭто чужой регион.");} }
    @EventHandler public void onExplode(EntityExplodeEvent e) { if(inRegion(e.getLocation())) e.blockList().clear(); else e.blockList().removeIf(this::inRegion); }
    @EventHandler public void onPiston(BlockPistonExtendEvent e) { if(e.getBlocks().stream().anyMatch(b->inRegion(b.getLocation()))) e.setCancelled(true); }
    @EventHandler public void onPiston(BlockPistonRetractEvent e) { if(e.getBlocks().stream().anyMatch(b->inRegion(b.getLocation()))) e.setCancelled(true); }
    private boolean deny(CommandSender s) { s.sendMessage("§cНедостаточно прав."); return true; }
}
