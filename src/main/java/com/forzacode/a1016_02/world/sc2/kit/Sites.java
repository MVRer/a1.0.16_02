package com.forzacode.a1016_02.world.sc2.kit;

import com.forzacode.a1016_02.core.GameClock;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.gen.Hash;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;

/**
 * Round 4's rules for when and where a place may stand (docs/SELF_CREATED_2_R4.md, D-125 to D-129, "A site's states"),
 * as plain functions of their inputs: the world's clock, the size classes' distances, a site's arrival hour, and what
 * a site becomes when its start chunk generates. {@link Decided} keeps each site's state; {@link Sc2Structure} asks
 * these when it decides and when the start chunk generates.
 */
public final class Sites {
	private Sites() {
	}

	/**
	 * A site's state (the doc's five). Only {@link #DEFERRED}, {@link #BUILT} and {@link #REFUSED} of a made decision are
	 * saved ({@link #code}); a made decision with none is {@link #PENDING}.
	 */
	public enum State {
		/** 1. Nobody asked yet. */
		UNDECIDED,
		/** 2. Decided (made, with its class and arrival hour), its start chunk not generated yet: invisible. */
		PENDING,
		/** 3. Its start chunk generated before its hour (or with the clock shut): no start; only an arrival can build it. */
		DEFERRED,
		/** 4. Built by worldgen or by an arrival: known. */
		BUILT,
		/** 5. Refused for good (by its siting, or an arrival's permanent refusal, or a huge one deferred: {@link #mayArrive}). */
		REFUSED;

		/** Its saved form (0 for the states never saved). */
		public int code() {
			return switch (this) {
				case DEFERRED -> 1;
				case BUILT -> 2;
				case REFUSED -> 3;
				default -> 0;
			};
		}

		/** The state saved as {@code code}, or null. */
		public static @Nullable State ofCode(long code) {
			return code == 1 ? DEFERRED : code == 2 ? BUILT : code == 3 ? REFUSED : null;
		}
	}

	/** The world's played hours (D-126): {@link GameClock}'s world clock (only while a participant is online), in real hours. */
	public static double hours(MinecraftServer server) {
		return hoursOf(GameClock.playTicks(server), ModConfig.realTicks(3600));
	}

	/** Play ticks as hours of {@code hourTicks} each (dev fast mode's hour is shorter). */
	public static double hoursOf(long playTicks, long hourTicks) {
		return playTicks / (double) Math.max(1, hourTicks);
	}

	/** True if the clock is open (D-126): the stage at least Traces and the played hours at least {@code a}. */
	public static boolean open(Sc34Config config, Stage stage, double hours) {
		return stage.level() >= Stage.TRACES.level() && hours >= config.openHours;
	}

	/** The distance from ({@code x}, {@code z}) to the nearest point of the box, across x and z (0 inside it). */
	public static double distance(BoundingBox box, int x, int z) {
		int dx = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
		int dz = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
		return Math.sqrt((double) dx * dx + (double) dz * dz);
	}

	/** The box's distance from the world spawn or the origin, whichever is nearer (what a class's least distance is held to). */
	public static double distance(BoundingBox box, BlockPos spawn) {
		return Math.min(distance(box, spawn.getX(), spawn.getZ()), distance(box, 0, 0));
	}

	/** The largest class that may stand at this distance (from the spawn and the origin), or null if none may. */
	public static @Nullable SizeClass largest(Sc34Config config, double distance) {
		SizeClass out = null;
		for (SizeClass size : SizeClass.values()) {
			if (distance >= config.minDistance(size)) {
				out = SizeClass.max(out, size);
			}
		}
		return out;
	}

	/**
	 * The largest class a box this far round ({@code x}, {@code z}) may take ({@code reach} blocks each way): for a siting
	 * choosing its size before it has a box. Null if none may.
	 */
	public static @Nullable SizeClass largestAround(Sc34Config config, BlockPos spawn, int x, int z, int reach) {
		return largest(config, distance(new BoundingBox(x - reach, 0, z - reach, x + reach, 0, z + reach), spawn));
	}

	/** How near the spawn a site stands in its class's band (D-129): 1 at the near edge, 0 at the far edge and beyond. */
	public static double nearness(Sc34Config config, SizeClass size, double spawnDistance) {
		double near = config.minDistance(size);
		double far = config.bandFar(size);
		return Math.clamp((far - spawnDistance) / (far - near), 0.0, 1.0);
	}

	/** The hash of a site's seed in [0, 1) the arrival hour spreads by. */
	public static double hash(long seed) {
		return Hash.unit(Hash.of(seed, 0x5C34A11L));
	}

	/**
	 * A site's arrival hour (D-128, D-129), fixed when it is decided: {@code earliest(class) + spread * (hashShare * r +
	 * nearShare * n)}, {@code r} {@link #hash} of its seed, {@code n} its {@link #nearness} by its box's distance from the
	 * spawn.
	 */
	public static double hour(Sc34Config config, SizeClass size, long seed, double spawnDistance) {
		return config.earliestHours(size) + config.spreadHours * (config.hashShare * hash(seed) + config.nearShare * nearness(config, size, spawnDistance));
	}

	/**
	 * What a pending site becomes when its start chunk generates (state 2 to 3, 4 or 5): built iff the clock is open and
	 * its hour has come; else deferred, or refused for good if it may never arrive: huge always (the orchestrator's ruling
	 * 9 after the spike: worldgen-only), large unless {@code h} lets it.
	 */
	public static State atGeneration(Sc34Config config, SizeClass size, double arrival, boolean open, double hours) {
		if (open && hours >= arrival) {
			return State.BUILT;
		}
		return mayArrive(config, size) ? State.DEFERRED : State.REFUSED;
	}

	/** True if a site of this class may be built at runtime (an arrival, R4-1): small and medium, large if {@code h}; never huge. */
	public static boolean mayArrive(Sc34Config config, SizeClass size) {
		return size == SizeClass.HUGE ? false : !size.big() || config.largeMayArrive;
	}
}
