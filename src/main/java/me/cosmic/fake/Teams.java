package me.cosmic.fake;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;

/** Teams (factions with a colour) and team wars: /pb team ..., /pb war start|end|status. Built on the faction system, so targeting is unchanged. */
final class Teams {
    static final String[] COLORS = {"RED", "BLUE", "GREEN", "YELLOW", "AQUA", "LIGHT_PURPLE", "GOLD", "WHITE", "DARK_RED", "DARK_BLUE", "DARK_GREEN", "DARK_AQUA", "DARK_PURPLE", "GRAY"};
    static final String G = "§a", R = "§c", Y = "§e", W = "§f", D = "§7";
    final CosmicBots pl; final Store st;
    boolean active; final LinkedHashSet<String> fighting = new LinkedHashSet<>(); final Set<String> out = new HashSet<>();
    final Set<String> wasPainted = new HashSet<>();
    Teams(CosmicBots pl) { this.pl = pl; this.st = pl.store; }

    static String key(Store.Faction f) { return f.name.toLowerCase(Locale.ROOT); }
    ChatColor col(Store.Faction f) { try { return ChatColor.valueOf(f.color); } catch (Exception e) { return ChatColor.WHITE; } }
    String nice(Store.Faction f) { return col(f) + f.name + ChatColor.RESET; }
    int alive(Store.Faction f) { int n = 0; for (String m : f.members) if (isAlive(m)) n++; return n; }
    boolean isAlive(String m) {
        if (out.contains(m.toLowerCase(Locale.ROOT))) return false;
        Bot b = pl.bot(m); if (b != null) return !b.removing && b.p.isOnline() && !b.p.isDead();
        Player p = Bukkit.getPlayerExact(m); return p != null && !p.isDead() && p.getGameMode() != org.bukkit.GameMode.SPECTATOR;
    }

    // ------------------------------------------------------------ coloured names (scoreboard teams)
    void paint(String name) {
        try {
            Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard(); Store.Faction f = st.factionOf(name);
            if (!st.b("team-colors")) f = null;   // looks stay untouched unless team-colors is on
            String want = f == null ? null : "ob_" + Integer.toHexString(key(f).hashCode());
            for (Team t : new ArrayList<>(sb.getTeams())) if (t.getName().startsWith("ob_") && !t.getName().equals(want) && t.hasEntry(name)) { t.removeEntry(name); if (t.getEntries().isEmpty()) t.unregister(); }
            if (f == null) { Bot b0 = pl.bot(name); if (b0 != null && wasPainted.remove(name.toLowerCase(Locale.ROOT))) { try { b0.p.setPlayerListName(null); b0.p.setGlowing(false); } catch (Throwable ignored) {} } return; }
            Team t = sb.getTeam(want); if (t == null) t = sb.registerNewTeam(want);
            t.setColor(col(f)); t.setPrefix(col(f).toString()); if (!t.hasEntry(name)) t.addEntry(name);
            Bot b = pl.bot(name); wasPainted.add(name.toLowerCase(Locale.ROOT));
            if (b != null) { try { b.p.setPlayerListName(col(f) + ChatColor.stripColor(b.p.getDisplayName())); b.p.setGlowing(active && fighting.contains(key(f))); } catch (Throwable ignored) {} }
        } catch (Throwable ignored) {}
    }
    void repaintAll() { for (Store.Faction f : st.factions.values()) for (String m : f.members) paint(m); for (Bot b : pl.bots.values()) if (st.factionOf(b.name) == null) paint(b.name); }

    // ------------------------------------------------------------ /pb team ...
    void cmd(CommandSender s, String[] a) {
        if (a.length == 1 && s instanceof Player pp) { pl.panel.teams(pp); return; }
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "list";
        if (sub.equals("list")) {
            if (st.factions.isEmpty()) { s.sendMessage(Y + "No teams yet. " + D + "/pb team create <name> [color]"); return; }
            s.sendMessage(Y + "Teams:"); for (Store.Faction f : st.factions.values()) s.sendMessage(" " + nice(f) + D + " · " + f.members.size() + " members · " + alive(f) + " alive · " + f.kills + " kills" + (active && fighting.contains(key(f)) ? " · §cat war" : ""));
            return;
        }
        if (sub.equals("help") || a.length < 3) {
            if (!sub.equals("help") && !sub.equals("list")) { /* fallthrough to help */ }
            s.sendMessage(Y + "/pb team list" + D + "  |  " + Y + "create <name> [color]" + D + "  |  " + Y + "delete <name>" + D + "  |  " + Y + "color <name> <color>");
            s.sendMessage(Y + "/pb team add <team> <squad|bot|all|free|near [r]> ..." + D + "  |  " + Y + "remove <squad|bot> ..." + D + "  |  " + Y + "info <team>" + D + "  |  " + Y + "ally|unally <A> <B>");
            s.sendMessage(Y + "/pb team spawn <team> <n> [kit]" + D + " (at the block you look at)");
            s.sendMessage(Y + "/pb war start <teamA> <teamB> [teamC...]" + D + "  |  " + Y + "war end" + D + "  |  " + Y + "war status");
            return;
        }
        String tn = a[2]; Store.Faction f = st.factions.get(tn.toLowerCase(Locale.ROOT));
        switch (sub) {
            case "create" -> {
                if (f != null) { s.sendMessage(R + "Team " + f.name + " exists"); return; }
                String c = a.length > 3 ? a[3].toUpperCase(Locale.ROOT) : COLORS[st.factions.size() % COLORS.length];
                if (!validColor(c)) { s.sendMessage(R + "Colors: " + String.join(", ", COLORS).toLowerCase(Locale.ROOT)); return; }
                f = new Store.Faction(tn); f.color = c; st.factions.put(tn.toLowerCase(Locale.ROOT), f); st.saveFactions(); s.sendMessage(G + "Created team " + nice(f));
            }
            case "delete" -> {
                if (f == null) { s.sendMessage(R + "No team " + tn); return; }
                List<String> ms = new ArrayList<>(f.members); st.factions.remove(key(f)); for (Store.Faction o : st.factions.values()) o.hostile.remove(key(f)); fighting.remove(key(f));
                st.saveFactions(); for (String m : ms) paint(m); s.sendMessage(G + "Deleted team " + f.name); checkWar();
            }
            case "color", "colour" -> {
                if (f == null) { s.sendMessage(R + "No team " + tn); return; }
                String c = a.length > 3 ? a[3].toUpperCase(Locale.ROOT) : null; if (c == null || !validColor(c)) { s.sendMessage(R + "Colors: " + String.join(", ", COLORS).toLowerCase(Locale.ROOT)); return; }
                f.color = c; st.saveFactions(); for (String m : f.members) paint(m); s.sendMessage(G + "Team color: " + nice(f));
            }
            case "info" -> {
                if (f == null) { s.sendMessage(R + "No team " + tn); return; }
                s.sendMessage(nice(f) + D + " · " + alive(f) + "/" + f.members.size() + " alive · " + f.kills + " kills · enemies: " + (f.hostile.isEmpty() ? "none" : String.join(", ", f.hostile)));
                s.sendMessage(D + "Members: " + W + (f.members.isEmpty() ? "none" : String.join(", ", new ArrayList<>(f.members).subList(0, Math.min(40, f.members.size())))) + (f.members.size() > 40 ? D + " ..." : ""));
            }
            case "add" -> {
                if (f == null) f = ensure(s, tn); if (f == null) return;
                if (a.length < 4) { s.sendMessage(R + "Add what? a squad, a bot name, all, free or near [radius]"); return; }
                Set<String> names = new LinkedHashSet<>();
                for (int i = 3; i < a.length; i++) {
                    String t = a[i];
                    if (t.equalsIgnoreCase("all")) for (Bot b : pl.bots.values()) names.add(b.name);
                    else if (t.equalsIgnoreCase("free")) { for (Bot b : pl.bots.values()) if (st.factionOf(b.name) == null) names.add(b.name); }
                    else if (t.equalsIgnoreCase("near")) { double r = 20; if (i + 1 < a.length) try { r = Double.parseDouble(a[i + 1]); i++; } catch (NumberFormatException ignored) {} for (Bot b : pl.pvp.near(s, r)) names.add(b.name); }
                    else {
                        int before = names.size();
                        for (Bot b : pl.bots.values()) if (t.equalsIgnoreCase(b.squad)) names.add(b.name);
                        if (names.size() == before) { Bot b = pl.bot(t); if (b != null) names.add(b.name); else { Player p = pl.findPlayer(t); if (p != null) names.add(p.getName()); else s.sendMessage(R + "No squad, bot or player called " + t); } }
                    }
                }
                for (String n : names) assign(f, n);
                st.saveFactions(); s.sendMessage(G + "Added " + names.size() + " to " + nice(f) + G + " (" + f.members.size() + " members)");
            }
            case "remove" -> {
                int n = 0; Set<Store.Faction> touched = new HashSet<>();
                for (int i = 2; i < a.length; i++) {
                    String t = a[i]; List<String> hit = new ArrayList<>();
                    for (Bot b : pl.bots.values()) if (t.equalsIgnoreCase(b.squad) || t.equalsIgnoreCase(b.name)) hit.add(b.name);
                    if (hit.isEmpty()) hit.add(t);
                    for (String m : hit) for (Store.Faction o : st.factions.values()) if (o.members.removeIf(x -> x.equalsIgnoreCase(m))) { n++; touched.add(o); paint(m); }
                }
                st.saveFactions(); s.sendMessage(G + "Removed " + n + " from their teams"); checkWar();
            }
            case "ally", "unally" -> {
                f = ensure(s, tn); Store.Faction g = a.length > 3 ? ensure(s, a[3]) : null;
                if (f == null || g == null || f == g) { s.sendMessage(R + "/pb team " + sub + " <teamA> <teamB>"); return; }
                if (sub.equals("ally")) { f.allies.add(key(g)); g.allies.add(key(f)); f.hostile.remove(key(g)); g.hostile.remove(key(f)); s.sendMessage(G + nice(f) + G + " and " + nice(g) + G + " are allies (they never fight each other)"); }
                else { f.allies.remove(key(g)); g.allies.remove(key(f)); s.sendMessage(G + "Alliance between " + nice(f) + G + " and " + nice(g) + G + " ended"); }
                st.saveFactions();
            }
            case "spawn" -> {
                if (f == null) f = ensure(s, tn); if (f == null) return;
                int n = a.length > 3 ? Math.max(1, Math.min((int) st.d("max-mass-spawn"), Integer.parseInt(a[3]))) : 10;
                Player lead = a.length > 5 ? Bukkit.getPlayerExact(a[5]) : s instanceof Player pp ? pp : null;
                if (lead == null) { s.sendMessage(R + "Players only (or name the leader: /pb team spawn <team> <n> <kit|none> <leader>)"); return; }
                spawnArmy(s, f, n, a.length > 4 && !a[4].equalsIgnoreCase("none") ? a[4] : null, lead);
            }
            case "rearm", "heal" -> rearm(s, tn);
            case "hold", "stay" -> {
                if (f == null) { s.sendMessage(R + "No team " + tn); return; }
                int n = 0; for (String m : f.members) { Bot b = pl.bot(m); if (b != null) { b.mode = "hold"; b.modeSpot = b.p.getLocation(); b.modeUntil = Long.MAX_VALUE / 4; n++; } }
                s.sendMessage(G + n + " of " + nice(f) + G + " hold their position (the war frees them)");
            }
            case "follow", "march" -> {
                if (f == null) { s.sendMessage(R + "No team " + tn); return; }
                String ln = a.length > 3 ? a[3] : s.getName(); int n = 0;
                for (String m : f.members) { Bot b = pl.bot(m); if (b != null) { b.mode = null; b.modeSpot = null; b.leader = ln; n++; } }
                s.sendMessage(G + n + " of " + nice(f) + G + " follow " + W + ln + G + " in formation");
            }
            case "kit" -> {
                if (f == null) { s.sendMessage(R + "No team " + tn); return; }
                String kn = a.length > 3 ? a[3] : null;
                if (kn == null || kn.equalsIgnoreCase("none")) { f.kit = null; s.sendMessage(G + nice(f) + G + " spawns with no kit"); }
                else if (!st.kits.containsKey(kn.toLowerCase(Locale.ROOT))) { s.sendMessage(R + "No kit " + kn + D + " (/pb create-kit " + kn + " saves your inventory)"); return; }
                else { f.kit = kn.toLowerCase(Locale.ROOT); s.sendMessage(G + nice(f) + G + " now spawns with kit " + W + f.kit); }
                st.saveFactions();
            }
            default -> s.sendMessage(R + "team list|create|delete|color|add|remove|info|spawn|kit|ally|unally|hold|follow|rearm");
        }
    }
    // ------------------------------------------------------------ fast enemy lookup (spatial grid, rebuilt every 5 ticks)
    final Map<org.bukkit.World, Map<Long, List<Player>>> grid = new HashMap<>(); long gridAt = -100;
    static long cell(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xffffffffL); }
    void rebuild() {
        long now = pl.ticks; if (now - gridAt < 5) return; gridAt = now; grid.clear();
        for (Player o : Bukkit.getOnlinePlayers()) { if (o.isDead() || st.factionOf(o.getName()) == null) continue; Location l = o.getLocation();
            grid.computeIfAbsent(l.getWorld(), w -> new HashMap<>()).computeIfAbsent(cell(l.getBlockX() >> 4, l.getBlockZ() >> 4), k -> new ArrayList<>()).add(o); }
    }
    /** hostile players around a bot, nearest cells first (stops soon after it has found enough): O(nearby) instead of O(everyone) per bot */
    List<Player> near(Bot b, int want) {
        rebuild(); Map<Long, List<Player>> g = grid.get(b.p.getWorld()); if (g == null) return List.of();
        Location l = b.p.getLocation(); int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4; List<Player> out = new ArrayList<>(); int stop = -1;
        for (int r = 0; r <= 11; r++) {
            for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                List<Player> c = g.get(cell(cx + dx, cz + dz)); if (c == null) continue;
                for (Player o : c) if (o != b.p && st.hostile(b.name, o.getName())) out.add(o);
            }
            if (stop < 0 && out.size() >= want) stop = r + 1;
            if (stop >= 0 && r >= stop) break;
        }
        return out;
    }
    /** heal, feed, clear effects and hand the team kit out again (between rounds) */
    void rearm(CommandSender s, String which) {
        List<Store.Faction> fs = new ArrayList<>();
        if (which.equalsIgnoreCase("all")) fs.addAll(st.factions.values()); else { Store.Faction f = st.factions.get(which.toLowerCase(Locale.ROOT)); if (f == null) { s.sendMessage(R + "No team " + which); return; } fs.add(f); }
        int n = 0;
        for (Store.Faction f : fs) { ItemStack[] k = f.kit == null ? null : st.kits.get(f.kit);
            for (String m : f.members) { Bot b = pl.bot(m); if (b == null || b.p.isDead()) continue;
                b.p.setHealth(Brain.maxHp(b.p)); b.p.setFoodLevel(20); b.p.setSaturation(20f); b.p.setFireTicks(0);
                for (PotionEffect e : new ArrayList<>(b.p.getActivePotionEffects())) b.p.removePotionEffect(e.getType());
                if (k != null) pl.pvp.giveKit(b.p, k);
                n++; } }
        s.sendMessage(G + "Rearmed " + n + " bots");
    }
    /** a team by name; if there is none yet it is made on the spot. A real player's name makes a one-player team (so players can be allied without any bots). */
    Store.Faction ensure(CommandSender s, String name) {
        Store.Faction f = st.factions.get(name.toLowerCase(Locale.ROOT)); if (f != null) return f;
        if (!name.matches("[A-Za-z0-9_-]{1,16}")) { s.sendMessage(R + "Team names are 1-16 letters, numbers, _ or -"); return null; }
        f = new Store.Faction(name); f.color = COLORS[st.factions.size() % COLORS.length]; st.factions.put(name.toLowerCase(Locale.ROOT), f);
        Player p = pl.findPlayer(name); if (p != null && pl.bot(p.getName()) == null) { for (Store.Faction o : st.factions.values()) o.members.removeIf(m -> m.equalsIgnoreCase(p.getName())); f.members.add(p.getName()); }
        st.saveFactions(); return f;
    }
    final Map<String, Integer> queued = new HashMap<>();
    /** every bot appears in the same tick, in ranks behind the leader (so they march with them), with the kit already on */
    void spawnArmy(CommandSender s, Store.Faction f, int n, String kitName, Player lead) { spawnArmy(s, f, n, kitName, lead, lead.getLocation(), false); }
    /** base = where the front rank stands and which way it faces; hold = stand still until the war starts */
    void spawnArmy(CommandSender s, Store.Faction f, int n, String kitName, Player lead, Location base, boolean hold) {
        String kn = kitName != null ? kitName.toLowerCase(Locale.ROOT) : f.kit;
        ItemStack[] k = kn == null ? null : st.kits.get(kn);
        if (kn != null && k == null) s.sendMessage(R + "No kit " + kn + D + " (spawning without it)");
        String sq = Panel.clean(f.name); int have = 0; for (Bot b : pl.bots.values()) if (sq.equalsIgnoreCase(b.squad)) have++;
        int start = have + queued.getOrDefault(sq, 0), total = start + n; queued.merge(sq, n, Integer::sum);
        int cols = (int) Math.max(1, Math.min(total, Math.ceil(Math.sqrt(total * 2.0))));
        Location L = base; int burst = Math.max(1, st.i("spawn-burst")); double yaw = Math.toRadians(L.getYaw()), fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -fz, rz = fx;
        int[] left = {n};
        for (int i = 0; i < n; i++) {
            int idx = start + i; double right = (idx % cols - (cols - 1) / 2.0) * 2, back = 3 + (idx / cols) * 2;
            Location at = L.clone().add(rx * right - fx * back, 0, rz * right - fz * back); at.setYaw(L.getYaw()); at.setPitch(0);
            Bukkit.getScheduler().runTaskLater(pl, () -> pl.spawn(pl.randomName(), at, GameMode.SURVIVAL, null, b -> {
                queued.merge(sq, -1, Integer::sum); if (queued.getOrDefault(sq, 0) <= 0) queued.remove(sq);
                if (--left[0] == 0) st.saveFactions();
                if (b == null) return;
                for (Store.Faction o : st.factions.values()) o.members.removeIf(m -> m.equalsIgnoreCase(b.name));
                f.members.add(b.name); b.squad = sq; b.leader = lead.getName(); b.offRight = right; b.offBack = back; b.home = at; b.mode = null; b.modeSpot = null;
                if (k != null) pl.pvp.giveKit(b.p, k);
                st.dirty(); if (hold) { b.mode = "hold"; b.modeSpot = b.p.getLocation(); b.modeUntil = Long.MAX_VALUE / 4; }
                paint(b.name); if (active) wake(b);
            }), i / burst);
        }
        s.sendMessage(G + "Spawning " + n + " for " + nice(f) + G + " in formation behind " + lead.getName() + (kn != null ? G + " with kit " + W + kn : ""));
    }
    void say(String m) { if (st.b("war-announce")) Bukkit.broadcastMessage(m); }
    boolean areaOn() { return pl.areas.war != null && pl.areas.warOn; }
    boolean validColor(String c) { for (String x : COLORS) if (x.equals(c)) return true; return false; }
    void assign(Store.Faction f, String name) {
        for (Store.Faction o : st.factions.values()) o.members.removeIf(m -> m.equalsIgnoreCase(name));
        f.members.add(name); st.dirty(); paint(name);
        if (active) { Bot b = pl.bot(name); if (b != null) wake(b); }
    }
    /** a bot told to hold still or follow would ignore a war: free it so it goes and fights */
    void wake(Bot b) { b.mode = null; b.modeSpot = null; b.forced = null; b.revenge = null; b.targets.clear(); b.warCache = null; b.tgtNext = 0; b.ignore.clear(); }

    // ------------------------------------------------------------ war
    final Map<String, Integer> side = new HashMap<>(); boolean paused; int sides;

    /** /pb war start|end|status|pause|resume|surrender|reinforce|area|rearm ... ; returns false if not one of those */
    boolean war(CommandSender s, String[] a) {
        if (a.length == 1 && s instanceof Player pp) { pl.panel.teams(pp); return true; }
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "start", "begin" -> start(s, Arrays.asList(a).subList(2, a.length));
            case "end", "finish" -> { if (!active) s.sendMessage(R + "No team war is running"); else end(null, "Ended by " + s.getName()); }
            case "status", "score", "scores" -> status(s);
            case "pause", "ceasefire" -> { if (!active) { s.sendMessage(R + "No team war is running"); } else { paused = true; applyHostile(); say("§e§l⏸ §eCeasefire. " + D + "/pb war resume"); } }
            case "resume", "continue" -> { if (!active) { s.sendMessage(R + "No team war is running"); } else { paused = false; applyHostile(); say("§4§l⚔ §cThe war continues!"); } }
            case "surrender", "yield" -> {
                Store.Faction f = a.length > 2 ? st.factions.get(a[2].toLowerCase(Locale.ROOT)) : null;
                if (!active || f == null || !fighting.contains(key(f))) { s.sendMessage(R + "/pb war surrender <team that is in the war>"); return true; }
                fighting.remove(key(f)); side.remove(key(f)); f.hostile.clear(); f.tmp.clear();
                for (Store.Faction o : st.factions.values()) { o.hostile.remove(key(f)); o.tmp.remove(key(f)); }
                for (String m : f.members) { Bot b = pl.bot(m); if (b != null) wake(b); }
                for (Bot b : pl.bots.values()) { b.revenge = null; b.forced = null; b.warCache = null; b.tgtNext = 0; b.tgtCache = null; }
                st.saveFactions(); say("§f🏳 " + nice(f) + " §fsurrenders!"); checkWar();
            }
            case "rearm" -> rearm(s, a.length > 2 ? a[2] : "all");
            case "area", "zone" -> pl.areas.cmd(s, "war", Arrays.copyOfRange(a, 2, a.length));
            case "reinforce" -> {
                if (a.length < 4) { s.sendMessage(R + "/pb war reinforce <team> <n> [kit]"); return true; }
                cmd(s, a.length > 4 ? new String[]{"team", "spawn", a[2], a[3], a[4]} : new String[]{"team", "spawn", a[2], a[3]});
            }
            case "stop" -> { if (a.length < 4) { if (!active) s.sendMessage(R + "No team war is running"); else end(null, "Ended by " + s.getName()); } else return false; }
            default -> { return false; }
        }
        return true;
    }
    /** /pb war start <A> [B..] [vs <C> [D..]]   (teams on the same side become allies for the war) */
    void start(CommandSender s, List<String> args) {
        List<String> names = new ArrayList<>(args);
        List<List<Store.Faction>> groups = new ArrayList<>(); groups.add(new ArrayList<>());
        if (names.size() == 1 && names.get(0).equalsIgnoreCase("all")) { for (Store.Faction f : st.factions.values()) { List<Store.Faction> g = groups.get(groups.size() - 1); if (!g.isEmpty()) groups.add(g = new ArrayList<>()); g.add(f); } }
        else for (String n : names) {
            if (n.equalsIgnoreCase("vs") || n.equalsIgnoreCase("v") || n.equalsIgnoreCase("against")) { if (!groups.get(groups.size() - 1).isEmpty()) groups.add(new ArrayList<>()); continue; }
            Store.Faction f = st.factions.get(n.toLowerCase(Locale.ROOT)); if (f == null) { s.sendMessage(R + "No team " + n + D + " (/pb team create " + n + ")"); return; }
            List<Store.Faction> g = groups.get(groups.size() - 1); if (!g.contains(f)) g.add(f);
        }
        groups.removeIf(List::isEmpty);
        if (names.size() > 1 && groups.size() == 1 && names.stream().noneMatch(x -> x.equalsIgnoreCase("vs"))) { List<Store.Faction> one = groups.get(0); groups.clear(); for (Store.Faction f : one) groups.add(new ArrayList<>(List.of(f))); }
        if (groups.size() < 2) { s.sendMessage(R + "Name at least two sides: /pb war start <teamA> <teamB>  or  /pb war start <A> <B> vs <C>"); return; }
        List<Store.Faction> fs = new ArrayList<>(); for (List<Store.Faction> g : groups) fs.addAll(g);
        for (Store.Faction f : fs) if (f.members.isEmpty()) { s.sendMessage(R + "Team " + f.name + " has no members. " + D + "/pb team add " + f.name + " <squad>"); return; }
        if (active) end(null, "A new war started");
        out.clear(); fighting.clear(); side.clear(); paused = false; sides = groups.size();
        for (int gi = 0; gi < groups.size(); gi++) for (Store.Faction f : groups.get(gi)) { fighting.add(key(f)); side.put(key(f), gi); f.kills = 0; }
        applyHostile(); active = true;
        Set<String> sq = new HashSet<>();
        for (Store.Faction f : fs) for (String m : f.members) { Bot b = pl.bot(m); if (b != null) { wake(b); if (b.squad != null) for (Store.Faction o : fs) if (side.get(key(o)) != side.get(key(f))) for (String m2 : o.members) { Bot b2 = pl.bot(m2); if (b2 != null && b.squad.equalsIgnoreCase(b2.squad)) sq.add(b.squad); } } }
        if (!sq.isEmpty()) s.sendMessage(Y + "Warning: squad(s) " + String.join(", ", sq) + " have bots on enemy teams, and bots never attack their own squad. Put whole squads on one team.");
        st.saveFactions(); repaintAll();
        String title = sideNames(groups, " §7vs ");
        say("§4§l⚔ WAR §r" + title);
        if (st.b("war-announce")) for (Player p : Bukkit.getOnlinePlayers()) { p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1f, 1f); try { p.sendTitle("§4§l⚔ WAR", title.replace("§r", ""), 10, 60, 20); } catch (Throwable ignored) {} }
        s.sendMessage(G + "War started: " + title);
    }
    String sideNames(List<List<Store.Faction>> groups, String sep) {
        StringBuilder sb = new StringBuilder();
        for (List<Store.Faction> g : groups) { if (sb.length() > 0) sb.append(sep); StringBuilder gs = new StringBuilder(); for (Store.Faction f : g) { if (gs.length() > 0) gs.append(" §7& "); gs.append(nice(f)); } sb.append(gs); }
        return sb.toString();
    }
    List<List<Store.Faction>> groups() {
        List<List<Store.Faction>> g = new ArrayList<>(); for (int i = 0; i < sides; i++) g.add(new ArrayList<>());
        for (String k : fighting) { Store.Faction f = st.factions.get(k); Integer i = side.get(k); if (f != null && i != null && i < sides) g.get(i).add(f); }
        g.removeIf(List::isEmpty); return g;
    }
    int aliveOf(List<Store.Faction> g) { int n = 0; for (Store.Faction f : g) n += alive(f); return n; }
    int killsOf(List<Store.Faction> g) { int n = 0; for (Store.Faction f : g) n += f.kills; return n; }
    /** hostility between sides (none while paused); same-side teams are allies for the war */
    void applyHostile() {
        List<Store.Faction> fs = new ArrayList<>(); for (String k : fighting) { Store.Faction f = st.factions.get(k); if (f != null) fs.add(f); }
        for (Store.Faction f : fs) { f.hostile.removeAll(fighting); f.tmp.removeAll(fighting); }
        for (Store.Faction f : fs) for (Store.Faction o : fs) if (o != f) {
            if (side.get(key(f)).equals(side.get(key(o)))) f.tmp.add(key(o)); else if (!paused) f.hostile.add(key(o));
        }
        for (Bot b : pl.bots.values()) { b.revenge = null; b.forced = null; b.warCache = null; b.tgtNext = 0; b.tgtCache = null; }
        st.saveFactions();
    }
    void end(List<Store.Faction> winner, String why) {
        if (!active) return;
        active = false; paused = false;
        List<List<Store.Faction>> gs = groups(); applyHostile();
        for (String k : fighting) { Store.Faction f = st.factions.get(k); if (f != null) { f.hostile.removeAll(fighting); f.tmp.removeAll(fighting); } }
        st.saveFactions();
        for (Bot b : pl.bots.values()) { b.revenge = null; b.forced = null; b.warCache = null; b.tgtNext = 0; }
        if (winner != null) {
            String w = sideNames(List.of(winner), " ");
            say("§6§l🏆 " + w + " §6§lwins the war! " + D + why);
            if (st.b("war-announce")) for (Player p : Bukkit.getOnlinePlayers()) { p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f); try { p.sendTitle("§6§l🏆 VICTORY", w.replace("§r", ""), 10, 80, 20); } catch (Throwable ignored) {} }
        } else say("§7§l☮ §fThe war is over. " + D + why);
        for (List<Store.Faction> g : gs) say(" " + sideNames(List.of(g), "") + D + " · " + killsOf(g) + " kills · " + aliveOf(g) + " alive");
        fighting.clear(); out.clear(); side.clear(); repaintAll();
    }
    void status(CommandSender s) {
        if (!active) { s.sendMessage(Y + "No team war is running. " + D + "/pb war start <teamA> <teamB>"); return; }
        s.sendMessage("§4§l⚔ §cWar scoreboard:" + (paused ? " §e(ceasefire)" : ""));
        List<List<Store.Faction>> gs = groups(); gs.sort((x, y) -> Integer.compare(aliveOf(y), aliveOf(x)));
        for (List<Store.Faction> g : gs) s.sendMessage(" " + sideNames(List.of(g), "") + D + " · " + aliveOf(g) + " alive · " + killsOf(g) + " kills");
    }
    void onDeath(PlayerDeathEvent e) {
        if (!active) return;
        String v = e.getEntity().getName(); Store.Faction fv = st.factionOf(v);
        if (fv == null || !fighting.contains(key(fv))) return;
        out.add(v.toLowerCase(Locale.ROOT));
        Player k = e.getEntity().getKiller(); Store.Faction fk = k == null ? null : st.factionOf(k.getName());
        if (fk != null && fk != fv && fighting.contains(key(fk))) fk.kills++;
        Bukkit.getScheduler().runTaskLater(pl, this::checkWar, 5L);
    }
    void checkWar() {
        if (!active) return;
        List<List<Store.Faction>> left = new ArrayList<>(); for (List<Store.Faction> g : groups()) if (aliveOf(g) > 0) left.add(g);
        if (left.size() <= 1) end(left.isEmpty() ? null : left.get(0), left.isEmpty() ? "Nobody is left" : "Last side standing");
    }
}
