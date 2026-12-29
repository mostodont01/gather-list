package gatherlist;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GatherListMod implements ClientModInitializer {
	static final Logger LOG = LoggerFactory.getLogger("gather_list");
	static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("gather-list");
	public static KeyMapping openKey, overlayKey;

	static Store.Settings settings = new Store.Settings();
	/** null while not in a world. */
	static Store store;
	static Map<String, Integer> inventory = Map.of();
	/** What the menu and the overlay show. Recounted twice a second and after every click. */
	static List<GatherList.Row> rows = List.of();
	private static String world;
	private static boolean dirty;
	private static int ticks;

	@Override public void onInitializeClient() {
		try { settings = Store.loadSettings(DIR.resolve("settings.json")); } catch (IOException e) { LOG.error("Cannot read the settings", e); }
		KeyMapping.Category cat = KeyMapping.Category.register(id("main"));
		openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gather_list.open", InputConstants.KEY_J, cat));
		overlayKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.gather_list.overlay", InputConstants.UNKNOWN.getValue(), cat));
		ClientTickEvents.END_CLIENT_TICK.register(GatherListMod::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("overlay"), Overlay::hud);
		ProjectChests.register();
	}

	static Identifier id(String path) { return Identifier.fromNamespaceAndPath("gather_list", path); }

	static GatherList list() { return store == null ? null : store.selected(); }

	private static void tick(Minecraft mc) {
		String now = mc.player == null || mc.level == null ? null : worldName(mc);
		if (!java.util.Objects.equals(now, world)) {
			save();
			store = null; world = now; rows = List.of();
			if (now != null) {
				try { store = Store.load(DIR.resolve("worlds").resolve(Store.fileName(now))); } catch (IOException e) { LOG.error("Cannot read the lists of {}", now, e); }
				if (list() != null) Schematics.refresh(list());
			}
		}
		if (store == null) return;
		while (openKey.consumeClick()) if (mc.gui.screen() == null) mc.gui.setScreen(new ListScreen(list() == null));
		while (overlayKey.consumeClick()) toggleOverlay();
		ProjectChests.tick(mc);
		if (++ticks % 10 == 0) recount(mc);
		if (ticks % 40 == 0) save();
	}

	static void recount(Minecraft mc) {
		GatherList l = list();
		if (l == null || mc.player == null) { rows = List.of(); return; }
		inventory = Items.inventory(mc.player.getInventory());
		if (l.check(inventory, settings.count)) {
			mc.player.sendSystemMessage(Component.literal("§a✔ Everything for " + Schematics.name(l.file) + " is gathered."));
			changed();
		}
		rows = l.rows(inventory, settings.count);
	}

	/** After a change by the player: save soon and show it now. */
	static void changed() { dirty = true; }

	static void toggleOverlay() { settings.overlay = !settings.overlay; saveSettings(); }

	static void nextCount() { settings.count = settings.count.next(); saveSettings(); }

	private static void saveSettings() {
		try { Store.write(DIR.resolve("settings.json"), settings); } catch (IOException e) { LOG.error("Cannot save the settings", e); }
	}

	static void save() {
		if (!dirty || store == null) return;
		try { store.save(); dirty = false; } catch (IOException e) { LOG.error("Cannot save {}", store.path, e); }
	}

	private static String worldName(Minecraft mc) {
		if (mc.getSingleplayerServer() != null) return "world_" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
		return mc.getCurrentServer() != null ? "server_" + mc.getCurrentServer().ip : "unknown";
	}
}
