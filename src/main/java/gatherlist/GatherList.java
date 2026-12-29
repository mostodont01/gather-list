package gatherlist;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The saved list of one schematic. No Minecraft classes here: items are ids like "minecraft:stone". */
public final class GatherList {
	public enum State { MISSING, GATHERED, TICKED, IGNORED }
	/** What counts as gathered. */
	public enum Count {
		CHESTS("chests only"), BOTH("chests + inventory"), INVENTORY("inventory only");
		public final String label;
		Count(String label) { this.label = label; }
		public Count next() { return values()[(ordinal() + 1) % values().length]; }
	}
	/** have: what counts. carried: in the inventory but not counted (only with {@link Count#CHESTS}). */
	public record Row(String item, int need, int have, int carried, State state) {
		public int missing() { return state == State.MISSING ? need - have : 0; }
	}

	public String file = "";
	public long fileTime;
	public Map<String, Integer> need = new LinkedHashMap<>();
	public Set<String> ignored = new LinkedHashSet<>();
	/** Marked as gathered by hand, whatever the counts say. */
	public Set<String> ticked = new LinkedHashSet<>();
	/** Everything was gathered once. Counting stops, so building does not make the list grow again. */
	public boolean done;
	/** Key: see {@link Store#chestKey}. Value: what was inside when it was last open. */
	public Map<String, Map<String, Integer>> chests = new LinkedHashMap<>();

	/** The schematic was (re)loaded. Ignored and ticked items stay; the list only reopens if the materials changed. */
	public void setNeed(Map<String, Integer> materials) {
		if (need.equals(materials)) return;
		need = new LinkedHashMap<>(materials);
		done = false;
	}

	public void toggleIgnored(String item) {
		if (!ignored.remove(item)) ignored.add(item);
		else done = false;
	}

	public void toggleTicked(String item) {
		if (!ticked.remove(item)) ticked.add(item);
		else done = false;
	}

	private Map<String, Integer> have(Map<String, Integer> inventory, Count count) {
		Map<String, Integer> all = new LinkedHashMap<>(count == Count.CHESTS ? Map.of() : inventory);
		if (count != Count.INVENTORY) for (Map<String, Integer> chest : chests.values()) chest.forEach((item, n) -> all.merge(item, n, Integer::sum));
		return all;
	}

	/** Missing first (most missing on top), then gathered, then ignored. */
	public List<Row> rows(Map<String, Integer> inventory, Count count) {
		Map<String, Integer> have = have(inventory, count);
		List<Row> rows = new ArrayList<>();
		need.forEach((item, n) -> {
			int h = have.getOrDefault(item, 0);
			State s = ignored.contains(item) ? State.IGNORED : ticked.contains(item) ? State.TICKED : done || h >= n ? State.GATHERED : State.MISSING;
			rows.add(new Row(item, n, h, count == Count.CHESTS ? inventory.getOrDefault(item, 0) : 0, s));
		});
		rows.sort((a, b) -> {
			int c = Integer.compare(order(a), order(b));
			if (c == 0) c = Integer.compare(b.missing(), a.missing());
			if (c == 0) c = Integer.compare(b.need(), a.need());
			return c != 0 ? c : a.item().compareTo(b.item());
		});
		return rows;
	}

	private static int order(Row r) { return switch (r.state()) { case MISSING -> 0; case GATHERED, TICKED -> 1; case IGNORED -> 2; }; }

	/** @return true if this check completed the list. A list with everything ignored is not "done". */
	public boolean check(Map<String, Integer> inventory, Count count) {
		if (done) return false;
		boolean any = false;
		for (Row r : rows(inventory, count)) {
			if (r.state() == State.MISSING) return false;
			any |= r.state() != State.IGNORED;
		}
		return done = any;
	}
}
