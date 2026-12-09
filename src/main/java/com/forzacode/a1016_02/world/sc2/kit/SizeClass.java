package com.forzacode.a1016_02.world.sc2.kit;

import org.jspecify.annotations.Nullable;

/**
 * A place's size class (docs/SELF_CREATED_2_R4.md, D-128): the bigger, the farther from the spawn and the later it may
 * arrive ({@link Sc34Config}'s tables, in this order). Each kind's {@link Shape#sizeClass} maps its sizes and forms:
 * <ul>
 *   <li>small: 16 at 63, 20 at 64, 17's notch form (its version 2 shape, no well);</li>
 *   <li>medium: 16 at 95, 16d at 63 and 95, 17 (the well), 18, 20 at 96 and 128;</li>
 *   <li>large: 16 and 16d at 127, 20 at 192, 19;</li>
 *   <li>huge: 16 and 16d at 191.</li>
 * </ul>
 * Saved by its ordinal plus one in a decision's record (0: none); never reorder.
 */
public enum SizeClass {
	SMALL, MEDIUM, LARGE, HUGE;

	private static final SizeClass[] ALL = values();

	/** The class saved as {@code code} ({@link #code}), or null for 0 or an unknown one. */
	public static @Nullable SizeClass ofCode(int code) {
		return code >= 1 && code <= ALL.length ? ALL[code - 1] : null;
	}

	/** Its saved form: its ordinal plus one (0 is none). */
	public static int code(@Nullable SizeClass size) {
		return size == null ? 0 : size.ordinal() + 1;
	}

	/** The larger of two (null counts as none). */
	public static @Nullable SizeClass max(@Nullable SizeClass a, @Nullable SizeClass b) {
		if (a == null) {
			return b;
		}
		return b == null || a.ordinal() >= b.ordinal() ? a : b;
	}

	/** True if this class may stand where {@code largest} is the largest allowed (null: none may). */
	public boolean within(@Nullable SizeClass largest) {
		return largest != null && ordinal() <= largest.ordinal();
	}

	/** True for the large and huge classes (far from home; huge is worldgen-only, large arrives with {@code sc34 h}: {@code Sites.mayArrive}). */
	public boolean big() {
		return this == LARGE || this == HUGE;
	}
}
