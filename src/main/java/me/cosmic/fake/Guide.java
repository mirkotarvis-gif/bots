package me.cosmic.fake;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

/** /pb tutorial: an in-game book that explains everything step by step */
final class Guide {
    static final String[] PAGES = {
        "§l§1Oaken Bots§r\n§0The guide\n\n§01 Quick start\n2 Marching\n3 Orders\n4 Kits\n5 Teams\n6 Wars\n7 War area\n8 Civilians\n9 Extras / speed\n10 Cheat sheet\n\n§8Open it any time:\n/pb tutorial",
        "§l§11 Quick start§r\n§0Type §2/pb§0 and click §lArmy control§0.\n\nClick §2+ New squad§0, type a name, then how many bots.\n\nThey spawn, join the squad and follow you.\n\n§8Skill (how well they fight) is in Settings.",
        "§l§12 Marching§r\n§0Squad bots stand in ranks behind their leader and walk with you.\n\n§2Formation§0: type bots per row.\n§2Scatter§0: spread out.\n§2Stay§0: hold position.\n\nBots never attack their own leader.",
        "§l§13 Orders§r\n§0The leader types in chat (or speaks with voice chat):\n\n§2follow, stay, attack <name>, retreat, scatter, jump, watch <name>, formation 5, calm, rage§0\n\nOr just click the big buttons in the squad screen.",
        "§l§14 Kits§r\n§01. Put your gear in your inventory.\n2. §2/pb§0 > Kits > Save my inventory.\n3. Give it to a squad (Kit button) or make it a §2team kit§0 so new bots spawn already wearing it.",
        "§l§15 Teams§r\n§0A team is a named group.\n\n§2/pb§0 > Teams & war > §2+ New team§0.\n\nClick a team to pick its bots one by one, add a whole squad, or spawn bots straight into it: all at once, in ranks, kit on.",
        "§l§16 Wars§r\n§01. Make 2+ teams\n2. Fill them\n3. March into position\n4. Press §2START WAR§0 (or §2/pb war start red blue§0)\n\nEvery bot picks its own 1v1. Last side standing wins. The war is silent: no titles or horns.",
        "§l§16 Wars, more§r\n§2war start A B vs C§0 A and B ally\n§2war pause / resume§0\n§2war surrender X§0\n§2war reinforce X 10§0\n§2war end§0 stops it\n§2war status§0 who is alive",
        "§l§17 War area§r\n§0Pick where the fight happens:\n§2/pb war area set square 60§0 (or circle / rect)\nA white particle wall shows it.\n§2/pb war area wand§0 gives a stick: scroll = bigger / smaller, right-click = move, left-click = shape.\nBots only fight inside it, so march a squad in and the rumble starts there.",
        "§l§18 Civilians§r\n§0§2/cv area set square 80§0 the city (green wall, wand works too)\n§2/cv spawn 30 [kit]§0 they walk the streets, enter houses through doors, sometimes stop and look at you. They never break blocks or fight.\n§2/cv shelter set§0 (+ §2entrance§0 at the ladder)\n§2/cv retreat§0 / §2release§0\n§2/cv gear up [team]§0 armor on, they fight.",
        "§l§19 Extras / speed§r\n§2team ally A B§0 works with player names, no bots needed.\n§2team rearm|hold|follow X§0\n§2team kit X name§0\n§2/pb perf§0 shows the bot cost.\nMany bots? keep §2auto-performance§0 on; far bots sleep (§2sleep-distance§0); spawns come in bursts.",
        "§l§110 Cheat sheet§r\n§2/pb§0 hub  §2/pb tutorial§0\n§2/pb team create|add|spawn|kit|ally|rearm|hold|follow§0\n§2/pb war start|end|pause|resume|surrender|area|status§0\n§2/cv area|spawn|retreat|release|gear up|shelter§0\n§2/pb difficulty <team> <1-100>§0  §2/pb perf§0"
    };
    static ItemStack book() {
        ItemStack it = new ItemStack(Material.WRITTEN_BOOK); BookMeta m = (BookMeta) it.getItemMeta();
        m.setTitle("Oaken Bots Guide"); m.setAuthor("Oaken Bots");
        LegacyComponentSerializer ser = LegacyComponentSerializer.legacySection();
        for (String pg : PAGES) m.addPages(ser.deserialize(pg));
        it.setItemMeta(m); return it;
    }
    static void open(Player p) { p.openBook(book()); }
}
