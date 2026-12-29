package gatherlist;

import static org.junit.jupiter.api.Assertions.*;

import gatherlist.GatherList.Count;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GatherListTest {
	static final String STONE = "minecraft:stone", RAIL = "minecraft:powered_rail";

	static GatherList list() { GatherList l = new GatherList(); l.setNeed(Map.of(STONE, 72, RAIL, 21)); return l; }

	@Test void stacks() {
		assertEquals("31", Stacks.format(31, 64));
		assertEquals("64 (1 x 64)", Stacks.format(64, 64));
		assertEquals("159 (2 x 64 + 31)", Stacks.format(159, 64));
		assertEquals("25 (1 x 16 + 9)", Stacks.format(25, 16));
		assertEquals("8", Stacks.format(8, 1));
	}

	@Test void inventoryAndChestsAddUp() {
		GatherList l = list();
		l.chests.put("a", Map.of(STONE, 40));
		l.chests.put("b", Map.of(STONE, 10));
		GatherList.Row r = l.rows(Map.of(STONE, 5), Count.BOTH).getFirst();
		assertEquals(RAIL, r.item());                 // 21 missing, stone 17
		assertEquals(17, l.rows(Map.of(STONE, 5), Count.BOTH).get(1).missing());
	}

	@Test void chestsOnlyShowsCarriedSeparately() {
		GatherList l = list();
		l.chests.put("a", Map.of(STONE, 40));
		GatherList.Row r = l.rows(Map.of(STONE, 64), Count.CHESTS).getFirst();
		assertEquals(STONE, r.item());
		assertEquals(32, r.missing());                // still 32 until they are in the chest
		assertEquals(64, r.carried());
		assertFalse(l.check(Map.of(STONE, 72, RAIL, 21), Count.CHESTS));
		assertEquals(8, l.rows(Map.of(STONE, 64), Count.INVENTORY).get(1).missing());
	}

	@Test void settingsSurviveAndDefaultToChests(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("settings.json");
		Store.Settings s = Store.loadSettings(f);
		assertEquals(Count.CHESTS, s.count);
		s.count = Count.BOTH; s.overlay = false;
		Store.write(f, s);
		assertEquals(Count.BOTH, Store.loadSettings(f).count);
		assertFalse(Store.loadSettings(f).overlay);
		Files.writeString(f, "{\"count\": \"NONSENSE\"}");
		assertEquals(Count.CHESTS, Store.loadSettings(f).count);
	}

	@Test void piecesOfOnePartAreMerged() {
		assertEquals(Map.of("storage", List.of("storage 1", "storage 2"), "1 dock", List.of("1 dock"), "Main", List.of("Main")), GatherList.groupParts(List.of("storage 1", "Main", "storage 2", "1 dock")));
		assertEquals(List.of("floor 7"), List.copyOf(GatherList.groupParts(List.of("floor 7")).keySet()));
		assertEquals(List.of("1", "2"), List.copyOf(GatherList.groupParts(List.of("1", "2")).keySet()));
	}

	@Test void partsLabel() {
		GatherList l = list();
		l.parts.addAll(List.of("Storage", "Farm", "Roof"));
		assertEquals("", l.partsLabel());
		l.togglePart("Roof");
		assertEquals(" (2 of 3 parts)", l.partsLabel());
		l.onlyPart("Storage");
		assertEquals(" › Storage", l.partsLabel());
		l.togglePart("Farm");
		assertTrue(l.uses("Farm"));
	}

	@Test void listsFromVersion010StillLoad(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("w.json");
		Files.writeString(f, "{\"selected\":\"a\",\"lists\":{\"a\":{\"file\":\"a\",\"fileTime\":5,\"need\":{\"minecraft:stone\":3},\"ignored\":[\"minecraft:stone\"],\"ticked\":[],\"done\":false,\"chests\":{}}}}");
		GatherList l = Store.load(f).selected();
		assertTrue(l.ignored.contains(STONE));
		assertEquals("", l.partsLabel());
	}

	@Test void ignoredItemsAreNotNeeded() {
		GatherList l = list();
		l.toggleIgnored(RAIL);
		assertEquals(List.of(STONE, RAIL), l.rows(Map.of(), Count.BOTH).stream().map(GatherList.Row::item).toList());
		assertTrue(l.check(Map.of(STONE, 72), Count.BOTH));
		l.toggleIgnored(RAIL);                        // wanted again, so there is something to gather again
		assertFalse(l.done);
	}

	@Test void allIgnoredIsNotDone() {
		GatherList l = list();
		l.toggleIgnored(RAIL); l.toggleIgnored(STONE);
		assertFalse(l.check(Map.of(), Count.BOTH));
	}

	@Test void doneStaysDoneWhileBuilding() {
		GatherList l = list();
		assertFalse(l.check(Map.of(STONE, 72), Count.BOTH));
		assertTrue(l.check(Map.of(STONE, 72, RAIL, 21), Count.BOTH));
		assertFalse(l.check(Map.of(), Count.BOTH));               // announced only once
		assertTrue(l.done);
		assertTrue(l.rows(Map.of(), Count.BOTH).stream().allMatch(r -> r.missing() == 0));
	}

	@Test void tickedCountsAsGathered() {
		GatherList l = list();
		l.toggleTicked(RAIL);
		assertTrue(l.check(Map.of(STONE, 100), Count.BOTH));
	}

	@Test void changedSchematicReopensButKeepsIgnored() {
		GatherList l = list();
		l.toggleIgnored(RAIL);
		l.check(Map.of(STONE, 72), Count.BOTH);
		l.setNeed(Map.of(STONE, 72, RAIL, 21));
		assertTrue(l.done);
		l.setNeed(Map.of(STONE, 80, RAIL, 21));
		assertFalse(l.done);
		assertTrue(l.ignored.contains(RAIL));
	}

	@Test void survivesRestart(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("x").resolve(Store.fileName("192.168.1.2:25565"));
		Store s = Store.load(f);
		GatherList l = s.select("farm.litematic");
		l.setNeed(Map.of(STONE, 72)); l.toggleIgnored(STONE);
		l.chests.put(Store.chestKey("minecraft:overworld", 1, -2, 3), Map.of(STONE, 4));
		s.save();
		GatherList b = Store.load(f).selected();
		assertEquals(Map.of(STONE, 72), b.need);
		assertTrue(b.ignored.contains(STONE));
		assertEquals(4, b.chests.get("minecraft:overworld 1 -2 3").get(STONE));
	}

	@Test void brokenFileIsKept(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("w.json");
		Files.writeString(f, "{not json");
		assertTrue(Store.load(f).data.lists.isEmpty());
		assertTrue(Files.exists(dir.resolve("w.json.broken")));
	}
}
