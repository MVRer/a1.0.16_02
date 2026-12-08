package com.forzacode.a1016_02.atmosphere;

import java.util.List;

import com.forzacode.a1016_02.atmosphere.card.CowWhereNothingSpawnsCard;
import com.forzacode.a1016_02.atmosphere.card.DoorLeftOpenCard;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FireContext;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.SiteType;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * Game tests of the atmosphere workstream: MobTamper (in {@link TamperGameTests}), the deterministic card gates, the
 * client effect curves, and the spot finders (house wall, doors, sealed rooms).
 */
public class AtmosphereGameTests extends TamperGameTests {
	private static final int SET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	/** After Endings C and D (director:silence_forever) no fog surge or drift ever happens, not even forced. */
	@GameTest
	public void noSurgeOrDriftOnceQuietForGood(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		com.forzacode.a1016_02.core.HerobrineState state = com.forzacode.a1016_02.core.HerobrineState.get(level.getServer());
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		EventCard fogDrift = CardRegistry.get("fog_drift").orElseThrow();
		EventCard compass = CardRegistry.get("compass_drift").orElseThrow();
		boolean had = state.hasFlag(Gates.SILENCE_FOREVER_FLAG);
		boolean hadC = state.hasFlag(Gates.PATH_C_FLAG);
		try {
			for (String flag : List.of(Gates.SILENCE_FOREVER_FLAG, Gates.PATH_C_FLAG)) {
				state.setFlag(Gates.SILENCE_FOREVER_FLAG, false);
				state.setFlag(Gates.PATH_C_FLAG, false);
				state.setFlag(flag, true);
				helper.assertTrue(Gates.quietForGood(level.getServer()), "the gate does not read " + flag);
				helper.assertFalse(fogDrift.contextFits(player, level) || compass.contextFits(player, level), "a drift card fits with " + flag);
				helper.assertTrue(fogDrift.fire(new FireContext(player, level, false, true, RandomSource.create(1L))) == FireResult.SKIPPED,
						"a forced fog drift fired with " + flag);
				helper.assertTrue(ActiveEffects.fogSurge(player, 0.6F, 10, 40, 10).isEmpty(), "a fog surge was sent with " + flag);
				helper.assertFalse(ActiveEffects.compassDrift(player, 0, 0, 100, 4), "a compass drift was sent with " + flag);
			}
		} finally {
			state.setFlag(Gates.SILENCE_FOREVER_FLAG, had);
			state.setFlag(Gates.PATH_C_FLAG, hadC);
		}
		helper.succeed();
	}

	@GameTest
	public void gatesHold(GameTestHelper helper) {
		// Fog drift: never during combat.
		helper.assertFalse(Gates.fogDrift(100, 600), "fog drift in combat");
		helper.assertTrue(Gates.fogDrift(600, 600) && Gates.fogDrift(Long.MAX_VALUE, 600), "fog drift out of combat");

		// Mining in the dark: night, bed or 20 s still, no sound card in the gap, once per night.
		Pacing pacing = ModConfig.pacing();
		long still = pacing.miningDarkStillTicks();
		long gap = pacing.miningDarkSoundGapTicks();
		int perNight = pacing.miningDarkPerNight;
		helper.assertTrue(still >= 20 || ModConfig.get().devFastMode, "still threshold is not from Pacing");
		helper.assertFalse(Gates.miningInTheDark(false, true, still, still, gap, gap, 0, perNight), "mining by day");
		helper.assertFalse(Gates.miningInTheDark(true, false, still - 1, still, gap, gap, 0, perNight), "mining while moving");
		helper.assertFalse(Gates.miningInTheDark(true, true, 0, still, gap - 1, gap, 0, perNight), "mining right after a sound card");
		helper.assertFalse(Gates.miningInTheDark(true, true, 0, still, Long.MAX_VALUE, gap, perNight, perNight), "mining twice in a night");
		helper.assertTrue(Gates.miningInTheDark(true, true, 0, still, Long.MAX_VALUE, gap, 0, perNight), "mining in bed");
		helper.assertTrue(Gates.miningInTheDark(true, false, still, still, gap, gap, 0, perNight), "mining while still");

		// Footstep: once per session, on foot.
		helper.assertTrue(Gates.footstep(false, false, true, false), "footstep");
		helper.assertFalse(Gates.footstep(true, false, true, false), "footstep twice in a session");
		helper.assertFalse(Gates.footstep(false, true, true, false), "footstep armed twice");
		helper.assertFalse(Gates.footstep(false, false, false, false) || Gates.footstep(false, false, true, true), "footstep off foot");

		// Cave sound: alone, and still on the surface; underground no stillness is needed (D-070).
		helper.assertTrue(Gates.caveSound(true, false, 200, 160) && !Gates.caveSound(false, false, 200, 160) && !Gates.caveSound(true, false, 10, 160),
				"cave sound on the surface");
		helper.assertTrue(Gates.caveSound(true, true, 0, 160) && !Gates.caveSound(false, true, 200, 160), "cave sound underground");
		// Far in the rock: underground and alone, nothing else.
		helper.assertTrue(Gates.rockSound(true, true) && !Gates.rockSound(false, true) && !Gates.rockSound(true, false), "far in the rock");

		// Time windows, including one that wraps past midnight.
		helper.assertTrue(Gates.inWindow(6000, 4500, 7500) && !Gates.inWindow(7500, 4500, 7500), "noon window");
		helper.assertTrue(Gates.inWindow(23000, 22000, 1000) && Gates.inWindow(24500, 22000, 1000) && !Gates.inWindow(5000, 22000, 1000), "wrapping window");

		// Away from home.
		helper.assertTrue(Gates.away(false, 0, 24) && Gates.away(true, 24 * 24, 24) && !Gates.away(true, 23 * 23, 24), "away");

		// Night is by the clock (a daytime thunderstorm is not night).
		AtmosphereConfig cfg = AtmosphereConfig.get();
		helper.assertTrue(Gates.inWindow(18000, cfg.nightFrom, cfg.nightTo) && !Gates.inWindow(6000, cfg.nightFrom, cfg.nightTo)
				&& !Gates.inWindow(12000, cfg.nightFrom, cfg.nightTo), "night window");

		// Scans of an area that is not loaded find nothing (and never load it).
		BlockPos far = new BlockPos(29_000_000 - 64, 64, 29_000_000 - 64);
		helper.assertFalse(WorldScan.areaLoaded(helper.getLevel(), far, 8), "a far-away area counts as loaded");
		helper.assertTrue(WorldScan.areaLoaded(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 3)), 4), "the test area counts as unloaded");
		helper.assertTrue(WorldScan.houseWalls(helper.getLevel(), far, 8).isEmpty() && DoorLeftOpenCard.closedPlacedDoors(helper.getLevel(), far, 8).isEmpty(),
				"scanned an unloaded area");
		helper.assertFalse(helper.getLevel().hasChunk(far.getX() >> 4, far.getZ() >> 4), "a scan loaded the chunk");
		helper.succeed();
	}

	@GameTest(skyAccess = true)
	public void wallFinderNeverPicksTheRoof(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer builder = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		// A 6x6 house: stone floor, plank walls three high, plank roof at y=4.
		for (int x = 1; x <= 6; x++) {
			for (int z = 1; z <= 6; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
				place(helper, builder, new BlockPos(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
				boolean edge = x == 1 || x == 6 || z == 1 || z == 6;
				for (int y = 1; y <= 3; y++) {
					if (edge) {
						place(helper, builder, new BlockPos(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
					}
				}
			}
		}
		// Other tests run next to this one and may leave player-placed blocks of their own: keep only this house.
		List<WorldScan.WallSpot> spots = WorldScan.houseWalls(level, helper.absolutePos(new BlockPos(3, 2, 3)), 8).stream()
				.filter(s -> inside(rel(helper, s.pos())))
				.toList();
		helper.assertFalse(spots.isEmpty(), "no wall block found in a plain house");
		boolean eyeLevel = false;
		for (WorldScan.WallSpot spot : spots) {
			BlockPos rel = rel(helper, spot.pos());
			helper.assertTrue(rel.getY() >= 1 && rel.getY() <= 3, "picked a block outside the wall: " + rel);
			boolean edge = rel.getX() == 1 || rel.getX() == 6 || rel.getZ() == 1 || rel.getZ() == 6;
			boolean corner = (rel.getX() == 1 || rel.getX() == 6) && (rel.getZ() == 1 || rel.getZ() == 6);
			helper.assertTrue(edge && !corner, "picked a corner or a non-wall block: " + rel);
			helper.assertTrue(level.getBlockState(spot.pos().relative(spot.outward())).isAir()
					&& level.getBlockState(spot.pos().relative(spot.outward().getOpposite())).isAir(), "not a window between inside and outside: " + rel);
			eyeLevel |= spot.eyeLevel() && rel.getY() == 2;
		}
		helper.assertTrue(eyeLevel, "no eye-level window found");

		// Removing one leaves a clean 1x1 hole: the wall above and below stays.
		WorldScan.WallSpot spot = spots.getFirst();
		helper.assertTrue(Services.traces().remove(level, spot.pos(), "test:one_block_missing"), "remove refused with nobody looking");
		helper.assertTrue(level.getBlockState(spot.pos()).isAir() && level.getBlockState(spot.pos().above()).is(Blocks.OAK_PLANKS)
				&& !level.getBlockState(spot.pos().below()).isAir(), "not a 1x1 hole");
		helper.succeed();
	}

	@GameTest
	public void doorFinderOnlyOpensPlacedClosedDoors(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer builder = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		floor(helper);
		BlockPos placedClosed = new BlockPos(1, 1, 1);
		BlockPos placedOpen = new BlockPos(3, 1, 1);
		BlockPos natural = new BlockPos(5, 1, 1);
		BlockPos iron = new BlockPos(1, 1, 4);
		door(helper, placedClosed, Blocks.OAK_DOOR, false);
		door(helper, placedOpen, Blocks.OAK_DOOR, true);
		door(helper, natural, Blocks.OAK_DOOR, false);
		door(helper, iron, Blocks.IRON_DOOR, false);
		for (BlockPos pos : List.of(placedClosed, placedOpen, iron)) {
			Services.watch().onPlaced(builder, level, helper.absolutePos(pos), helper.getBlockState(pos));
		}
		List<BlockPos> doors = DoorLeftOpenCard.closedPlacedDoors(level, helper.absolutePos(new BlockPos(3, 1, 3)), 6);
		String found = "door candidates: " + doors.stream().map(p -> rel(helper, p)).toList();
		helper.assertTrue(doors.contains(helper.absolutePos(placedClosed)), found);
		helper.assertFalse(doors.contains(helper.absolutePos(placedOpen)) || doors.contains(helper.absolutePos(iron)), found);
		// A door nobody placed is never a candidate (unless a stale footprint from an earlier run says otherwise).
		helper.assertTrue(doors.contains(helper.absolutePos(natural)) == Services.watch().wasPlacedByPlayer(level, helper.absolutePos(natural)), found);

		BlockPos lower = helper.absolutePos(placedClosed);
		boolean opened = Services.traces().batch(level, "test:door_left_open")
				.convert(lower, level.getBlockState(lower).setValue(DoorBlock.OPEN, true))
				.convert(lower.above(), level.getBlockState(lower.above()).setValue(DoorBlock.OPEN, true))
				.commit();
		helper.assertTrue(opened && level.getBlockState(lower).getValue(DoorBlock.OPEN) && level.getBlockState(lower.above()).getValue(DoorBlock.OPEN)
				&& level.getBlockState(lower.above()).getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER, "door did not open whole");
		helper.succeed();
	}

	@GameTest(skyAccess = true)
	public void sealedRoomFinderNeedsNoOpenings(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		// A stone shell 5x5x5 with a 3x3x3 room inside.
		for (int x = 1; x <= 5; x++) {
			for (int y = 0; y <= 4; y++) {
				for (int z = 1; z <= 5; z++) {
					boolean shell = x == 1 || x == 5 || y == 0 || y == 4 || z == 1 || z == 5;
					helper.setBlock(x, y, z, shell ? Blocks.STONE : Blocks.AIR);
				}
			}
		}
		BlockPos inside = helper.absolutePos(new BlockPos(3, 2, 3));
		List<BlockPos> room = WorldScan.sealedRoom(level, inside, 400);
		helper.assertTrue(room != null && room.size() == 27, "sealed room: " + (room == null ? "none" : room.size() + " cells"));

		helper.setBlock(1, 2, 3, Blocks.GLASS);
		helper.assertTrue(WorldScan.sealedRoom(level, inside, 400) != null, "a glass window counts as an opening");

		helper.setBlock(1, 2, 3, Blocks.AIR);
		helper.assertTrue(WorldScan.sealedRoom(level, inside, 400) == null, "a hole in the wall still counts as sealed");
		helper.succeed();
	}

	@GameTest
	public void cowCardNeedsADeadMountain(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		player.snapTo(helper.absoluteVec(new Vec3(3.5, 1.0, 3.5)), 0.0F, 0.0F);
		int radius = AtmosphereConfig.get().deadMountainSearchRadius;
		boolean siteNearby = !Services.sites().find(SiteType.DEAD_MOUNTAIN, GlobalPos.of(level.dimension(), player.blockPosition()), radius).isEmpty();
		if (!siteNearby) {
			FireResult result = new CowWhereNothingSpawnsCard().fire(new FireContext(player, level, false, true, RandomSource.create(7)));
			helper.assertTrue(result == FireResult.NO_SPOT, "no dead mountain, yet " + result);
		}
		helper.succeed();
	}

	/** Relative position (rotation NONE). {@code GameTestHelper.relativePos} does not invert {@code absolutePos} in 26.3. */
	private static BlockPos rel(GameTestHelper helper, BlockPos absolute) {
		return absolute.subtract(helper.absolutePos(BlockPos.ZERO));
	}

	private static boolean inside(BlockPos rel) {
		return rel.getX() >= 0 && rel.getX() < 8 && rel.getY() >= 0 && rel.getY() < 8 && rel.getZ() >= 0 && rel.getZ() < 8;
	}

	private static void place(GameTestHelper helper, ServerPlayer builder, BlockPos rel, BlockState state) {
		helper.setBlock(rel, state);
		Services.watch().onPlaced(builder, helper.getLevel(), helper.absolutePos(rel), state);
	}

	private static void door(GameTestHelper helper, BlockPos rel, Block block, boolean open) {
		ServerLevel level = helper.getLevel();
		BlockState lower = block.defaultBlockState().setValue(DoorBlock.OPEN, open).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
		level.setBlock(helper.absolutePos(rel), lower, SET_FLAGS);
		level.setBlock(helper.absolutePos(rel.above()), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), SET_FLAGS);
	}
}
