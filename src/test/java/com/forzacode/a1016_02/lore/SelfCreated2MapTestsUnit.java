package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.lore.sc2.s30.MapPixels;
import com.forzacode.a1016_02.lore.sc2.s30.Maps;
import com.forzacode.a1016_02.lore.sc2.s30.S30Data;
import com.forzacode.a1016_02.lore.sc2.s30.Sc30Config;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2MapTests} (no world needed). */
class SelfCreated2MapTestsUnit {
	/** The card is the design's row, registered; the numbers are the plan's; the pixel arithmetic round-trips at each scale. */
	@Test
	void theCardItsNumbersAndThePixels() {
		Mc.mod();
		EventCard card = CardRegistry.get(Maps.ID).orElseThrow();
		assertTrue(card.tier() == Tier.MINOR && card.earliestStage() == Stage.PROXIMITY && card.tags().equals(Set.of(CardTag.ITEM, CardTag.UNSHARED))
				&& card.habits().equals(Set.of(Habit.STRIPPER, Habit.COLLECTOR)) && !card.hasFake(), "sc_30 is not the plan's row");
		Sc30Config c = new Sc30Config();
		assertTrue(c.sizeMin == 9 && c.sizeMax == 15 && c.awayDistance == 64 && c.showFromStage == 3 && c.maxPerWorld == 3, "the plan's numbers");
		for (int scale = 0; scale <= 4; scale++) {
			MapItemSavedData data = MapItemSavedData.createFresh(-1234.0, 5678.0, (byte) scale, true, false, Level.OVERWORLD);
			int s = 1 << scale;
			for (int px : new int[] {0, 1, 63, 64, 127}) {
				int x = MapPixels.blockX(data, px);
				assertTrue(MapPixels.pixelX(data, x) == px && MapPixels.pixelX(data, x + s - 1) == px && MapPixels.pixelX(data, x + s) == px + 1,
						"scale " + scale + " pixel " + px);
				int z = MapPixels.blockZ(data, px);
				assertTrue(MapPixels.pixelY(data, z) == px && MapPixels.pixelY(data, z + s - 1) == px, "scale " + scale + " row " + px);
			}
			assertTrue(MapPixels.holds(data, new BlockPos(-1234, 0, 5678)), "scale " + scale + ": its own origin is off the map");
		}
		}

	/** The saved data round trip and leniency. */
	@Test
	void theDataSavesAndReadsLeniently() {
		S30Data data = new S30Data();
		data.counted();
		S30Data.Edit edit = data.edit(12, S30Data.BLANK);
		data.keep(edit, 5, (byte) 9, (byte) 0);
		data.keep(edit, 6, (byte) 10, (byte) 0);
		data.wait(new S30Data.Pending(12, new BoundingBox(1, 2, 3, 4, 5, 6), 2, 40));
		CompoundTag tag = (CompoundTag) S30Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		S30Data read = S30Data.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(read.count() == 1 && read.had(12, S30Data.BLANK) && read.edits().getFirst().size() == 2 && read.edits().getFirst().before(1) == 10
				&& read.pending().size() == 1 && read.pending().getFirst().untilDay() == 40, "the round trip");
		CompoundTag broken = tag.copy();
		broken.getListOrEmpty("edits").getCompoundOrEmpty(0).putIntArray("i", new int[] {1});
		broken.putString("count", "x");
		S30Data lenient = S30Data.CODEC.parse(NbtOps.INSTANCE, broken).getOrThrow();
		assertTrue(lenient.count() == 0 && lenient.edits().isEmpty() && lenient.pending().size() == 1, "not lenient");
		assertTrue(S30Data.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow().edits().isEmpty(), "an empty file");
		}
}
