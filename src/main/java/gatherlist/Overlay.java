package gatherlist;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/** What is still missing, at the bottom right; at the left while a container is open, because JEI is on the right. */
final class Overlay {
	private static final int MAX = 12, ROW = 11;
	private record Line(ItemStack icon, String text, int color) {}
	private Overlay() {}

	static void hud(GuiGraphicsExtractor g) {
		if (Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>) return;
		draw(g, true, g.guiWidth() / 2 - 100);     // beside the hotbar, never over it
	}

	static void beside(GuiGraphicsExtractor g, int space) { draw(g, false, space - 4); }

	private static List<Line> lines(GatherList l) {
		List<Line> out = new ArrayList<>();
		String name = Schematics.name(l.file);
		if (l.done) { out.add(new Line(null, "✔ " + name + ": everything gathered", 0xFF55FF55)); return out; }
		List<GatherList.Row> missing = GatherListMod.rows.stream().filter(r -> r.missing() > 0).toList();
		out.add(new Line(null, name + ": " + missing.size() + " missing", 0xFFFFAA00));
		if (l.chests.isEmpty() && GatherListMod.settings.count == GatherList.Count.CHESTS) out.add(new Line(null, "Open a chest and mark it as project chest", 0xFFAAAAAA));
		for (GatherList.Row r : missing.subList(0, Math.min(MAX, missing.size()))) {
			ItemStack s = Items.stack(r.item());
			String text = s.getHoverName().getString() + "  " + Stacks.format(r.missing(), s.getMaxStackSize());
			boolean enough = r.carried() >= r.missing();
			if (r.carried() > 0) text += "  §7you have " + r.carried();
			out.add(new Line(s, text, enough ? 0xFF55FF55 : 0xFFFFFFFF));
		}
		if (missing.size() > MAX) out.add(new Line(null, "+ " + (missing.size() - MAX) + " more", 0xFFAAAAAA));
		return out;
	}

	private static void draw(GuiGraphicsExtractor g, boolean right, int space) {
		GatherList l = GatherListMod.list();
		if (l == null || !GatherListMod.settings.overlay || space < 40) return;
		Font font = Minecraft.getInstance().font;
		List<Line> lines = lines(l);
		int w = 0, h = lines.size() * ROW + 3;
		for (Line n : lines) w = Math.max(w, font.width(n.text) + (n.icon == null ? 6 : 18));
		float k = Math.min(1, (float) space / w);
		g.pose().pushMatrix();
		g.pose().translate(right ? g.guiWidth() - w * k - 2 : 2, g.guiHeight() - h * k - 2);
		g.pose().scale(k, k);
		g.fill(0, 0, w, h, 0x90000000);
		int y = 3;
		for (Line n : lines) {
			if (n.icon != null) {
				g.pose().pushMatrix();
				g.pose().translate(3, y - 1);
				g.pose().scale(0.625f, 0.625f);
				g.item(n.icon, 0, 0);
				g.pose().popMatrix();
			}
			g.text(font, n.text, n.icon == null ? 3 : 15, y, n.color);
			y += ROW;
		}
		g.pose().popMatrix();
	}
}
