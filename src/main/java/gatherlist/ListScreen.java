package gatherlist;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The menu: the item list of the selected schematic, all schematics to pick from, or the parts of the selected one. */
public final class ListScreen extends Screen {
	private static final int ROW = 18, TOP = 52, BOTTOM = 22;
	private boolean picking, parts;
	private List<String> files = List.of();
	private EditBox search;
	private String query = "", error = "";
	private int scroll, mouseX, mouseY;

	ListScreen(boolean picking) { super(Component.literal("Gather List")); this.picking = picking; }

	@Override protected void init() {
		GatherList l = GatherListMod.list();
		int x = left(), w = (right() - x - 8) / 3;
		addRenderableWidget(Button.builder(Component.literal("Overlay: " + (GatherListMod.settings.overlay ? "§aON" : "§cOFF")), b -> { GatherListMod.toggleOverlay(); rebuildWidgets(); }).bounds(x, 24, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Count: " + GatherListMod.settings.count.label), b -> { GatherListMod.nextCount(); refresh(); }).bounds(x + w + 4, 24, w, 20).build());
		search = null;
		if (picking) {
			files = Schematics.all();
			search = new EditBox(font, x + 2 * w + 8, 24, w, 20, Component.literal("Search"));
			search.setHint(Component.literal("Search"));
			search.setValue(query);
			search.setResponder(s -> { query = s; scroll = 0; });
			addRenderableWidget(search);
		} else if (parts) {
			addRenderableWidget(Button.builder(Component.literal("Back to the list"), b -> show(false)).bounds(x + 2 * w + 8, 24, w, 20).build());
		} else {
			if (l != null && !Schematics.refresh(l)) error = "The schematic file is gone, this is the saved list";
			GatherListMod.recount(minecraft);
			addRenderableWidget(Button.builder(Component.literal("Choose schematic"), b -> show(true)).bounds(x + 2 * w + 8, 24, w, 20).build());
			if (l != null && l.done) addRenderableWidget(Button.builder(Component.literal("Check again"), b -> { l.done = false; GatherListMod.changed(); refresh(); }).bounds(right() - 80, 4, 80, 16).build());
			if (l != null && l.parts.size() > 1) {
				long on = l.parts.stream().filter(l::uses).count();
				addRenderableWidget(Button.builder(Component.literal(on == l.parts.size() ? "Parts: all" : "Parts: " + on + " of " + l.parts.size()), b -> { show(false); parts = true; rebuildWidgets(); }).bounds(right() - (l.done ? 164 : 80), 4, 80, 16).build());
			}
		}
	}

	private int left() { return Math.max(8, width / 2 - 190); }
	private int right() { return width - left(); }

	private void show(boolean pick) { picking = pick; parts = false; scroll = 0; error = ""; rebuildWidgets(); }

	private void refresh() { GatherListMod.recount(minecraft); rebuildWidgets(); }

	private List<String> shown() {
		String q = query.toLowerCase(Locale.ROOT);
		return files.stream().filter(f -> f.toLowerCase(Locale.ROOT).contains(q)).toList();
	}

	private int count() { return picking ? shown().size() : parts ? GatherListMod.list().parts.size() : GatherListMod.rows.size(); }

	/** Another choice of parts: read the materials again. The last part stays on, an empty list is of no use. */
	private void choosePart(String part, boolean only) {
		GatherList l = GatherListMod.list();
		var before = new java.util.LinkedHashSet<>(l.partsOff);
		long time = l.fileTime;
		if (only) l.onlyPart(part); else l.togglePart(part);
		l.fileTime = 0;
		error = "";
		if (l.partsOff.containsAll(l.parts)) error = "At least one part has to stay on";
		else if (!Schematics.refresh(l)) error = "The schematic file is gone, so the parts cannot be changed";
		if (!error.isEmpty()) { l.partsOff = before; l.fileTime = time; return; }
		GatherListMod.changed();
		GatherListMod.recount(minecraft);
	}

	/** Row under the mouse, or -1. */
	private int rowAt(double x, double y) {
		if (x < left() || x >= right() || y < TOP || y >= height - BOTTOM) return -1;
		int i = ((int) y - TOP + scroll) / ROW;
		return i < count() ? i : -1;
	}

	@Override public void mouseMoved(double x, double y) { mouseX = (int) x; mouseY = (int) y; super.mouseMoved(x, y); }

	@Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll = (int) Math.clamp(scroll - dy * ROW * 2, 0, Math.max(0, count() * ROW - (height - BOTTOM - TOP)));
		return true;
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		int i = rowAt(e.x(), e.y());
		if (i < 0) return false;
		if (picking) {
			if (!e.isLeftMouse()) return false;
			pick(shown().get(i));
			return true;
		}
		if (parts) {
			if (!e.isLeftMouse() && !e.isRightMouse()) return false;
			choosePart(List.copyOf(GatherListMod.list().parts).get(i), e.isRightMouse());
			return true;
		}
		GatherList l = GatherListMod.list();
		String item = GatherListMod.rows.get(i).item();
		if (e.isLeftMouse()) l.toggleIgnored(item);
		else if (e.isRightMouse()) l.toggleTicked(item);
		else return false;
		GatherListMod.changed();
		refresh();
		return true;
	}

	private void pick(String file) {
		String before = GatherListMod.store.data.selected;
		boolean isNew = !GatherListMod.store.data.lists.containsKey(file);
		GatherList l = GatherListMod.store.select(file);
		if (!Schematics.refresh(l) && l.need.isEmpty()) {
			if (isNew) GatherListMod.store.data.lists.remove(file);
			GatherListMod.store.data.selected = before;
			error = "Cannot read " + file;
			return;
		}
		GatherListMod.changed();
		show(false);
	}

	@Override public boolean keyPressed(KeyEvent e) {
		if ((search == null || !search.isFocused()) && GatherListMod.openKey.matches(e)) { onClose(); return true; }
		return super.keyPressed(e);
	}

	@Override public void removed() { GatherListMod.save(); super.removed(); }

	@Override public boolean isPauseScreen() { return false; }

	@Override public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		GatherList l = GatherListMod.list();
		String title = picking ? "Choose a schematic" : l == null ? "No schematic chosen" : parts ? "Parts of " + Schematics.name(l.file) : Schematics.title(l) + "  " + progress(GatherListMod.rows) + (l.done ? "  §a✔ all gathered" : "");
		g.text(font, title, left(), 9, 0xFFFFFFFF);
		g.enableScissor(left(), TOP, right(), height - BOTTOM);
		List<String> names = picking ? shown() : parts ? List.copyOf(l.parts) : List.of();
		int hover = rowAt(mouseX, mouseY);
		for (int i = Math.max(0, scroll / ROW); i < count(); i++) {
			int y = TOP + i * ROW - scroll;
			if (y > height - BOTTOM) break;
			g.fill(left(), y, right(), y + ROW - 1, i == hover ? 0x60FFFFFF : 0x60000000);
			if (picking) schematic(g, names.get(i), y); else if (parts) part(g, l, names.get(i), y); else item(g, GatherListMod.rows.get(i), y);
		}
		g.disableScissor();
		String help = !error.isEmpty() ? "§c" + error : picking ? "Click a schematic to make its list" : parts ? "Left click: on/off    Right click: only this part" : "Left click: ignore    Right click: tick off by hand";
		g.text(font, help, left(), height - 14, 0xFFAAAAAA);
	}

	private void schematic(GuiGraphicsExtractor g, String file, int y) {
		GatherList l = GatherListMod.store.data.lists.get(file);
		boolean selected = file.equals(GatherListMod.store.data.selected);
		g.text(font, file.replace(".litematic", "") + (l == null ? "" : "§7" + l.partsLabel()), left() + 5, y + 5, selected ? 0xFFFFAA00 : 0xFFFFFFFF);
		if (l != null) rightText(g, l.done ? "§a✔ gathered" : progress(l.rows(GatherListMod.inventory, GatherListMod.settings.count)), y, 0xFFAAAAAA);
	}

	private void part(GuiGraphicsExtractor g, GatherList l, String part, int y) {
		boolean on = l.uses(part);
		g.text(font, part, left() + 5, y + 5, on ? 0xFFFFFFFF : 0xFF777777);
		rightText(g, on ? "§a✔ in the list" : "left out", y, 0xFF777777);
	}

	private void item(GuiGraphicsExtractor g, GatherList.Row r, int y) {
		ItemStack s = Items.stack(r.item());
		g.item(s, left() + 3, y);
		String name = s.getHoverName().getString(), text;
		int color;
		switch (r.state()) {
			case IGNORED -> { color = 0xFF777777; name = "§m" + name; text = "ignored"; }
			case TICKED -> { color = 0xFF55FF55; text = "✔ ticked, " + Stacks.format(r.need(), s.getMaxStackSize()); }
			case GATHERED -> { color = 0xFF55FF55; text = "✔ " + Stacks.format(r.need(), s.getMaxStackSize()); }
			default -> {
				color = 0xFFFFFFFF;
				text = (r.carried() > 0 ? "§7you have " + r.carried() + "   §r" : "") + (r.have() > 0 ? "§7" + r.have() + " of " + r.need() + "   §r" : "") + "missing " + Stacks.format(r.missing(), s.getMaxStackSize());
			}
		}
		g.text(font, name, left() + 24, y + 5, color);
		rightText(g, text, y, color);
	}

	private void rightText(GuiGraphicsExtractor g, String text, int y, int color) { g.text(font, text, right() - 5 - font.width(text), y + 5, color); }

	/** "12/27", without the ignored ones. */
	private static String progress(List<GatherList.Row> rows) {
		long all = rows.stream().filter(r -> r.state() != GatherList.State.IGNORED).count();
		return all - rows.stream().filter(r -> r.state() == GatherList.State.MISSING).count() + "/" + all;
	}
}
