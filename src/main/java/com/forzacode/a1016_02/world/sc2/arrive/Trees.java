package com.forzacode.a1016_02.world.sc2.arrive;

import java.util.concurrent.CompletableFuture;
import java.util.function.LongPredicate;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;

/**
 * The vegetation an arrival's box cut (docs/SELF_CREATED_2_R4.md, "Arrivals: How"; R4-X's fourth fix): worldgen grows its
 * trees after a place stands, so it never leaves a tree's top without its trunk or leaves with no log; live, the place is
 * written into trees that stood. Once the box is written, round it ({@value #RING} blocks across, up to {@value #ABOVE}
 * over its top): the natural logs outside the box that nothing holds up any more (no ground under any of them, no log of
 * the box or past the area beside them) are taken away, then every leaf that is not persistent and has no log within
 * {@value #KEEP} through leaves (vanilla's decay distance), and the snow on what is taken. Inside the box no log is ever
 * taken (a kind may build with logs); its leaves are, as no kind writes leaves. A state machine of three steps, each
 * within a time budget a tick: the area read on the server thread (sections without logs or leaves skipped), what to take
 * worked out on a worker ({@link #plan}, plain data), then taken on the server thread.
 */
public final class Trees {
	/** How far round the box cut trees are looked for (blocks, across x and z). */
	public static final int RING = 8;
	/** How far over the box's top a cut tree's top may stand (blocks). */
	public static final int ABOVE = 24;
	/** A leaf this far or nearer from a log through leaves is held (vanilla's {@code LeavesBlock}: 7 decays). */
	public static final int KEEP = LeavesBlock.DECAY_DISTANCE - 1;

	/** What to take away: logs, then leaves (packed positions). */
	public record Cut(long[] logs, long[] leaves) {
	}

	private final ServerLevel level;
	private final BoundingBox box;
	/** Where logs and leaves may be taken: the box, {@value #RING} round it and {@value #ABOVE} over it. */
	private final BoundingBox area;
	/** What is read: the area and {@value #KEEP} more each way (the logs that hold the area's leaves). */
	private final BoundingBox read;
	private final LongOpenHashSet logs = new LongOpenHashSet();
	private final LongOpenHashSet leaves = new LongOpenHashSet();
	/** Logs with ground under them (what a tree stands on: neither air, a log, leaves nor anything replaceable). */
	private final LongOpenHashSet grounded = new LongOpenHashSet();
	private int cursor;
	private final int sectionsX;
	private final int sectionsZ;
	private final int sectionsY;
	private @Nullable CompletableFuture<Cut> planned;
	private int taken;
	private int logsTaken;
	private int leavesTaken;

	Trees(ServerLevel level, BoundingBox box) {
		this.level = level;
		this.box = box;
		this.area = new BoundingBox(box.minX() - RING, box.minY(), box.minZ() - RING, box.maxX() + RING, Math.min(level.getMaxY(), box.maxY() + ABOVE),
				box.maxZ() + RING);
		this.read = new BoundingBox(area.minX() - KEEP, Math.max(level.getMinY(), area.minY() - KEEP), area.minZ() - KEEP, area.maxX() + KEEP,
				Math.min(level.getMaxY(), area.maxY() + KEEP), area.maxZ() + KEEP);
		this.sectionsX = (read.maxX() >> 4) - (read.minX() >> 4) + 1;
		this.sectionsZ = (read.maxZ() >> 4) - (read.minZ() >> 4) + 1;
		this.sectionsY = (read.maxY() >> 4) - (read.minY() >> 4) + 1;
	}

	/** Logs taken (tree tops cut from their trunk). */
	int logsTaken() {
		return logsTaken;
	}

	/** Leaves taken (no log within {@value #KEEP}). */
	int leavesTaken() {
		return leavesTaken;
	}

	static boolean leaf(BlockState s) {
		return s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT);
	}

	/** What holds leaves: a log, as vanilla's leaves count it ({@code LeavesBlock.getOptionalDistanceAt} 0). */
	static boolean log(BlockState s) {
		return LeavesBlock.getOptionalDistanceAt(s).orElse(-1) == 0;
	}

	/** True if a tree stands on this (the block under a log): not air, a log, leaves or anything replaceable. */
	static boolean ground(BlockState s) {
		return !s.isAir() && !log(s) && !(s.getBlock() instanceof LeavesBlock) && !s.canBeReplaced();
	}

	/**
	 * One tick of it within {@code until} (wall nanoseconds): true once done. Server thread; the box's chunks and the ring
	 * round them loaded (what is not loaded is not read).
	 */
	boolean tick(long until) {
		if (planned == null) {
			if (!scan(until)) {
				return false;
			}
			long[] l = logs.toLongArray();
			long[] f = leaves.toLongArray();
			LongOpenHashSet g = grounded;
			BoundingBox b = box;
			BoundingBox a = area;
			BoundingBox r = read;
			planned = CompletableFuture.supplyAsync(() -> plan(l, f, g::contains, b, a, r), Util.backgroundExecutor());
			return false;
		}
		if (!planned.isDone()) {
			return false;
		}
		return take(planned.join(), until);
	}

	/** Reads the next sections of the area (those that may hold logs or leaves), within {@code until}. True once all are read. */
	private boolean scan(long until) {
		int total = sectionsX * sectionsZ * sectionsY;
		BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
		while (cursor < total) {
			int i = cursor++;
			int sy = (read.minY() >> 4) + i % sectionsY;
			int rest = i / sectionsY;
			int cx = (read.minX() >> 4) + rest % sectionsX;
			int cz = (read.minZ() >> 4) + rest / sectionsX;
			LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
			if (chunk == null) {
				continue;
			}
			int index = chunk.getSectionIndexFromSectionY(sy);
			if (index < 0 || index >= chunk.getSectionsCount()) {
				continue;
			}
			LevelChunkSection section = chunk.getSection(index);
			if (section.hasOnlyAir() || !section.maybeHas(s -> s.getBlock() instanceof LeavesBlock || s.is(BlockTags.LOGS))) {
				continue;
			}
			int x0 = Math.max(read.minX(), cx << 4);
			int x1 = Math.min(read.maxX(), (cx << 4) + 15);
			int z0 = Math.max(read.minZ(), cz << 4);
			int z1 = Math.min(read.maxZ(), (cz << 4) + 15);
			int y0 = Math.max(read.minY(), sy << 4);
			int y1 = Math.min(read.maxY(), (sy << 4) + 15);
			for (int y = y0; y <= y1; y++) {
				for (int x = x0; x <= x1; x++) {
					for (int z = z0; z <= z1; z++) {
						BlockState s = section.getBlockState(x & 15, y & 15, z & 15);
						if (leaf(s)) {
							leaves.add(BlockPos.asLong(x, y, z));
						} else if (log(s)) {
							long p = BlockPos.asLong(x, y, z);
							logs.add(p);
							if (ground(level.getBlockState(below.set(x, y - 1, z)))) {
								grounded.add(p);
							}
						}
					}
				}
			}
			if (System.nanoTime() > until) {
				return cursor >= total;
			}
		}
		return true;
	}

	/** Takes what {@code cut} says, within {@code until}; true once all is taken. */
	private boolean take(Cut cut, long until) {
		int all = cut.logs().length + cut.leaves().length;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos over = new BlockPos.MutableBlockPos();
		while (taken < all) {
			boolean isLog = taken < cut.logs().length;
			long at = isLog ? cut.logs()[taken] : cut.leaves()[taken - cut.logs().length];
			taken++;
			p.set(at);
			BlockState s = level.getBlockState(p);
			// A log a player placed is never taken (the player-block rule clears only 8 round the box; this reaches 24 over it).
			if (isLog ? log(s) && !com.forzacode.a1016_02.core.Services.watch().wasPlacedByPlayer(level, p) : leaf(s)) {
				level.setBlock(p, s.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				if (isLog) {
					logsTaken++;
				} else {
					leavesTaken++;
				}
				over.set(p.getX(), p.getY() + 1, p.getZ());
				if (level.getBlockState(over).is(Blocks.SNOW)) {
					level.setBlock(over, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
			if ((taken & 63) == 0 && System.nanoTime() > until) {
				return taken >= all;
			}
		}
		return true;
	}

	/**
	 * What to take, as plain data (any thread): of the {@code logs} in {@code area} and not in {@code box}, each group
	 * touching (26 neighbours) none of {@code grounded}, no log inside the box and no log at the edge of {@code read}
	 * (which may go on past it); then of the {@code leaves} in {@code area}, each farther than {@value #KEEP} through leaves
	 * (6 neighbours) from every log left.
	 */
	public static Cut plan(long[] logs, long[] leaves, LongPredicate grounded, BoundingBox box, BoundingBox area, BoundingBox read) {
		LongOpenHashSet logSet = new LongOpenHashSet(logs);
		LongOpenHashSet seen = new LongOpenHashSet();
		LongArrayList cutLogs = new LongArrayList();
		for (long start : logs) {
			if (seen.contains(start) || inside(box, start) || !inside(area, start)) {
				continue;
			}
			LongArrayList group = new LongArrayList();
			LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
			queue.enqueue(start);
			seen.add(start);
			boolean held = false;
			while (!queue.isEmpty()) {
				long p = queue.dequeueLong();
				group.add(p);
				int x = BlockPos.getX(p);
				int y = BlockPos.getY(p);
				int z = BlockPos.getZ(p);
				if (grounded.test(p) || edge(read, x, y, z)) {
					held = true;
				}
				for (int dx = -1; dx <= 1; dx++) {
					for (int dy = -1; dy <= 1; dy++) {
						for (int dz = -1; dz <= 1; dz++) {
							long q = BlockPos.asLong(x + dx, y + dy, z + dz);
							if ((dx | dy | dz) == 0 || !logSet.contains(q)) {
								continue;
							}
							if (inside(box, q) || !inside(area, q)) {
								// A log of the box (a kind's own, or a trunk it left) or past the area: held.
								held = true;
								continue;
							}
							if (seen.add(q)) {
								queue.enqueue(q);
							}
						}
					}
				}
			}
			if (!held) {
				cutLogs.addAll(group);
			}
		}
		for (int i = 0; i < cutLogs.size(); i++) {
			logSet.remove(cutLogs.getLong(i));
		}
		// The leaves' distance from the logs left, through leaves, as vanilla counts it.
		LongOpenHashSet leafSet = new LongOpenHashSet(leaves);
		Long2IntOpenHashMap distance = new Long2IntOpenHashMap();
		distance.defaultReturnValue(Integer.MAX_VALUE);
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		for (long p : logSet) {
			distance.put(p, 0);
			queue.enqueue(p);
		}
		int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
		while (!queue.isEmpty()) {
			long p = queue.dequeueLong();
			int d = distance.get(p);
			if (d >= KEEP) {
				continue;
			}
			int x = BlockPos.getX(p);
			int y = BlockPos.getY(p);
			int z = BlockPos.getZ(p);
			for (int[] s : sides) {
				long q = BlockPos.asLong(x + s[0], y + s[1], z + s[2]);
				if (leafSet.contains(q) && distance.get(q) > d + 1) {
					distance.put(q, d + 1);
					queue.enqueue(q);
				}
			}
		}
		LongArrayList cutLeaves = new LongArrayList();
		for (long p : leaves) {
			// Past the area's edge a leaf's log may stand unread: only the area's leaves are judged.
			if (inside(area, p) && distance.get(p) > KEEP) {
				cutLeaves.add(p);
			}
		}
		return new Cut(cutLogs.toLongArray(), cutLeaves.toLongArray());
	}

	static boolean inside(BoundingBox b, long p) {
		return b.isInside(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
	}

	static boolean edge(BoundingBox b, int x, int y, int z) {
		return x <= b.minX() || x >= b.maxX() || z <= b.minZ() || z >= b.maxZ() || y >= b.maxY();
	}
}
