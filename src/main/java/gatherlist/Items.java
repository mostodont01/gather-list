package gatherlist;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Counting real items by id, including what is inside shulker boxes and bundles. */
final class Items {
	private Items() {}

	static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

	static ItemStack stack(String id) {
		Identifier i = Identifier.tryParse(id);
		return i == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(i));
	}

	private static void add(ItemStack stack, Map<String, Integer> to) {
		if (stack.isEmpty()) return;
		to.merge(id(stack), stack.getCount(), Integer::sum);
		var box = stack.get(DataComponents.CONTAINER);
		if (box != null) box.nonEmptyItemCopyStream().forEach(s -> add(s, to));
		var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null) bundle.itemCopies().forEach(s -> add(s, to));
	}

	static Map<String, Integer> inventory(Inventory inv) {
		Map<String, Integer> n = new LinkedHashMap<>();
		for (int i = 0; i < inv.getContainerSize(); i++) add(inv.getItem(i), n);
		return n;
	}

	/** Everything in an open container, without the player's own slots. */
	static Map<String, Integer> container(AbstractContainerMenu menu) {
		Map<String, Integer> n = new LinkedHashMap<>();
		for (Slot s : menu.slots) if (!(s.container instanceof Inventory)) add(s.getItem(), n);
		return n;
	}
}
