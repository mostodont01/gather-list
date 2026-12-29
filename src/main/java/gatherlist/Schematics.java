package gatherlist;

import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.materials.MaterialListEntry;
import fi.dy.masa.litematica.materials.MaterialListUtils;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The only place that talks to Litematica. */
final class Schematics {
	private static final String EXT = ".litematic";
	private Schematics() {}

	/** All schematics as paths relative to Litematica's folder. */
	static List<String> all() {
		Path base = DataManager.getSchematicsBaseDirectory();
		try (Stream<Path> s = Files.walk(base)) {
			return s.filter(p -> p.toString().endsWith(EXT)).map(p -> base.relativize(p).toString().replace('\\', '/')).sorted(String.CASE_INSENSITIVE_ORDER).toList();
		} catch (IOException | java.io.UncheckedIOException e) {
			GatherListMod.LOG.warn("Cannot list schematics in {}", base, e);
			return List.of();
		}
	}

	static String name(String file) { return file.substring(file.lastIndexOf('/') + 1).replace(EXT, ""); }

	static String title(GatherList l) { return name(l.file) + l.partsLabel(); }

	/** Reads the materials again if the file or the chosen parts changed. @return false if it cannot be read. */
	static boolean refresh(GatherList list) {
		Path f = DataManager.getSchematicsBaseDirectory().resolve(list.file);
		try {
			long time = Files.getLastModifiedTime(f).toMillis();
			if (time == list.fileTime && !list.parts.isEmpty()) return true;
			LitematicaSchematic s = LitematicaSchematic.createFromFile(f.getParent(), f.getFileName().toString());
			if (s == null) return false;
			Map<String, List<String>> parts = GatherList.groupParts(s.getAreas().keySet());
			list.parts = new LinkedHashSet<>(parts.keySet());
			list.partsOff.retainAll(list.parts);
			List<String> regions = parts.entrySet().stream().filter(e -> list.uses(e.getKey())).flatMap(e -> e.getValue().stream()).toList();
			list.setNeed(regions.isEmpty() ? Map.of() : materials(s, regions));
			list.fileTime = time;
			return true;
		} catch (IOException e) {
			return false;               // deleted or moved: the saved list still works
		}
	}

	private static Map<String, Integer> materials(LitematicaSchematic s, List<String> regions) {
		Map<String, Integer> need = new LinkedHashMap<>();
		for (MaterialListEntry e : MaterialListUtils.createMaterialListFor(s, regions)) need.merge(Items.id(e.getStack()), e.getCountTotal(), Integer::sum);
		return need;
	}
}
