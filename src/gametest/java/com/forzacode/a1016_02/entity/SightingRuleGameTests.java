package com.forzacode.a1016_02.entity;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.core.TraceService;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Sighting gates and spawn spots. {@link EntityGameTests} extends this so they run under its registered entrypoint. */
public class SightingRuleGameTests extends FogAndRunGameTests {
	private static final double NEAR = 3;
	private static final double CONE = 160;

	/** Atmosphere's default: fog end at full dusk fog. */
	private static final double DUSK_MIN = 24;

	/** A band at dusk (time 13000, where the dusk fog applies in full) with atmosphere's default shape. */
	static FogEdge edge(int clientChunks, int serverChunks, int simulationChunks, double duskFog, double reported, boolean close, EntityConfig config) {
		FogLimits.Result fog = FogLimits.of(clientChunks, serverChunks, (float) duskFog, 13000L, new FogLimits.Shape(DUSK_MIN, 0.55));
		return FogEdge.compute(fog, simulationChunks, reported, close, config);
	}

	@GameTest(skyAccess = true)
	public void spawnSpotIsOutOfViewAndNeverTooClose(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Player viewer = helper.makeMockServerPlayer(GameType.SURVIVAL);
		viewer.snapTo(helper.absoluteVec(new Vec3(4.5, 1.0, 4.5)), 0.0F, 0.0F); // looking south (+z)
		loadAround(level, viewer.blockPosition(), 3);
		List<TraceService.Viewer> viewers = List.of(TraceService.Viewer.of(viewer, 8));
		Predicate<AABB> hidden = box -> TraceService.isOutOfView(level, box, viewers, NEAR, CONE);
		double min = new EntityConfig().minDistance();

		// Sanity: a figure ahead at 30 blocks (raised above any test structure) is in view, so the check is not vacuous.
		Vec3 ahead = viewer.position().add(0.0, 12.0, 30.0);
		helper.assertFalse(hidden.test(HimEntity.viewBox(ahead)), "a figure straight ahead counts as hidden");

		// A tiny render distance and full dusk fog, or a client reporting thick fog: the band collapses to the minimum
		// distance, never closer.
		FogEdge tight = edge(2, 2, 0, 1.0, Double.NaN, false, new EntityConfig());
		for (FogEdge edge : List.of(tight, edge(3, 3, 0, 0.0, Double.NaN, false, new EntityConfig()),
				edge(12, 12, 0, 0.0, 20.0, true, new EntityConfig()),
				edge(12, 12, 0, 0.0, Double.NaN, true, new EntityConfig()))) {
			for (long seed = 1; seed <= 4; seed++) {
				SpotFinder.Query q = new SpotFinder.Query(level, viewer.position(), viewer.getEyePosition(), edge.inner(), edge.outer(), min,
						ModEntities.HIM.getDimensions(), hidden, level::isLoaded, RandomSource.create(seed), 48);
				Optional<SpotFinder.Spot> spot = SpotFinder.open(q);
				helper.assertTrue(spot.isPresent(), "no spot on open flat ground in band " + edge);
				Vec3 feet = spot.get().pos();
				AABB model = HimEntity.viewBox(feet);
				helper.assertTrue(model.contains(feet.add(0.49, 1.4, 0.0)) && model.contains(feet.add(-0.55, 0.3, -0.55)), "view box misses the model");
				helper.assertTrue(TraceService.isOutOfView(level, model, viewers, NEAR, CONE), "spawned in view at " + feet);
				helper.assertTrue(Math.sqrt(model.distanceToSqr(viewer.getEyePosition())) >= min, "spawned closer than " + min + ": " + feet);
			}
		}
		helper.succeed();
	}

	@GameTest
	public void everyVariantIsACard(GameTestHelper helper) {
		// Every variant but the glimpse (D-073), which only dig's tunnel ladder sets up through core's Figure, and the second
		// wave's 31 and 31c, whose spots their own cards give (docs/SELF_CREATED_2.md): every variant whose spot is not given.
		helper.assertTrue(Variant.cards().size() == java.util.Arrays.stream(Variant.values()).filter(v -> v.spot() != Variant.Spot.GIVEN).count()
				&& !Variant.cards().contains(Variant.GLIMPSE), "the cards are not every variant but the given ones: " + Variant.cards());
		helper.assertTrue(CardRegistry.get(Variant.GLIMPSE.cardId()).isEmpty(), "the glimpse is a director card");
		for (Variant variant : Variant.cards()) {
			Optional<EventCard> card = CardRegistry.get(variant.cardId());
			helper.assertTrue(card.isPresent(), "missing card " + variant.cardId());
			helper.assertTrue(card.get().tags().contains(CardTag.SIGHTING) && card.get().habits().equals(java.util.Set.of(Habit.WATCHER)),
					variant.cardId() + " tags/habits");
			helper.assertTrue(variant == Variant.COW || card.get().earliestStage() != Stage.ALONE, "only the cow may happen in Alone: " + variant);
		}
		helper.assertTrue(Variant.CLOSE.tier() == Tier.MAJOR && Variant.CLOSE.earliestStage() == Stage.PROXIMITY, "close is a Proximity major");
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		helper.assertFalse(CardRegistry.get(Variant.LAST_ONE.cardId()).orElseThrow().contextFits(player, helper.getLevel()),
				"the last one fits without the Ending A flag");
		helper.succeed();
	}

	@GameTest(skyAccess = true, maxTicks = 100)
	public void lightSpotsStayInTheFogBand(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
			}
		}
		helper.setBlock(4, 1, 4, Blocks.TORCH);
		BlockPos light = helper.absolutePos(new BlockPos(4, 1, 4));
		loadAround(level, light, 2);
		Vec3 player = Vec3.atBottomCenterOf(light).add(-30.0, 0.0, 0.0);
		Vec3 eye = player.add(0.0, 1.62, 0.0);
		double min = EntityConfig.get().minDistance();
		helper.succeedWhen(() -> {
			SpotFinder.Query band = new SpotFinder.Query(level, player, eye, 26.0, 34.0, min, ModEntities.HIM.getDimensions(),
					box -> true, level::isLoaded, RandomSource.create(7), 48);
			Optional<SpotFinder.Spot> spot = SpotFinder.light(band, List.of(light), 9, 3, 7);
			helper.assertTrue(spot.isPresent(), "no spot at the edge of the glow yet");
			double d = SpotFinder.horizontal(player, spot.get().pos());
			helper.assertTrue(d >= 25.5 && d <= 34.5, "light spot outside the band: " + d);
			SpotFinder.Query beyond = new SpotFinder.Query(level, player, eye, 60.0, 70.0, min, ModEntities.HIM.getDimensions(),
					box -> true, level::isLoaded, RandomSource.create(7), 48);
			helper.assertTrue(SpotFinder.light(beyond, List.of(light), 9, 3, 7).isEmpty(), "a light nearer than the fog band gave a spot");
		});
	}

	// --- between trunks (the trunk fix, D-035) ---

	/**
	 * The trunk scene in a yard: a stone floor at y 0 (x 0 to 23, z 4 to 19) with air above, and one bare oak trunk 5 logs
	 * tall at (21, 1, 11), 20 blocks along x from the player at (1.5, 1, 11.5). Returns the trunk's lowest log.
	 */
	private static BlockPos trunkScene(GameTestHelper helper) {
		for (int x = 0; x < 24; x++) {
			for (int z = 4; z < 20; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
				for (int y = 1; y < 9; y++) {
					helper.setBlock(x, y, z, Blocks.AIR);
				}
			}
		}
		for (int y = 1; y <= 5; y++) {
			helper.setBlock(21, y, 11, Blocks.OAK_LOG);
		}
		return helper.absolutePos(new BlockPos(21, 1, 11));
	}

	/** The trunk finder in the scene: a band of 18 to 24 blocks, only feet inside the yard, everything out of view. */
	private static SpotFinder.Query trunkQuery(GameTestHelper helper, Vec3 feet) {
		ServerLevel level = helper.getLevel();
		AABB yard = AABB.encapsulatingFullBlocks(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(23, 19, 23)));
		return new SpotFinder.Query(level, feet, feet.add(0.0, 1.62, 0.0), 18.0, 24.0, EntityConfig.get().minDistance(), ModEntities.HIM.getDimensions(),
				box -> true, pos -> level.isLoaded(pos) && yard.contains(Vec3.atCenterOf(pos)), RandomSource.create(11), 96);
	}

	/** His feet behind the trunk on that side, as the trunk finder puts him (on the ground). */
	private static Vec3 behind(GameTestHelper helper, Vec3 eye, BlockPos trunk, int sign) {
		Vec3 spot = SpotFinder.behindTrunk(eye, trunk, sign);
		helper.assertTrue(spot != null, "no spot behind the trunk");
		Vec3 feet = SpotFinder.standAt(helper.getLevel(), spot.x, spot.z, ModEntities.HIM.getDimensions());
		helper.assertTrue(feet != null && Math.abs(feet.y - trunk.getY()) < 1.0E-6, "he cannot stand behind the trunk: " + feet);
		return feet;
	}

	/**
	 * Mariano's playtest: "he spawns behind the trunk or really far". Leaves in the line to the half of him that sticks out
	 * past the trunk (the out-of-view rule looks through them) hide the one part of him there is to see: such a spot is
	 * refused, on either side, and the trunk finder finds nowhere.
	 */
	@GameTest(structure = "a1016_02:accident/yard", skyAccess = true)
	public void aTrunkSpotWhoseVisibleHalfIsBehindLeavesIsRefused(GameTestHelper helper) {
		BlockPos trunk = trunkScene(helper);
		ServerLevel level = helper.getLevel();
		Vec3 feet = helper.absoluteVec(new Vec3(1.5, 1.0, 11.5));
		Vec3 eye = feet.add(0.0, 1.62, 0.0);
		for (int sign : new int[] {1, -1}) {
			helper.assertTrue(SpotFinder.halfVisible(level, eye, behind(helper, eye, trunk, sign), trunk), "the bare scene does not show half of him");
		}
		// Leaves at head height two blocks in front of the trunk, on both sides of it: in the line to his head and outer
		// shoulder, never in the line to the half the trunk covers.
		BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		helper.setBlock(19, 2, 10, leaves);
		helper.setBlock(19, 2, 12, leaves);
		for (int sign : new int[] {1, -1}) {
			Vec3 him = behind(helper, eye, trunk, sign);
			helper.assertFalse(SpotFinder.halfVisible(level, eye, him, trunk), "his half behind leaves counts as visible (side " + sign + ")");
		}
		Optional<SpotFinder.Spot> found = SpotFinder.trunk(trunkQuery(helper, feet), base -> 0.0);
		helper.assertTrue(found.isEmpty(), "a spot behind leaves was taken: " + found);
		helper.succeed();
	}

	/**
	 * A clear line to his head and the shoulder that sticks out, and the trunk over his other half: the trunk finder takes
	 * that spot, at this trunk, in the band, half of him showing. Out in the open (nothing over the other half) or right
	 * behind the trunk (nothing showing), a spot is not half of him.
	 */
	@GameTest(structure = "a1016_02:accident/yard", skyAccess = true)
	public void aTrunkSpotWithAClearHalfAndTheTrunkOverTheOtherIsTaken(GameTestHelper helper) {
		BlockPos trunk = trunkScene(helper);
		ServerLevel level = helper.getLevel();
		Vec3 feet = helper.absoluteVec(new Vec3(1.5, 1.0, 11.5));
		Vec3 eye = feet.add(0.0, 1.62, 0.0);
		Vec3 trunkMiddle = new Vec3(trunk.getX() + 0.5, trunk.getY(), trunk.getZ() + 0.5);
		for (int sign : new int[] {1, -1}) {
			Vec3 him = behind(helper, eye, trunk, sign);
			helper.assertTrue(SpotFinder.halfVisible(level, eye, him, trunk), "half of him behind a bare trunk refused (side " + sign + ")");
			// His middle is on the edge of the trunk's shadow: just past half a block to the side of the trunk's middle.
			Vec3 away = him.subtract(trunkMiddle).horizontal();
			Vec3 toHim = him.subtract(eye).horizontal().normalize();
			Vec3 side = away.subtract(toHim.scale(away.dot(toHim)));
			double sideways = side.length();
			helper.assertTrue(sideways > 0.5 && sideways < 0.6, "not half past the trunk: " + sideways);
			// Two blocks further out, nothing covers his other half; right behind the trunk, nothing of him shows.
			Vec3 out = side.normalize();
			helper.assertFalse(SpotFinder.halfVisible(level, eye, him.add(out.scale(2.0)), trunk), "a figure in the open counts as half hidden");
			helper.assertFalse(SpotFinder.halfVisible(level, eye, him.subtract(side), trunk), "a figure right behind the trunk counts as half seen");
		}
		Optional<SpotFinder.Spot> found = SpotFinder.trunk(trunkQuery(helper, feet), base -> 0.0);
		helper.assertTrue(found.isPresent() && trunk.equals(found.get().anchor()), "the trunk finder did not take the trunk: " + found);
		SpotFinder.Spot spot = found.get();
		helper.assertTrue(spot.distance() >= 17.5 && spot.distance() <= 24.5 && SpotFinder.halfVisible(level, eye, spot.pos(), trunk),
				"the trunk spot is out of the band or not half visible: " + spot);
		helper.succeed();
	}

	/** Loads (generates if needed) the chunks around a position so terrain checks see real ground. */
	static void loadAround(ServerLevel level, BlockPos center, int radiusChunks) {
		ChunkPos c = ChunkPos.containing(center);
		for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
			for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
				level.getChunk(c.x() + dx, c.z() + dz);
			}
		}
	}
}
