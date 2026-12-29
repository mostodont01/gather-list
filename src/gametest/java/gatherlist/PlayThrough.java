package gatherlist;

import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.litematica.data.DataManager;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;

/** Plays through the whole mod in a real client. */
public final class PlayThrough implements FabricClientGameTest {
	private static final String STONE = "minecraft:stone", TILES = "minecraft:deepslate_tiles", RAIL = "minecraft:powered_rail";

	private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

	private static GatherList.Row row(ClientGameTestContext c, String item) {
		return c.computeOnClient(mc -> { GatherListMod.recount(mc); return GatherListMod.rows.stream().filter(r -> r.item().equals(item)).findFirst().orElseThrow(); });
	}

	/** Clicks the row of an item in the open menu. */
	private static void click(ClientGameTestContext c, String item, int button) {
		double[] at = c.computeOnClient(mc -> {
			int i = 0;
			while (!GatherListMod.rows.get(i).item().equals(item)) i++;
			double s = mc.getWindow().getGuiScale();
			return new double[] {mc.getWindow().getGuiScaledWidth() / 2.0 * s, (52 + i * 18 + 8) * s};
		});
		c.getInput().setCursorPos(at[0], at[1]);
		c.waitTick();
		c.getInput().pressMouse(button);
		c.waitTick();
	}

	/** Clicks row i of the open menu. */
	private static void clickRow(ClientGameTestContext c, int i, int button) {
		double[] at = c.computeOnClient(mc -> { double s = mc.getWindow().getGuiScale(); return new double[] {mc.getWindow().getGuiScaledWidth() / 2.0 * s, (52 + i * 18 + 8) * s}; });
		c.getInput().setCursorPos(at[0], at[1]);
		c.waitTick();
		c.getInput().pressMouse(button);
		c.waitTicks(2);
	}

	private static void openChest(ClientGameTestContext c, TestSingleplayerContext w) {
		w.getServer().runCommand("tp @a 0.5 100 0.5 0 40");
		c.waitTicks(10);
		c.getInput().lookAt(new BlockPos(0, 100, 2));
		c.waitTick();
		c.getInput().pressKey(o -> o.keyUse);
		c.waitForScreen(ContainerScreen.class);
		c.waitTicks(5);
	}

	@Override public void runTest(ClientGameTestContext c) {
		try {
			Path dir = c.computeOnClient(mc -> DataManager.getSchematicsBaseDirectory());
			Files.createDirectories(dir);
			try (var in = PlayThrough.class.getResourceAsStream("/test-farm.litematic")) { Files.write(dir.resolve("test-farm.litematic"), in.readAllBytes()); }
			var open = c.computeOnClient(mc -> GatherListMod.openKey);
			TestWorldSave save;
			try (TestSingleplayerContext w = c.worldBuilder().create()) {
				save = w.getWorldSave();
				var s = w.getServer();
				s.runCommand("gamemode survival @a");
				s.runCommand("fill -3 99 -3 5 99 5 minecraft:stone");
				s.runCommand("setblock 0 100 2 minecraft:chest[facing=north,type=left]");
				s.runCommand("setblock 1 100 2 minecraft:chest[facing=north,type=right]");
				s.runCommand("tp @a 0.5 100 0.5 0 40");
				c.waitTicks(20);

				// pick the schematic
				c.getInput().pressKey(open);
				c.waitForScreen(ListScreen.class);
				c.waitTicks(3);
				c.takeScreenshot("1-choose");
				double k = c.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
				double mid = c.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth() / 2.0);
				c.getInput().setCursorPos(mid * k, 60 * k);
				c.waitTick();
				c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
				c.waitTicks(3);
				check(c.computeOnClient(mc -> GatherListMod.list() != null), "the click chose the schematic");
				check(row(c, STONE).need() == 77 && row(c, TILES).need() == 159 && row(c, RAIL).need() == 21, "materials from Litematica");
				System.out.println("GATHER materials " + c.computeOnClient(mc -> GatherListMod.list().need));

				// only a part of the schematic: Machine, or Storage (two pieces)
				check(c.computeOnClient(mc -> java.util.List.copyOf(GatherListMod.list().parts)).size() == 2, "two parts, the pieces are merged");
				c.clickScreenButton("Parts: all");
				c.waitTicks(3);
				int storage = c.computeOnClient(mc -> java.util.List.copyOf(GatherListMod.list().parts).indexOf("Storage"));
				clickRow(c, storage, InputConstants.MOUSE_BUTTON_RIGHT);
				c.takeScreenshot("1b-parts");
				check(c.computeOnClient(mc -> GatherListMod.list().need).equals(Map.of("minecraft:chest", 3, STONE, 5)), "only the storage: " + c.computeOnClient(mc -> GatherListMod.list().need));
				clickRow(c, storage, InputConstants.MOUSE_BUTTON_LEFT);
				check(c.computeOnClient(mc -> GatherListMod.list().need).size() == 2, "the last part cannot be switched off");
				c.clickScreenButton("Back to the list");
				c.waitTicks(3);
				c.takeScreenshot("1c-only-storage");
				c.clickScreenButton("Parts: 1 of 2");
				c.waitTicks(3);
				clickRow(c, 1 - storage, InputConstants.MOUSE_BUTTON_LEFT);
				check(row(c, STONE).need() == 77, "both parts: " + row(c, STONE));
				clickRow(c, storage, InputConstants.MOUSE_BUTTON_LEFT);      // Machine only, for the rest of the test
				c.clickScreenButton("Back to the list");
				c.waitTicks(3);
				check(row(c, STONE).need() == 72, "only the machine");

				// ignore, tick
				click(c, "minecraft:oak_log", InputConstants.MOUSE_BUTTON_LEFT);
				check(row(c, "minecraft:oak_log").state() == GatherList.State.IGNORED, "left click ignores");
				click(c, "minecraft:piston", InputConstants.MOUSE_BUTTON_RIGHT);
				check(row(c, "minecraft:piston").state() == GatherList.State.TICKED, "right click ticks");
				c.waitTicks(3);
				c.takeScreenshot("2-list");
				c.getInput().pressKey(open);
				c.waitFor(mc -> mc.gui.screen() == null);

				// chests only: what is carried does not count yet
				s.runCommand("give @a minecraft:stone 100");
				c.waitTicks(15);
				check(row(c, STONE).missing() == 72 && row(c, STONE).carried() == 100, "carried stone is only shown");
				c.takeScreenshot("3-overlay");

				// project chest (double), with a shulker box inside
				s.runCommand("item replace block 0 100 2 container.0 with minecraft:stone 40");
				s.runCommand("item replace block 1 100 2 container.0 with minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:powered_rail\",count:21}}]]");
				openChest(c, w);
				check(row(c, STONE).missing() == 72, "an unmarked chest does not count");
				c.takeScreenshot("4-chest");
				c.clickScreenButton("Project: no");
				c.waitTicks(3);
				check(row(c, STONE).missing() == 32, "marked chest counts: " + row(c, STONE));
				check(row(c, RAIL).missing() == 0, "shulker box inside counts");
				s.runCommand("item replace block 0 100 2 container.1 with minecraft:stone 12");
				c.waitTicks(5);
				check(row(c, STONE).missing() == 20, "changes while open count");
				c.takeScreenshot("5-project-chest");
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				c.waitFor(mc -> mc.gui.screen() == null);
				check(row(c, STONE).missing() == 20, "remembered after closing");

				// counting modes
				c.runOnClient(mc -> GatherListMod.nextCount());
				check(row(c, STONE).missing() == 0, "chests + inventory");
				c.runOnClient(mc -> GatherListMod.nextCount());
				check(row(c, RAIL).missing() == 21, "inventory only");
				c.runOnClient(mc -> GatherListMod.nextCount());
				c.waitTicks(3);
			}
			// restart
			try (TestSingleplayerContext w = save.open()) {
				var s = w.getServer();
				c.waitTicks(20);
				check(row(c, STONE).missing() == 20, "saved: " + row(c, STONE));
				check(row(c, "minecraft:oak_log").state() == GatherList.State.IGNORED, "ignored is saved");
				check(row(c, "minecraft:piston").state() == GatherList.State.TICKED, "ticked is saved");
				check(c.computeOnClient(mc -> GatherListMod.list().partsLabel()).equals(" › Machine"), "the chosen part is saved");

				// everything gathered -> done, and it stays done
				int i = 2;
				for (var e : c.computeOnClient(mc -> Map.copyOf(GatherListMod.list().need)).entrySet()) {
					for (int n = e.getValue() + 20; n > 0 && !e.getKey().endsWith("bucket"); n -= 64) s.runCommand("item replace block 0 100 2 container." + i++ + " with " + e.getKey() + " " + Math.min(64, n));
					if (e.getKey().endsWith("bucket")) for (int n = 0; n < e.getValue(); n++) s.runCommand("item replace block 0 100 2 container." + i++ + " with " + e.getKey());
				}
				openChest(c, w);
				c.waitTicks(15);
				check(c.computeOnClient(mc -> GatherListMod.list().done), "done: " + c.computeOnClient(mc -> GatherListMod.rows));
				c.getInput().pressKey(InputConstants.KEY_ESCAPE);
				c.waitFor(mc -> mc.gui.screen() == null);
				s.runCommand("setblock 0 100 2 minecraft:air");
				s.runCommand("setblock 1 100 2 minecraft:air");
				c.waitTicks(30);
				check(c.computeOnClient(mc -> GatherListMod.list().chests.isEmpty()), "a broken chest is forgotten");
				check(c.computeOnClient(mc -> GatherListMod.list().done), "stays done");
				c.takeScreenshot("6-done");
				c.getInput().pressKey(open);
				c.waitForScreen(ListScreen.class);
				c.waitTicks(3);
				c.takeScreenshot("7-done-list");
				c.clickScreenButton("Check again");
				c.waitTicks(3);
				check(row(c, STONE).missing() == 72, "check again reopens it");
			}
			System.out.println("GATHER everything passed");
		} catch (java.io.IOException e) { throw new RuntimeException(e); }
	}
}
