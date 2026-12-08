package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2ReviewCoreTests} (no world needed). */
class SelfCreated2ReviewCoreTestsUnit {
	/**
	 * R13-5: a WARN or ERROR of the layer for something that threw is the caller's own neutral line and the exception's
	 * simple name (the JDK's or the game's) or "error" (the mod's own), never a frame or the exception's own message (a
	 * helpful NullPointerException names classes and fields); the trace goes to DEBUG under the same message.
	 */
	@Test
	void aLayerErrorLineHasNoFramesAndNamesNoClassOfTheMod() {
		assertTrue(ScLog.line("[a1016] s2: a {} failed in chunk {}", "s16", "[1, 2]", new IllegalStateException("x"))
				.equals("[a1016] s2: a s16 failed in chunk [1, 2] (IllegalStateException)"), "the line: " + ScLog.line("[a1016] s2: a {} failed", "s16",
				new IllegalStateException("x")));
		assertTrue(ScLog.kind(new SelfCreated2ReviewCoreTests.SomethingNamedException("y")).equals(ScLog.NEUTRAL), "the mod's own exception named");
		assertTrue(ScLog.line("[a1016] s2: plain").equals("[a1016] s2: plain"), "a line without a throwable");
		// The unit JVM has no log4j config that names the mod's logger (the game test server logs it at DEBUG): set that level here, and put the logger back as it was after.
		LoggerContext logs = (LoggerContext) LogManager.getContext(false);
		LoggerConfig own = logs.getConfiguration().getLoggerConfig(A1016_02.MOD_ID);
		boolean named = A1016_02.MOD_ID.equals(own.getName());
		org.apache.logging.log4j.Level was = own.getLevel();
		Configurator.setLevel(A1016_02.MOD_ID, org.apache.logging.log4j.Level.DEBUG);
		try {
			String npe = "Cannot invoke \"com.forzacode.a1016_02.world.sc2.Something.fill()\" because \"shape\" is null";
			try (LogCapture log = LogCapture.open()) {
				ScLog.error("[a1016] s2: a listener failed (v)", new NullPointerException(npe));
				ScLog.warn("[a1016] sc: could not write '{}'", "x.dat", new SelfCreated2ReviewCoreTests.SomethingNamedException("named"));
				List<LogCapture.Line> shown = log.shown();
				assertTrue(shown.size() == 2, "lines at INFO or above: " + shown);
				assertTrue(shown.get(0).level() == org.apache.logging.log4j.Level.ERROR && shown.get(0).message().equals("[a1016] s2: a listener failed (v) (NullPointerException)"),
						"the error line: " + shown.get(0));
				assertTrue(shown.get(1).level() == org.apache.logging.log4j.Level.WARN && shown.get(1).message().equals("[a1016] sc: could not write 'x.dat' (error)"),
						"the warn line: " + shown.get(1));
				for (LogCapture.Line line : shown) {
					assertTrue(line.thrown() == null && !line.message().contains("com.forzacode") && !line.message().contains("named"),
							"a frame or a name at " + line.level() + ": " + line);
				}
				List<LogCapture.Line> traces = log.lines().stream().filter(l -> l.level() == org.apache.logging.log4j.Level.DEBUG && l.thrown() != null).toList();
				assertTrue(traces.size() == 2 && traces.get(0).thrown() instanceof NullPointerException, "the traces at DEBUG: " + traces);
			}
		} finally {
			if (named) {
				Configurator.setLevel(A1016_02.MOD_ID, was);
			} else {
				logs.getConfiguration().removeLogger(A1016_02.MOD_ID);
				logs.updateLoggers();
			}
		}
	}

	/**
	 * R13-7: a mob taken from where it stood is a ledger entry of its own kind, stored apart (v1.3 and the older layer jars
	 * read {@code entries} only, and skip the key), in its place in the order when it loads.
	 */
	@Test
	void aTakenMobIsLedgeredApartAndLoadsInItsPlace() {
		Mc.boot();
		TraceLedger ledger = new TraceLedger();
		GlobalPos at = GlobalPos.of(Level.OVERWORLD, SelfCreated2ReviewCoreTests.FAR);
		TraceLedger.Entry first = ledger.add(new TraceLedger.Entry(TraceLedger.Kind.REMOVE, "test:a", 1, at, Optional.empty(), Optional.empty(),
				Optional.empty(), Optional.empty(), -1, -1));
		TraceLedger.Entry taken = ledger.add(new TraceLedger.Entry(TraceLedger.Kind.MOVE_MOB, "test:b", 2, at, Optional.of(SelfCreated2ReviewCoreTests.FAR.east(40)), Optional.empty(),
				Optional.empty(), Optional.empty(), -1, -1, Optional.of(UUID.randomUUID())));
		TraceLedger.Entry last = ledger.add(new TraceLedger.Entry(TraceLedger.Kind.REMOVE, "test:c", 3, at, Optional.empty(), Optional.empty(),
				Optional.empty(), Optional.empty(), -1, -1));
		RegistryOps<Tag> ops = Mc.nbtOps();
		CompoundTag saved = (CompoundTag) TraceLedger.CODEC.encodeStart(ops, ledger).getOrThrow();
		ListTag entries = saved.getListOrEmpty("entries");
		assertTrue(entries.size() == 2, "entries holds " + entries.size() + " (an older reader would meet the new kind)");
		assertTrue(saved.getListOrEmpty(TraceLedger.MOBS_KEY).size() == 1, "not under " + TraceLedger.MOBS_KEY + ": " + saved.keySet());
		TraceLedger loaded = TraceLedger.CODEC.parse(ops, saved).getOrThrow();
		assertTrue(loaded.entries().equals(List.of(first, taken, last)), "not in its place: " + loaded.entries());
		saved.remove(TraceLedger.MOBS_KEY);
		assertTrue(TraceLedger.CODEC.parse(ops, saved).getOrThrow().entries().size() == 2, "a file without the key");
	}
}
