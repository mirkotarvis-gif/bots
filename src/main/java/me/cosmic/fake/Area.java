package me.cosmic.fake;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.*;

/** a flat shape on the map (square, rectangle or circle): used for the war zone and the civilian city */
final class Area {
    World w; double cx, cz, y, a = 20, b = 20; String shape = "square"; boolean visible;
    static final List<String> SHAPES = List.of("square", "rect", "circle");

    boolean contains(double x, double z) {
        double dx = x - cx, dz = z - cz;
        if (shape.equals("circle")) return dx * dx / (a * a) + dz * dz / (b * b) <= 1;
        return Math.abs(dx) <= a && Math.abs(dz) <= b;
    }
    boolean contains(Location l) { return l != null && l.getWorld() == w && contains(l.getX(), l.getZ()); }
    /** size = side length (or diameter) in blocks */
    void setSize(double size) { a = b = Math.max(2, Math.min(500, size / 2)); }
    void resize(double delta) { a = Math.max(2, Math.min(500, a + delta / 2)); b = Math.max(2, Math.min(500, b + delta / 2)); }
    String describe() { return shape + " " + (shape.equals("rect") ? Math.round(a * 2) + "x" + Math.round(b * 2) : String.valueOf(Math.round(a * 2))) + " blocks"; }
    void cycleShape() {
        String n = SHAPES.get((SHAPES.indexOf(shape) + 1) % SHAPES.size());
        if (n.equals("rect")) b = Math.max(2, a * 0.6); else if (shape.equals("rect")) b = a;
        shape = n;
    }
    List<double[]> outline(double step) {
        List<double[]> o = new ArrayList<>();
        if (shape.equals("circle")) {
            int n = (int) Math.max(24, Math.min(400, Math.PI * (a + b) / step));
            for (int i = 0; i < n; i++) { double t = i * 2 * Math.PI / n; o.add(new double[]{cx + Math.cos(t) * a, cz + Math.sin(t) * b}); }
        } else {
            for (double x = -a; x < a; x += step) { o.add(new double[]{cx + x, cz - b}); o.add(new double[]{cx - x, cz + b}); }
            for (double z = -b; z < b; z += step) { o.add(new double[]{cx - a, cz - z}); o.add(new double[]{cx + a, cz + z}); }
        }
        return o;
    }
    /** a "hologram" of walls made of particles, only the part near the viewer */
    void draw(Player v, Particle p) {
        if (v.getWorld() != w) return;
        Location vl = v.getLocation(); double vy = vl.getY();
        for (double[] pt : outline(2.0)) {
            double dx = pt[0] - vl.getX(), dz = pt[1] - vl.getZ(); if (dx * dx + dz * dz > 48 * 48) continue;
            for (double h : new double[]{0.2, 1.4, 2.6}) v.spawnParticle(p, pt[0], vy + h, pt[1], 1, 0, 0, 0, 0);
        }
    }
    void save(ConfigurationSection s) { s.set("world", w.getName()); s.set("x", cx); s.set("z", cz); s.set("y", y); s.set("a", a); s.set("b", b); s.set("shape", shape); s.set("visible", visible); }
    static Area load(ConfigurationSection s) {
        if (s == null) return null; World w = org.bukkit.Bukkit.getWorld(s.getString("world", "")); if (w == null) return null;
        Area r = new Area(); r.w = w; r.cx = s.getDouble("x"); r.cz = s.getDouble("z"); r.y = s.getDouble("y"); r.a = s.getDouble("a", 20); r.b = s.getDouble("b", 20);
        r.shape = s.getString("shape", "square"); r.visible = s.getBoolean("visible"); return r;
    }
}
