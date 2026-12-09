package com.forzacode.a1016_02.world.sc2.arrive;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Bucketable;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * What an arrival does with what stands in its way (FIX-R4-III, the review's items 1 and 2; docs/SELF_CREATED_2_R4.md,
 * "Fixed in review"): only a plain wild mob may be discarded; any other living thing, a vehicle or a dropped item in the
 * box or within {@value #CLEAR} of it keeps the site waiting; a placed decoration (an armor stand, a frame, a painting, a
 * display) or a point of interest (a bed, a workstation, a bell, a portal, a lodestone...) refuses it for good. Server
 * thread; the chunks and their entities loaded.
 */
public final class ArrivalGuard {
	/** How far round the box what stands there counts (blocks, every way). */
	public static final int CLEAR = 8;

	private ArrivalGuard() {
	}

	/** What an arrival does with an entity in its way. */
	public enum Guard {
		/** A plain wild mob: discarded where the build writes (worldgen's twin has none inside its walls). */
		DISCARD,
		/** Anything owned, kept, carried or dropped: the site waits for it (moved clear once the build is writing). */
		WAIT,
		/** A placed decoration: the site is refused for good. */
		REFUSE,
		/** Nothing of a player's (a player himself is the presence rules'). */
		IGNORE
	}

	/** What an arrival does with {@code e}. */
	public static Guard guard(Entity e) {
		if (e instanceof Player) {
			return Guard.IGNORE;
		}
		if (decoration(e)) {
			return Guard.REFUSE;
		}
		if (e instanceof Mob mob) {
			return wild(mob) ? Guard.DISCARD : Guard.WAIT;
		}
		if (e instanceof ContainerEntity container && container.getContainerLootTable() != null) {
			// Worldgen's own (a mineshaft's chest minecart, its loot never rolled: nobody opened it): left as worldgen leaves it.
			return Guard.IGNORE;
		}
		if (e instanceof LivingEntity || e instanceof VehicleEntity || e instanceof ItemEntity) {
			return Guard.WAIT;
		}
		if (e instanceof AbstractArrow arrow && arrow.pickup == AbstractArrow.Pickup.ALLOWED) {
			// A player's arrow or trident lying there: his item.
			return Guard.WAIT;
		}
		return Guard.IGNORE;
	}

	/** True for a placed decoration: vanilla's decoration entities (stands, frames, paintings, knots...), end crystals, displays. */
	public static boolean decoration(Entity e) {
		return e instanceof BlockAttachedEntity || e instanceof ArmorStand || e instanceof EndCrystal || e instanceof Display
				|| e.getClass().getPackageName().startsWith("net.minecraft.world.entity.decoration");
	}

	/**
	 * True for a plain wild mob, the only kind an arrival may discard: alive, of a category that spawns wild (not misc: golems,
	 * villagers), not named, leashed, riding or ridden (a natural jockey too, by the ruling), not persistent (a mob that picked
	 * up an item is), never tamed or owned in any way (an owner, tame, saddled, armoured, chested), no villager, trader,
	 * golem or allay, not from a bucket, holding or wearing nothing it keeps (a fox's or a dolphin's pick-up) and carrying
	 * nothing in an inventory.
	 */
	public static boolean wild(Mob mob) {
		if (!mob.isAlive() || mob.hasCustomName() || mob.isLeashed() || mob.isPassenger() || mob.isVehicle() || mob.isPersistenceRequired()
				|| mob.requiresCustomPersistence() || mob.getType().getCategory() == MobCategory.MISC) {
			return false;
		}
		if (mob instanceof OwnableEntity own && own.getOwnerReference() != null || mob instanceof TamableAnimal tame && tame.isTame()) {
			return false;
		}
		if (mob instanceof AbstractHorse horse && (horse.isTamed() || horse instanceof AbstractChestedHorse chested && chested.hasChest())) {
			return false;
		}
		if (mob.isSaddled() || mob.isWearingBodyArmor() || mob instanceof Npc || mob instanceof AbstractVillager || mob instanceof AbstractGolem
				|| mob instanceof Allay || mob instanceof Bucketable bucket && bucket.fromBucket()) {
			return false;
		}
		if (mob instanceof InventoryCarrier carrier && !carrier.getInventory().isEmpty()) {
			return false;
		}
		// A kept item (a fox's or a dolphin's pick-up: they keep it without becoming persistent). A hostile mob that picks
		// up an item is made persistent (above); one spawned with a kept item (a drowned's shell) is still wild.
		if (!(mob instanceof Enemy)) {
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				if (!mob.getItemBySlot(slot).isEmpty() && mob.getDropChances().isPreserved(slot)) {
					return false;
				}
			}
		}
		return true;
	}

	/** Every entity in {@code area} (any part of its bounding box) {@link #guard} answers {@code which} for. */
	static List<Entity> all(ServerLevel level, BoundingBox area, Guard which) {
		return level.getEntities((Entity) null, AABB.of(area), e -> guard(e) == which);
	}

	/** Why a site may never be begun for what stands in {@code area}, or null: a placed decoration (refused for good). */
	static @Nullable String refusal(ServerLevel level, BoundingBox area) {
		List<Entity> found = all(level, area, Guard.REFUSE);
		return found.isEmpty() ? null : "a placed " + name(found.getFirst());
	}

	/** Why a site must wait for what stands in {@code area}, or null: anything owned, kept, carried or dropped. */
	static @Nullable String waitFor(ServerLevel level, BoundingBox area) {
		List<Entity> found = all(level, area, Guard.WAIT);
		return found.isEmpty() ? null : name(found.getFirst()) + (found.size() > 1 ? " and " + (found.size() - 1) + " more" : "");
	}

	private static String name(Entity e) {
		return e.getType().builtInRegistryHolder().key().identifier().getPath();
	}

	/** Discards the plain wild mobs in this part of the box; returns how many. */
	static int discard(ServerLevel level, BoundingBox part) {
		int n = 0;
		for (Entity e : level.getEntities((Entity) null, AABB.of(part), e -> e instanceof Mob mob && guard(mob) == Guard.DISCARD)) {
			e.discard();
			n++;
		}
		return n;
	}

	/**
	 * Once a build is writing (it is always finished): what it must not discard or bury in this part of the box (a kept mob,
	 * an item, a vehicle, a stand) is moved just outside the box, on the ground (beyond the review's ruling, which covers a
	 * site not begun: it waits). A frame or a painting is left (it hangs on a block the place may replace). Returns how many.
	 */
	static int moveClear(ServerLevel level, BoundingBox part, BoundingBox box, List<String> moved) {
		int n = 0;
		for (Entity e : level.getEntities((Entity) null, AABB.of(part), e -> !(e instanceof BlockAttachedEntity) && !e.isPassenger()
				&& (guard(e) == Guard.WAIT || guard(e) == Guard.REFUSE))) {
			int[] at = outside(box, e.getBlockX(), e.getBlockZ());
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[0], at[1]);
			if (moved.size() < 8) {
				moved.add(name(e) + " at " + e.blockPosition().toShortString());
			}
			e.teleportTo(at[0] + 0.5, y, at[1] + 0.5);
			n++;
		}
		return n;
	}

	/**
	 * The nearest safe standable spot just outside {@code box} from ({@code x}, {@code z}) (FIX-R4-IV: where a player whose
	 * saved position a build wrote over is put when he joins): a column {@value #OUT} to {@value #OUT_MAX} outside it, across x
	 * or z, nearest first, whose ground is sturdy and whose feet and head have nothing in them (no block, no fluid), or null.
	 * Loads the columns' chunks.
	 */
	public static @Nullable BlockPos safeSpot(ServerLevel level, BoundingBox box, int x, int z) {
		int cx = Math.clamp(x, box.minX(), box.maxX());
		int cz = Math.clamp(z, box.minZ(), box.maxZ());
		List<int[]> ways = new ArrayList<>();
		for (int d = OUT; d <= OUT_MAX; d++) {
			ways.add(new int[] {box.minX() - d, cz});
			ways.add(new int[] {box.maxX() + d, cz});
			ways.add(new int[] {cx, box.minZ() - d});
			ways.add(new int[] {cx, box.maxZ() + d});
		}
		ways.sort(java.util.Comparator.comparingLong(w -> (long) (w[0] - x) * (w[0] - x) + (long) (w[1] - z) * (w[1] - z)));
		for (int[] w : ways) {
			level.getChunk(w[0] >> 4, w[1] >> 4);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, w[0], w[1]);
			BlockPos feet = new BlockPos(w[0], y, w[1]);
			BlockPos under = feet.below();
			if (y > level.getMinY() + 1 && level.getBlockState(under).isFaceSturdy(level, under, net.minecraft.core.Direction.UP)
					&& level.getFluidState(under).isEmpty() && level.getFluidState(feet).isEmpty()
					&& level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
					&& level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
					&& level.getFluidState(feet.above()).isEmpty()) {
				return feet;
			}
		}
		return null;
	}

	/** How far outside the box the nearest safe spot is looked for, and the farthest (blocks). */
	static final int OUT = 2;
	static final int OUT_MAX = 12;

	/** The nearest column 2 outside the box from ({@code x}, {@code z}), across x or z. */
	static int[] outside(BoundingBox box, int x, int z) {
		int cx = Math.clamp(x, box.minX(), box.maxX());
		int cz = Math.clamp(z, box.minZ(), box.maxZ());
		int[][] ways = {{box.minX() - 2, cz}, {box.maxX() + 2, cz}, {cx, box.minZ() - 2}, {cx, box.maxZ() + 2}};
		int[] best = ways[0];
		long bestD = Long.MAX_VALUE;
		for (int[] w : ways) {
			long d = (long) (w[0] - x) * (w[0] - x) + (long) (w[1] - z) * (w[1] - z);
			if (d < bestD) {
				best = w;
				bestD = d;
			}
		}
		return best;
	}

	/**
	 * The first point of interest in {@code area} (vanilla's: a bed, a workstation, a bell, a portal, a lodestone, a lightning
	 * rod, a beehive), or null; read from the point-of-interest store of {@code chunks} (loaded). A bee nest is not one:
	 * worldgen hangs them on trees (a player's own is a block he placed: the player-block rule's).
	 */
	static @Nullable String poi(ServerLevel level, BoundingBox area, Collection<ChunkPos> chunks) {
		PoiManager pois = level.getPoiManager();
		for (ChunkPos c : chunks) {
			if (c.getMaxBlockX() < area.minX() || c.getMinBlockX() > area.maxX() || c.getMaxBlockZ() < area.minZ() || c.getMinBlockZ() > area.maxZ()) {
				continue;
			}
			Optional<PoiRecord> found = pois.getInChunk(type -> !type.is(PoiTypes.BEE_NEST), c, PoiManager.Occupancy.ANY)
					.filter(r -> area.isInside(r.getPos())).findFirst();
			if (found.isPresent()) {
				BlockPos at = found.get().getPos();
				return found.get().getPoiType().unwrapKey().map(k -> k.identifier().getPath()).orElse("?") + " at " + at.toShortString();
			}
		}
		return null;
	}

	/** The chunks round {@code box} that {@link #CLEAR} reaches into (its chunks and the ring round them). */
	static List<ChunkPos> around(BoundingBox box) {
		List<ChunkPos> out = new ArrayList<>();
		BoundingBox area = box.inflatedBy(CLEAR);
		for (int cx = area.minX() >> 4; cx <= area.maxX() >> 4; cx++) {
			for (int cz = area.minZ() >> 4; cz <= area.maxZ() >> 4; cz++) {
				out.add(new ChunkPos(cx, cz));
			}
		}
		return out;
	}
}
