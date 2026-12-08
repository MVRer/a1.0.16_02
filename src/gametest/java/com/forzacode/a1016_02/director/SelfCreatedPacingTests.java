package com.forzacode.a1016_02.director;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.director.sc.Sc01Config;

/**
 * SC-5, the self-created layer's pacing (docs/SELF_CREATED.md, "Pacing"): every card of the layer is in the registered
 * deck with the design's row, and the dry runs with all of them (192 seeds, 20 h, every tempo) keep D-070's first hour
 * and every hard limit and stay within 15% of the deck without them (DESIGN 4b's v1.3 runs) in Traces' and Proximity's
 * ambient and minor rates and Proximity's majors: with every card's moment at the usual dice, with {@code sc01}'s dread
 * share, with every card of the layer never fitting (a player with no friend, no house, no pets, no caves of the right
 * shape: they park and hand their rolls on), and with every one fitting rarely (2% a look: the way back's cave passage
 * holding the major tier for its long hold, then parking). The numbers are logged.
 */
public class SelfCreatedPacingTests {
	/** A look at a card of the layer fits this often in the rare runs. */
	static final double RARE_FIT = 0.02;

	/** One run per tuning seed of this tempo over this deck, the places' dread share or none, the moments as given. */
	static List<DirectorSim.Result> runs(Tempo tempo, List<CardInfo> deck, Sc01Config places, Predicate<CardInfo> never, ToDoubleFunction<CardInfo> chance) {
		List<DirectorSim.Result> out = new ArrayList<>();
		for (long seed : DirectorApi.tuningSeeds()) {
			DirectorConfig config = new DirectorConfig();
			DirectorRules rules = DirectorRules.from(new Pacing(), config, com.forzacode.a1016_02.debug.Playthrough.profile(seed, tempo));
			DirectorSim.Params params = DirectorSim.Params.from(config, rules);
			if (places != null) {
				params.places(places);
			}
			params.hours = DirectorTestSupport.HOURS;
			params.seed = seed;
			params.attention = config.attentionNeutral;
			params.neverFits = never;
			params.fitChanceOf = chance;
			out.add(DirectorSim.run(rules, deck, Math.max(config.historySize, 1), new DirectorMemory(), Stage.ALONE, 0, new DirectorBrain.Clock(0, 0), params));
		}
		return out;
	}
}
