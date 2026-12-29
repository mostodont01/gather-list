package gatherlist;

import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Chests marked for the selected list. The client only knows what is inside while a chest is open, so that is remembered. */
final class ProjectChests {
	private static final int WIDTH = 66;
	private static BlockPos clicked;
	/** The block behind the open container screen. */
	private static BlockPos open;
	private static int openMenu = -1, age;
	private ProjectChests() {}

	static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> { if (level.isClientSide()) clicked = hit.getBlockPos().immutable(); return InteractionResult.PASS; });
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> { if (level.isClientSide()) clicked = null; return InteractionResult.PASS; });
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> s) || GatherListMod.list() == null) return;
			ScreenEvents.afterExtract(screen).register((sc, g) -> Overlay.beside(g, (sc.width - 176) / 2));
			AbstractContainerMenu menu = s.getMenu();
			if (!supported(menu)) return;
			if (openMenu != menu.containerId) {               // not when the window was only resized
				open = clicked; clicked = null; openMenu = menu.containerId; age = 0;
			}
			if (open == null || mc.level == null || mc.level.getBlockState(open).getBlock() instanceof EnderChestBlock) return;
			Button b = Button.builder(label(mc.level), x -> { toggle(mc.level, menu); x.setMessage(label(mc.level)); GatherListMod.recount(mc); })
				.bounds((w - 176) / 2 + 176 - WIDTH - 5, (h - height(menu)) / 2 + 3, WIDTH, 12)
				.tooltip(Tooltip.create(Component.literal("Project chest: what is inside counts as gathered for " + Schematics.name(GatherListMod.list().file)))).build();
			Screens.getWidgets(screen).add(b);
			ScreenEvents.remove(screen).register(x -> { if (age >= 2 && GatherListMod.list() != null) remember(mc.level, menu); openMenu = -1; open = null; });
		});
	}

	private static boolean supported(AbstractContainerMenu m) { return m instanceof ChestMenu || m instanceof ShulkerBoxMenu || m instanceof HopperMenu || m instanceof DispenserMenu; }

	private static int height(AbstractContainerMenu m) {
		return m instanceof ChestMenu c ? 114 + c.getRowCount() * 18 : m instanceof HopperMenu ? 133 : m instanceof ShulkerBoxMenu ? 167 : 166;
	}

	private static Component label(Level level) { return Component.literal(marked(level) ? "§aProject ✔" : "Project: no"); }

	private static String key(Level level, BlockPos p) { return Store.chestKey(level.dimension().identifier().toString(), p.getX(), p.getY(), p.getZ()); }

	/** The other half of a double chest, or the same position. */
	private static BlockPos other(Level level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		return s.getBlock() instanceof ChestBlock && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE ? ChestBlock.getConnectedBlockPos(p, s) : p;
	}

	private static boolean marked(Level level) {
		var c = GatherListMod.list().chests;
		return c.containsKey(key(level, open)) || c.containsKey(key(level, other(level, open)));
	}

	private static void toggle(Level level, AbstractContainerMenu menu) {
		if (marked(level)) forget(level); else put(level, Items.container(menu));
		GatherListMod.changed();
	}

	private static void forget(Level level) {
		var c = GatherListMod.list().chests;
		c.remove(key(level, open)); c.remove(key(level, other(level, open)));
	}

	/** One entry per chest, also when two single ones were joined after marking. */
	private static void put(Level level, Map<String, Integer> items) {
		forget(level);
		BlockPos o = other(level, open);
		GatherListMod.list().chests.put(key(level, open.compareTo(o) <= 0 ? open : o), items);
	}

	private static void remember(Level level, AbstractContainerMenu menu) {
		if (level == null || open == null || !marked(level)) return;
		var c = GatherListMod.list().chests;
		var items = Items.container(menu);
		if (items.equals(c.get(key(level, open))) || items.equals(c.get(key(level, other(level, open))))) return;
		put(level, items);
		GatherListMod.changed();
	}

	static void tick(Minecraft mc) {
		Screen screen = mc.gui.screen();
		if (screen instanceof AbstractContainerScreen<?> s && openMenu == s.getMenu().containerId && GatherListMod.list() != null) {
			if (++age >= 2) remember(mc.level, s.getMenu());     // the items arrive just after the screen
		}
		if (mc.level.getGameTime() % 20 == 0 && GatherListMod.list() != null) forgetBroken(mc.level);
	}

	/** A marked chest that is gone no longer counts. Only looks at loaded chunks. */
	private static void forgetBroken(Level level) {
		String dim = level.dimension().identifier() + " ";
		boolean gone = GatherListMod.list().chests.keySet().removeIf(k -> {
			if (!k.startsWith(dim)) return false;
			String[] a = k.substring(dim.length()).split(" ");
			BlockPos p = new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
			BlockState s = level.isLoaded(p) ? level.getBlockState(p) : null;
			return s != null && !s.is(Blocks.VOID_AIR) && !s.hasBlockEntity();
		});
		if (gone) GatherListMod.changed();
	}
}
