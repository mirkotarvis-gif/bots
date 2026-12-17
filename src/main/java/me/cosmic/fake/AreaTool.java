package me.cosmic.fake;

import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.*;

/** the war area and the civilian city: /pb war area ..., /cv area ..., and the Area Wand (scroll to resize) */
final class AreaTool implements Listener {
    static final String WAND = "§bArea Wand";
    final CosmicBots pl; final File file;
    Area war, city; boolean warOn = true; Location shelter, entrance; double shelterR = 4; String civKit;
    final Map<UUID, String> editing = new HashMap<>(); boolean dirty;

    AreaTool(CosmicBots pl) {
        this.pl = pl; file = new File(pl.getDataFolder(), "areas.yml"); load();
        Bukkit.getScheduler().runTaskTimer(pl, this::tick, 20L, 10L);
    }
    void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        war = Area.load(y.getConfigurationSection("war")); city = Area.load(y.getConfigurationSection("city")); warOn = y.getBoolean("war-on", true);
        shelter = Store.parse(y.getString("shelter", "")); entrance = Store.parse(y.getString("entrance", "")); shelterR = y.getDouble("shelter-radius", 4); civKit = y.getString("civ-kit");
    }
    void save() {
        YamlConfiguration y = new YamlConfiguration();
        if (war != null) war.save(y.createSection("war")); if (city != null) city.save(y.createSection("city"));
        y.set("war-on", warOn); if (shelter != null) y.set("shelter", Store.str(shelter)); if (entrance != null) y.set("entrance", Store.str(entrance)); y.set("shelter-radius", shelterR); y.set("civ-kit", civKit);
        try { y.save(file); } catch (Exception ignored) {}
    }
    Area get(String which) { return which.equals("city") ? city : war; }
    ItemStack wand() {
        ItemStack i = new ItemStack(Material.STICK); ItemMeta m = i.getItemMeta(); m.setDisplayName(WAND);
        m.setLore(List.of("§7scroll: bigger / smaller", "§7shift + scroll: 5x faster", "§7right-click: move the center here", "§7left-click: change the shape")); i.setItemMeta(m); return i;
    }
    boolean isWand(ItemStack i) { return i != null && i.getType() == Material.STICK && i.hasItemMeta() && i.getItemMeta().hasDisplayName() && WAND.equals(i.getItemMeta().getDisplayName()); }

    /** /pb war area ...  and  /cv area ...   (args = what comes after "area") */
    void cmd(CommandSender s, String which, String[] a) {
        String sub = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "info"; String nm = which.equals("city") ? "City" : "War";
        Area ar = get(which); Player p = s instanceof Player pp ? pp : null;
        switch (sub) {
            case "set", "create", "new" -> {
                if (p == null) { s.sendMessage("§cPlayers only"); return; }
                String shape = a.length > 1 && Area.SHAPES.contains(a[1].toLowerCase(Locale.ROOT)) ? a[1].toLowerCase(Locale.ROOT) : "square";
                int o = a.length > 1 && Area.SHAPES.contains(a[1].toLowerCase(Locale.ROOT)) ? 2 : 1; double size = 40, size2 = -1;
                try { if (a.length > o) size = Double.parseDouble(a[o]); if (a.length > o + 1) size2 = Double.parseDouble(a[o + 1]); } catch (NumberFormatException e) { s.sendMessage("§cSize is a number of blocks"); return; }
                Area n = new Area(); n.w = p.getWorld(); n.cx = p.getLocation().getX(); n.cz = p.getLocation().getZ(); n.y = p.getLocation().getY(); n.shape = shape; n.setSize(size);
                if (shape.equals("rect")) n.b = Math.max(2, Math.min(500, (size2 > 0 ? size2 : size * 0.6) / 2)); n.visible = true;
                if (which.equals("city")) city = n; else war = n; ar = n; save();
                s.sendMessage("§a" + nm + " area set here: §f" + n.describe() + "§7  (shown as a particle wall; /" + (which.equals("city") ? "cv" : "pb war") + " area wand to resize with a stick)");
            }
            case "wand", "stick" -> {
                if (p == null) { s.sendMessage("§cPlayers only"); return; }
                if (ar == null) { s.sendMessage("§cMake one first: area set <square|circle|rect> <size>"); return; }
                editing.put(p.getUniqueId(), which); p.getInventory().addItem(wand());
                s.sendMessage("§aWand ready for the §f" + nm + "§a area. §7Hold it: scroll = bigger/smaller, right-click = move center, left-click = shape.");
            }
            case "size" -> { if (ar == null) { s.sendMessage("§cNo " + nm + " area"); return; } try { ar.setSize(Double.parseDouble(a[1])); dirty = true; s.sendMessage("§a" + nm + " area: §f" + ar.describe()); } catch (Exception e) { s.sendMessage("§c/area size <blocks>"); } }
            case "grow", "shrink" -> { if (ar == null) { s.sendMessage("§cNo " + nm + " area"); return; } try { double d = a.length > 1 ? Double.parseDouble(a[1]) : 10; ar.resize(sub.equals("grow") ? d : -d); dirty = true; s.sendMessage("§a" + nm + " area: §f" + ar.describe()); } catch (Exception e) { s.sendMessage("§c/area " + sub + " <blocks>"); } }
            case "move" -> { if (ar == null || p == null) { s.sendMessage("§cNeed an area and a player"); return; } ar.w = p.getWorld(); ar.cx = p.getLocation().getX(); ar.cz = p.getLocation().getZ(); ar.y = p.getLocation().getY(); dirty = true; s.sendMessage("§a" + nm + " area moved to you"); }
            case "show", "hide" -> { if (ar == null) { s.sendMessage("§cNo " + nm + " area"); return; } ar.visible = sub.equals("show"); dirty = true; s.sendMessage("§a" + nm + " area is " + (ar.visible ? "shown" : "hidden")); }
            case "on", "off" -> { if (!which.equals("war")) return; warOn = sub.equals("on"); dirty = true; s.sendMessage("§aFighting " + (warOn ? "only happens inside the area" : "is no longer limited to the area")); }
            case "clear", "remove", "delete" -> { if (which.equals("city")) city = null; else war = null; dirty = true; s.sendMessage("§a" + nm + " area removed"); }
            default -> s.sendMessage(ar == null ? "§7No " + nm + " area. §e/" + (which.equals("city") ? "cv" : "pb war") + " area set <square|circle|rect> <size> [depth]" : "§e" + nm + " area: §f" + ar.describe() + "§7 at " + Math.round(ar.cx) + ", " + Math.round(ar.cz) + (which.equals("war") ? (warOn ? " (fights stay inside)" : " (limit off)") : "")
                    + "§7\n  set | size | grow | shrink | move | show | hide | wand | clear" + (which.equals("war") ? " | on | off" : ""));
        }
        if (dirty) { save(); dirty = false; }
        if (which.equals("city") && !sub.equals("info") && !sub.equals("show") && !sub.equals("hide")) pl.civ.scan(null);
    }

    // ------------------------------------------------------------ wand
    @EventHandler public void held(PlayerItemHeldEvent e) {
        Player p = e.getPlayer(); if (!isWand(p.getInventory().getItem(e.getPreviousSlot()))) return;
        e.setCancelled(true);
        Area a = get(editing.getOrDefault(p.getUniqueId(), "war")); if (a == null) return;
        int d = (e.getNewSlot() - e.getPreviousSlot() + 9) % 9; int dir = d <= 4 ? -1 : 1;
        a.resize(dir * (p.isSneaking() ? 10 : 2)); dirty = true; p.sendActionBar("§b" + a.describe());
    }
    @EventHandler public void use(PlayerInteractEvent e) {
        Player p = e.getPlayer(); if (e.getHand() != EquipmentSlot.HAND || !isWand(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        String which = editing.getOrDefault(p.getUniqueId(), "war"); Area a = get(which); if (a == null) return;
        Action ac = e.getAction();
        if (ac == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null) { a.w = e.getClickedBlock().getWorld(); a.cx = e.getClickedBlock().getX() + 0.5; a.cz = e.getClickedBlock().getZ() + 0.5; a.y = e.getClickedBlock().getY() + 1; }
        else if (ac == Action.RIGHT_CLICK_AIR) { a.w = p.getWorld(); a.cx = p.getLocation().getX(); a.cz = p.getLocation().getZ(); a.y = p.getLocation().getY(); }
        else if (ac == Action.LEFT_CLICK_AIR || ac == Action.LEFT_CLICK_BLOCK) a.cycleShape();
        dirty = true; p.sendActionBar("§b" + a.describe());
    }
    void tick() {
        if (dirty) { save(); dirty = false; }
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (pl.isBot(p)) continue;
            String hold = isWand(p.getInventory().getItemInMainHand()) ? editing.getOrDefault(p.getUniqueId(), "war") : null;
            if (war != null && (war.visible || "war".equals(hold))) war.draw(p, Particle.END_ROD);
            if (city != null && (city.visible || "city".equals(hold))) city.draw(p, Particle.HAPPY_VILLAGER);
        }
    }
}
