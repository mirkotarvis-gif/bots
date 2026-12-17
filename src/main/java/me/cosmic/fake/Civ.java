package me.cosmic.fake;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Door;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.*;

/** /cv : civilians. Fake players that just live in a city area: wander the streets, walk into houses through doors,
 *  sometimes stop and look at you. They never break blocks and never fight until you gear them up. */
final class Civ implements CommandExecutor, TabCompleter {
    static final String G = "§a", R = "§c", Y = "§e", W = "§f", D = "§7";
    final CosmicBots pl; final Store st; final Random rnd = new Random();
    boolean retreat; final List<Location> doors = new ArrayList<>(); final Set<Block> closing = new HashSet<>(); org.bukkit.scheduler.BukkitTask scanTask;
    Civ(CosmicBots pl) { this.pl = pl; this.st = pl.store; }

    // ================================================================ commands
    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!pl.allowed(s)) { s.sendMessage(R + "You can't use bot commands."); return true; }
        AreaTool at = pl.areas;
        try {
            String sub = a.length > 0 ? a[0].toLowerCase(Locale.ROOT) : "help";
            switch (sub) {
                case "spawn", "add" -> spawn(s, a.length > 1 ? Integer.parseInt(a[1]) : 10, a.length > 2 ? a[2] : null);
                case "remove", "kill" -> {
                    int n = a.length > 1 && !a[1].equalsIgnoreCase("all") ? Integer.parseInt(a[1]) : Integer.MAX_VALUE, k = 0;
                    for (Bot b : new ArrayList<>(pl.bots.values())) if (b.civ && k < n) { pl.remove(b, "Removed"); k++; }
                    s.sendMessage(G + "Removed " + k + " civilians");
                }
                case "area", "city" -> at.cmd(s, "city", Arrays.copyOfRange(a, 1, a.length));
                case "shelter", "bunker" -> shelter(s, a);
                case "retreat", "hide", "bunkerdown" -> { retreat = true; s.sendMessage(G + "Civilians are heading to the shelter" + (at.shelter == null ? R + " (no shelter set: /cv shelter set)" : "")); }
                case "release", "out", "return", "resume" -> { retreat = false; s.sendMessage(G + "Civilians are coming back out"); }
                case "gear", "gearup" -> gearUp(s, a.length > (sub.equals("gear") ? 2 : 1) ? a[sub.equals("gear") ? 2 : 1] : null);
                case "kit" -> {
                    if (a.length < 2 || a[1].equalsIgnoreCase("none")) { at.civKit = null; at.save(); s.sendMessage(G + "New civilians get no kit"); return true; }
                    if (!st.kits.containsKey(a[1].toLowerCase(Locale.ROOT))) { s.sendMessage(R + "No kit " + a[1]); return true; }
                    at.civKit = a[1].toLowerCase(Locale.ROOT); at.save(); s.sendMessage(G + "New civilians carry kit " + W + at.civKit + G + " (in their bag, not worn)");
                }
                case "scan" -> scan(s);
                case "info", "list" -> {
                    int n = 0, in = 0; for (Bot b : pl.bots.values()) if (b.civ) { n++; if (b.cs >= 11) in++; }
                    s.sendMessage(Y + "Civilians: " + W + n + D + "  sheltered: " + in + "  mode: " + (retreat ? "retreat" : "normal") + "  doors found: " + doors.size());
                    s.sendMessage(D + "City: " + (at.city == null ? "not set" : at.city.describe()) + "  Shelter: " + (at.shelter == null ? "not set" : "set") + "  Entrance: " + (at.entrance == null ? "none" : "set"));
                }
                default -> {
                    s.sendMessage(Y + "/cv area set <square|circle|rect> <size>" + D + " the city (also: size, grow, shrink, move, show, hide, wand, clear)");
                    s.sendMessage(Y + "/cv spawn <n> [kit]" + D + "  |  " + Y + "remove [n|all]" + D + "  |  " + Y + "kit <name>" + D + "  |  " + Y + "scan" + D + " (find doors)");
                    s.sendMessage(Y + "/cv shelter set|entrance|radius <r>|clear" + D + "  |  " + Y + "retreat" + D + "  |  " + Y + "release");
                    s.sendMessage(Y + "/cv gear up [team]" + D + " they put their armor on and can fight");
                }
            }
        } catch (NumberFormatException e) { s.sendMessage(R + "That needs a number"); }
        catch (ArrayIndexOutOfBoundsException e) { s.sendMessage(R + "Missing arguments. /cv for help"); }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("spawn", "remove", "area", "shelter", "retreat", "release", "gear", "kit", "scan", "info"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("area")) out.addAll(List.of("set", "size", "grow", "shrink", "move", "show", "hide", "wand", "clear"));
        else if (a.length == 3 && a[0].equalsIgnoreCase("area") && a[1].equalsIgnoreCase("set")) out.addAll(Area.SHAPES);
        else if (a.length == 2 && a[0].equalsIgnoreCase("shelter")) out.addAll(List.of("set", "entrance", "radius", "clear"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("gear")) out.add("up");
        else if (a.length == 3 && a[0].equalsIgnoreCase("gear")) out.addAll(st.factions.keySet());
        else if ((a.length == 3 && a[0].equalsIgnoreCase("spawn")) || (a.length == 2 && a[0].equalsIgnoreCase("kit"))) out.addAll(st.kits.keySet());
        String last = a[a.length - 1].toLowerCase(Locale.ROOT); out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last)); return out;
    }
    void shelter(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage(R + "Players only"); return; }
        AreaTool at = pl.areas; String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "info";
        Location here = p.getLocation(); here.setX(here.getBlockX() + 0.5); here.setZ(here.getBlockZ() + 0.5);
        switch (sub) {
            case "set" -> { at.shelter = here; s.sendMessage(G + "Shelter set where you stand (the bunker, inside)." + D + " Optional: stand at the top of the ladder and /cv shelter entrance"); }
            case "entrance", "ladder", "hatch" -> { at.entrance = here; s.sendMessage(G + "Entrance set. Retreating civilians walk here, then climb down the shaft to the shelter."); }
            case "radius" -> { at.shelterR = Math.max(1, Double.parseDouble(a[2])); s.sendMessage(G + "Shelter radius " + at.shelterR); }
            case "clear" -> { at.shelter = null; at.entrance = null; s.sendMessage(G + "Shelter cleared"); }
            default -> { s.sendMessage(Y + "/cv shelter set" + D + " (inside the bunker)  |  " + Y + "entrance" + D + " (top of the ladder)  |  " + Y + "radius <r>" + D + "  |  " + Y + "clear"); return; }
        }
        at.save();
    }

    // ================================================================ spawning and gearing
    void spawn(CommandSender s, int n, String kitName) {
        AreaTool at = pl.areas; Area city = at.city;
        if (city == null) { s.sendMessage(R + "Set the city first: stand in the middle and /cv area set square 80"); return; }
        n = Math.max(1, Math.min((int) st.d("max-mass-spawn"), n));
        String kn = kitName != null ? kitName.toLowerCase(Locale.ROOT) : at.civKit; ItemStack[] k = kn == null ? null : st.kits.get(kn);
        if (kn != null && k == null) s.sendMessage(R + "No kit " + kn + D + " (spawning without)");
        int burst = Math.max(1, st.i("spawn-burst"));
        for (int i = 0; i < n; i++) {
            Location at0 = randomSpot(city); if (at0 == null) at0 = new Location(city.w, city.cx, city.y, city.cz);
            final Location spot = at0;
            Bukkit.getScheduler().runTaskLater(pl, () -> pl.spawn(pl.randomName(), spot, GameMode.SURVIVAL, null, b -> {
                if (b == null) return; b.civ = true; b.cs = 0; b.home = spot;
                if (k != null) { pl.pvp.giveKit(b.p, k); stripArmor(b.p); }
            }), i / burst);
        }
        if (doors.isEmpty() && scanTask == null) scan(null);
        s.sendMessage(G + "Spawning " + n + " civilians in the city" + (kn != null ? " with kit " + W + kn + G + " (armor stays in their bag)" : ""));
    }
    void stripArmor(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] ar = inv.getArmorContents(); for (ItemStack i : ar) if (i != null && !i.getType().isAir()) inv.addItem(i);
        inv.setArmorContents(new ItemStack[4]);
    }
    void gearUp(CommandSender s, String team) {
        Store.Faction f = team == null ? null : pl.teams.ensure(s, team); if (team != null && f == null) return;
        int n = 0;
        for (Bot b : pl.bots.values()) if (b.civ) {
            equipBest(b.p); b.civ = false; b.cs = 0; b.cGoal = null; b.mode = null; b.modeSpot = null; b.home = b.p.getLocation();
            if (f != null) pl.teams.assign(f, b.name); n++;
        }
        if (f != null) st.saveFactions();
        s.sendMessage(G + n + " civilians put their armor on and are fighters now" + (f != null ? G + " (team " + f.name + ")" : ""));
    }
    static int rank(Material m) {
        String n = m.name();
        if (n.startsWith("NETHERITE_")) return 6; if (n.startsWith("DIAMOND_")) return 5; if (n.startsWith("IRON_")) return 4; if (n.startsWith("CHAINMAIL_")) return 3;
        if (n.startsWith("GOLDEN_")) return 2; if (n.startsWith("LEATHER_") || n.equals("TURTLE_HELMET")) return 1; return 0;
    }
    void equipBest(Player p) {
        PlayerInventory inv = p.getInventory(); String[] parts = {"_HELMET", "_CHESTPLATE", "_LEGGINGS", "_BOOTS"};
        for (int part = 0; part < 4; part++) {
            int best = -1, br = 0;
            for (int i = 0; i < 36; i++) { ItemStack it = inv.getItem(i); if (it == null || !it.getType().name().endsWith(parts[part])) continue; int r = rank(it.getType()); if (r > br) { br = r; best = i; } }
            if (best < 0) continue; ItemStack it = inv.getItem(best); inv.setItem(best, null);
            switch (part) { case 0 -> inv.setHelmet(it); case 1 -> inv.setChestplate(it); case 2 -> inv.setLeggings(it); default -> inv.setBoots(it); }
        }
    }

    // ================================================================ door scan (spread over many ticks so nothing lags)
    void scan(CommandSender s) {
        Area c = pl.areas.city; if (c == null) { if (s != null) s.sendMessage(R + "No city area"); return; }
        if (scanTask != null) scanTask.cancel(); doors.clear();
        final World w = c.w; final int minX = (int) Math.floor(c.cx - c.a), maxX = (int) Math.ceil(c.cx + c.a), minZ = (int) Math.floor(c.cz - c.b), maxZ = (int) Math.ceil(c.cz + c.b);
        final int[] cur = {minX, minZ};
        scanTask = Bukkit.getScheduler().runTaskTimer(pl, () -> {
            int n = 0;
            while (n < 400 && cur[0] <= maxX) {
                int x = cur[0], z = cur[1];
                if (c.contains(x + 0.5, z + 0.5) && w.isChunkLoaded(x >> 4, z >> 4)) {
                    int top = w.getHighestBlockYAt(x, z);
                    for (int y = top; y >= Math.max(w.getMinHeight(), top - 24); y--) { Block b = w.getBlockAt(x, y, z); if (b.getType() != Material.IRON_DOOR && Tag.DOORS.isTagged(b.getType()) && b.getBlockData() instanceof Door d && d.getHalf() == Bisected.Half.BOTTOM) doors.add(b.getLocation()); }
                }
                n++; cur[1]++; if (cur[1] > maxZ) { cur[1] = minZ; cur[0]++; }
            }
            if (cur[0] > maxX) { scanTask.cancel(); scanTask = null; pl.getLogger().info("Civilians: found " + doors.size() + " doors"); }
        }, 1L, 1L);
        if (s != null) s.sendMessage(G + "Looking for doors in the city (a few seconds)...");
    }

    // ================================================================ helpers
    static float wrap(float a) { while (a > 180) a -= 360; while (a < -180) a += 360; return a; }
    static boolean bad(Material m) { return m == Material.CACTUS || m == Material.MAGMA_BLOCK || m == Material.CAMPFIRE || m == Material.SOUL_CAMPFIRE || m == Material.FIRE || m == Material.SWEET_BERRY_BUSH; }
    /** a spot a person can stand on near refY, or null */
    Location standable(World w, double x, double z, int refY, int range) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z); if (!w.isChunkLoaded(ix >> 4, iz >> 4)) return null;
        for (int y = refY + range; y >= refY - range - 1; y--) {
            Block feet = w.getBlockAt(ix, y, iz), head = feet.getRelative(0, 1, 0), below = feet.getRelative(0, -1, 0);
            if (feet.isPassable() && !feet.isLiquid() && head.isPassable() && !head.isLiquid() && below.getType().isSolid() && !bad(below.getType()) && !bad(feet.getType())) return new Location(w, ix + 0.5, y, iz + 0.5);
        }
        return null;
    }
    Location randomSpot(Area c) {
        for (int i = 0; i < 25; i++) {
            double x = c.cx + (rnd.nextDouble() * 2 - 1) * c.a, z = c.cz + (rnd.nextDouble() * 2 - 1) * c.b; if (!c.contains(x, z)) continue;
            Location g = standable(c.w, x, z, (int) c.y, 6); if (g != null) return g; }
        return null;
    }
    static boolean doorish(Block b) { Material m = b.getType(); return m != Material.IRON_DOOR && m != Material.IRON_TRAPDOOR && (Tag.DOORS.isTagged(m) || Tag.FENCE_GATES.isTagged(m)); }
    void setOpen(Block b, boolean open) {
        BlockData bd = b.getBlockData();
        if (bd instanceof Door d) { Block low = d.getHalf() == Bisected.Half.TOP ? b.getRelative(0, -1, 0) : b; for (Block x : new Block[]{low, low.getRelative(0, 1, 0)}) if (x.getBlockData() instanceof Door dd) { dd.setOpen(open); x.setBlockData(dd, false); } }
        else if (bd instanceof Openable o) { o.setOpen(open); b.setBlockData(bd, false); }
        else return;
        b.getWorld().playSound(b.getLocation(), open ? Sound.BLOCK_WOODEN_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.6f, 1f);
    }
    void openDoor(Block b) {
        if (!(b.getBlockData() instanceof Openable o) || o.isOpen()) return;
        final Block key = b.getBlockData() instanceof Door d && d.getHalf() == Bisected.Half.TOP ? b.getRelative(0, -1, 0) : b;
        setOpen(b, true); if (!closing.add(key)) return;
        Bukkit.getScheduler().runTaskLater(pl, () -> closeLater(key), 80L);
    }
    void closeLater(Block key) {
        Location c = key.getLocation().add(0.5, 0.5, 0.5);
        for (Player p : key.getWorld().getPlayers()) if (p.getLocation().distanceSquared(c) < 2.5 * 2.5) { Bukkit.getScheduler().runTaskLater(pl, () -> closeLater(key), 20L); return; }
        closing.remove(key); if (key.getBlockData() instanceof Openable) setOpen(key, false);
    }
    double hd(Location a, Location b) { double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ(); return Math.sqrt(dx * dx + dz * dz); }

    /** walk toward goal. 0 = still walking, 1 = arrived, 2 = stuck / no way */
    int go(Bot b, Location goal, long now, float speed) {
        Player p = b.p; Location l = p.getLocation(); if (goal.getWorld() != l.getWorld()) return 2;
        double dx = goal.getX() - l.getX(), dz = goal.getZ() - l.getZ(), d = Math.sqrt(dx * dx + dz * dz);
        if (d < 0.9 && Math.abs(goal.getY() - l.getY()) < 2.5) return 1;
        if (now - b.cChk >= 20) { if (b.cLast != null && b.cLast.getWorld() == l.getWorld() && b.cLast.distanceSquared(l) < 0.25) b.cStuck++; else b.cStuck = 0; b.cLast = l.clone(); b.cChk = now; }
        if (b.cStuck >= 3) { b.cStuck = 0; return 2; }
        float want = (float) Math.toDegrees(Math.atan2(-dx, dz)), cy = l.getYaw(), diff = wrap(want - cy), step = Math.max(-35, Math.min(35, diff));
        Nms.rotate(b.nms, cy + step, 0f);
        if (Math.abs(diff) > 80) { b.forward = 0.15f; return 0; }
        b.forward = speed;
        double yr = Math.toRadians(cy + step), fx = -Math.sin(yr), fz = Math.cos(yr);
        Block feet = l.clone().add(fx * 0.9, 0, fz * 0.9).getBlock(), head = feet.getRelative(0, 1, 0), below = feet.getRelative(0, -1, 0);
        if (doorish(feet)) openDoor(feet); if (doorish(head)) openDoor(head);
        if (feet.isLiquid() || below.isLiquid()) return 2;
        if (!feet.isPassable()) {
            if (feet.getRelative(0, 1, 0).isPassable() && feet.getRelative(0, 2, 0).isPassable() && l.clone().add(0, 2, 0).getBlock().isPassable()) { if (Nms.onGround(b.nms)) b.jump = true; }
            else return 2;
        } else if (below.isPassable() && below.getRelative(0, -1, 0).isPassable() && below.getRelative(0, -2, 0).isPassable() && goal.getY() > l.getY() - 2.5) return 2;
        return 0;
    }
    void face(Bot b, Location target, float maxStep) {
        Location e = b.p.getEyeLocation(); double dx = target.getX() - e.getX(), dy = target.getY() - e.getY(), dz = target.getZ() - e.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        float cy = e.getYaw(), cp = e.getPitch(); Nms.rotate(b.nms, cy + Math.max(-maxStep, Math.min(maxStep, wrap(yaw - cy))), cp + Math.max(-maxStep, Math.min(maxStep, pitch - cp)));
    }
    Location teleportSafe(Bot b, Location to) { Location t = to.clone(); t.setYaw(b.p.getLocation().getYaw()); t.setPitch(0); b.p.teleport(t); b.cLast = null; b.cStuck = 0; return t; }

    // ================================================================ the civilian brain (state in Bot.cs)
    // 0 wander  1 stand and look around  2 walk to a door  3 through the door  4 inside a house  5 leave the house
    // 10 walk to the shelter  11 climb down  12 in the shelter  13 climb up / come back  14 looking at a player
    void tick(Bot b, long now) {
        b.forward = 0; b.strafe = 0; b.jump = false;
        AreaTool at = pl.areas; Area city = at.city; Player p = b.p;
        if (retreat && at.shelter != null && b.cs < 10) { b.cs = 10; b.cGoal = null; b.cFail = 0; }
        if (!retreat) { if (b.cs == 10) { b.cs = 0; b.cGoal = null; } else if (b.cs == 11 || b.cs == 12) { b.cs = 13; b.cGoal = null; } }
        float speed = (float) Math.max(0.2, Math.min(1.0, st.d("civ-speed")));
        // sometimes stop and look at a player who is close
        if ((b.cs == 0 || b.cs == 1 || b.cs == 4) && now - b.cNext >= 20) {
            b.cNext = now + (b.name.hashCode() & 7);
            if (rnd.nextDouble() * 100 < st.d("civ-look-chance")) {
                Player near = null; double nd = 100; for (Player o : p.getWorld().getPlayers()) { if (o == p || pl.isBot(o)) continue; double d = o.getLocation().distanceSquared(p.getLocation()); if (d < nd && d < 10 * 10) { nd = d; near = o; } }
                if (near != null) { b.cPrev = b.cs; b.cs = 14; b.cTgt = near.getUniqueId(); b.cUntil = now + 60 + rnd.nextInt(100); return; }
            }
        }
        switch (b.cs) {
            case 14 -> {
                Player t = b.cTgt == null ? null : Bukkit.getPlayer(b.cTgt);
                if (t == null || !t.isOnline() || now > b.cUntil || t.getWorld() != p.getWorld() || t.getLocation().distanceSquared(p.getLocation()) > 14 * 14) { b.cs = b.cPrev == 4 ? 4 : 0; b.cGoal = null; return; }
                face(b, t.getEyeLocation(), 22f);
            }
            case 1 -> {
                if (now > b.cUntil) { b.cs = 0; return; }
                if (now % 50 == (b.name.hashCode() & 31)) Nms.rotate(b.nms, p.getLocation().getYaw() + (rnd.nextFloat() - 0.5f) * 90f, rnd.nextFloat() * 20f - 8f);
            }
            case 2 -> {   // to the outside of a door
                if (b.cA == null) { b.cs = 0; return; }
                int r = go(b, b.cA, now, speed); if (r == 2) { b.cs = 0; b.cGoal = null; } else if (r == 1) { b.cs = 3; b.cGoal = b.cB; }
            }
            case 3 -> {   // through the door (go() opens it)
                if (b.cB == null) { b.cs = 0; return; }
                int r = go(b, b.cB, now, speed * 0.8f); if (r == 2) { b.cs = 0; b.cGoal = null; } else if (r == 1) { b.cs = 4; b.cUntil = now + 120 + rnd.nextInt(400); b.cGoal = null; }
            }
            case 4 -> {   // inside: wander a little
                if (now > b.cUntil) { b.cs = 5; b.cGoal = null; return; }
                if (b.cGoal == null) { Location g = standable(p.getWorld(), b.cB.getX() + (rnd.nextDouble() * 2 - 1) * 3.5, b.cB.getZ() + (rnd.nextDouble() * 2 - 1) * 3.5, (int) b.cB.getY(), 1); if (g == null || rnd.nextInt(3) == 0) { b.cs = 4; b.cGoal = null; b.cNext = now; return; } b.cGoal = g; }
                int r = go(b, b.cGoal, now, speed * 0.6f); if (r != 0) b.cGoal = null;
            }
            case 5 -> {
                if (b.cA == null) { b.cs = 0; return; }
                int r = go(b, b.cA, now, speed * 0.8f); if (r != 0) { b.cs = 0; b.cGoal = null; }
            }
            case 10 -> {
                Location target = at.entrance != null ? at.entrance : at.shelter; if (target == null) { b.cs = 0; return; }
                int r = go(b, target, now, 1.0f);
                if (r == 2) b.cFail++;
                if (r == 1 || b.cFail >= 2 || target.getWorld() != p.getWorld()) {
                    b.cFail = 0;
                    if (at.entrance != null && at.shelter != null && at.entrance.getY() - at.shelter.getY() > 2) { teleportSafe(b, new Location(at.entrance.getWorld(), at.entrance.getX(), at.entrance.getY(), at.entrance.getZ())); b.cs = 11; }
                    else { teleportSafe(b, at.shelter); b.cs = 12; b.cGoal = null; }
                }
            }
            case 11 -> {   // climb down the shaft
                if (at.shelter == null) { b.cs = 0; return; }
                Location l = p.getLocation(); Location t = l.clone().add(0, -0.3, 0);
                if (t.getY() <= at.shelter.getY() + 0.2 || !t.getBlock().isPassable()) { teleportSafe(b, at.shelter); b.cs = 12; b.cGoal = null; } else { t.setX(at.entrance != null ? at.entrance.getX() : l.getX()); t.setZ(at.entrance != null ? at.entrance.getZ() : l.getZ()); p.teleport(t); }
            }
            case 12 -> {   // safe: shuffle around inside
                if (at.shelter == null) { b.cs = 0; return; }
                if (b.cGoal == null) { if (now - b.cNext < 0) return; b.cNext = now + 40 + rnd.nextInt(120); double an = rnd.nextDouble() * Math.PI * 2, di = rnd.nextDouble() * at.shelterR; b.cGoal = standable(p.getWorld(), at.shelter.getX() + Math.cos(an) * di, at.shelter.getZ() + Math.sin(an) * di, (int) at.shelter.getY(), 1); if (b.cGoal == null) return; }
                int r = go(b, b.cGoal, now, speed * 0.5f); if (r != 0) { b.cGoal = null; b.cNext = now + 40 + rnd.nextInt(160); }
            }
            case 13 -> {   // come back up
                if (at.entrance == null || at.shelter == null) { Location s = city == null ? null : randomSpot(city); if (s != null) teleportSafe(b, s); b.cs = 0; b.cGoal = null; return; }
                Location l = p.getLocation();
                if (l.getY() >= at.entrance.getY() - 0.4) { b.cs = 0; b.cGoal = null; return; }
                Location foot = new Location(at.shelter.getWorld(), at.entrance.getX(), at.shelter.getY(), at.entrance.getZ());
                if (hd(l, foot) > 1.2 && l.getY() < at.shelter.getY() + 1.5) { int r = go(b, foot, now, 0.8f); if (r == 2) { teleportSafe(b, foot); } }
                else { Location t = new Location(l.getWorld(), at.entrance.getX(), l.getY() + 0.3, at.entrance.getZ(), l.getYaw(), 0); p.teleport(t); }
            }
            default -> wander(b, now, speed);
        }
    }
    void wander(Bot b, long now, float speed) {
        Area city = pl.areas.city; Player p = b.p; Location l = p.getLocation(); if (city == null) return;
        if (b.cGoal == null) {
            if (!city.contains(l)) { Location s = randomSpot(city); b.cGoal = s; if (s == null) return; }
            else {
                int roll = rnd.nextInt(100);
                if (roll < 14 && !doors.isEmpty() && doorTrip(b)) return;
                if (roll < 40) { b.cs = 1; b.cUntil = now + 40 + rnd.nextInt(140); return; }
                for (int i = 0; i < 10 && b.cGoal == null; i++) { double an = rnd.nextDouble() * Math.PI * 2, di = 5 + rnd.nextDouble() * 11; double x = l.getX() + Math.cos(an) * di, z = l.getZ() + Math.sin(an) * di; if (city.contains(x, z)) b.cGoal = standable(l.getWorld(), x, z, l.getBlockY(), 1); }
                if (b.cGoal == null) { b.cs = 1; b.cUntil = now + 40; return; }
            }
        }
        int r = go(b, b.cGoal, now, speed); if (r != 0) b.cGoal = null;
    }
    /** pick one of the nearest doors and plan: outside point, inside point */
    boolean doorTrip(Bot b) {
        Location l = b.p.getLocation(); List<Location> near = new ArrayList<>();
        for (Location d : doors) if (d.getWorld() == l.getWorld() && Math.abs(d.getY() - l.getY()) < 5 && hd(d, l) < 45) near.add(d);
        if (near.isEmpty()) return false;
        near.sort(Comparator.comparingDouble(x -> hd(x, l)));
        Block low = near.get(rnd.nextInt(Math.min(5, near.size()))).getBlock();
        if (!(low.getBlockData() instanceof Door d)) return false;
        BlockFace f = d.getFacing(); Block s1 = low.getRelative(f), s2 = low.getRelative(f.getOppositeFace());
        boolean firstOut = hd(s1.getLocation().add(0.5, 0, 0.5), l) <= hd(s2.getLocation().add(0.5, 0, 0.5), l);
        Block out = firstOut ? s1 : s2; BlockFace inDir = firstOut ? f.getOppositeFace() : f; Block in = low.getRelative(inDir, 2);
        Location A = standable(l.getWorld(), out.getX() + 0.5, out.getZ() + 0.5, low.getY(), 0), B = standable(l.getWorld(), in.getX() + 0.5, in.getZ() + 0.5, low.getY(), 0);
        if (A == null || B == null) return false;
        b.cA = A; b.cB = B; b.cs = 2; b.cGoal = null; return true;
    }
}
