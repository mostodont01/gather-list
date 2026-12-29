package gatherlist;

/** Item counts as text, the way Litematica writes them. */
public final class Stacks {
	private Stacks() {}

	/** 159 with stacks of 64 -> "159 (2 x 64 + 31)". Below one stack: just the number. */
	public static String format(int count, int max) {
		if (max <= 1 || count < max) return Integer.toString(count);
		int stacks = count / max, rest = count % max;
		return count + " (" + stacks + " x " + max + (rest > 0 ? " + " + rest : "") + ")";
	}
}
