package gatherlist;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** All lists of one world or server, in one json file. */
public final class Store {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	public static final class Data {
		public String selected = "";
		/** Key: path of the schematic, relative to the schematics folder. */
		public Map<String, GatherList> lists = new LinkedHashMap<>();
	}

	/** For all worlds. */
	public static final class Settings {
		public boolean overlay = true;
		public GatherList.Count count = GatherList.Count.CHESTS;
	}

	public final Path path;
	public Data data;

	private Store(Path path, Data data) { this.path = path; this.data = data; }

	public static Store load(Path path) throws IOException {
		Data d = read(path, Data.class);
		return new Store(path, d != null && d.lists != null ? d : new Data());
	}

	public void save() throws IOException { write(path, data); }

	public static Settings loadSettings(Path path) throws IOException {
		Settings s = read(path, Settings.class);
		if (s == null) s = new Settings();
		if (s.count == null) s.count = GatherList.Count.CHESTS;
		return s;
	}

	/** null if there is none. An unreadable file is kept as .broken, never overwritten. */
	private static <T> T read(Path path, Class<T> type) throws IOException {
		if (!Files.exists(path)) return null;
		try {
			return GSON.fromJson(Files.readString(path), type);
		} catch (JsonParseException e) {
			Files.move(path, path.resolveSibling(path.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			return null;
		}
	}

	public static void write(Path path, Object data) throws IOException {
		Files.createDirectories(path.getParent());
		Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(data));
		Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
	}

	public GatherList selected() { return data.lists.get(data.selected); }

	public GatherList select(String file) {
		GatherList l = data.lists.computeIfAbsent(file, f -> new GatherList());
		l.file = file;
		data.selected = file;
		return l;
	}

	public static String chestKey(String dimension, int x, int y, int z) { return dimension + " " + x + " " + y + " " + z; }

	/** Safe file name for a server address or world folder. */
	public static String fileName(String world) { return world.replaceAll("[^A-Za-z0-9._-]", "_") + ".json"; }
}
