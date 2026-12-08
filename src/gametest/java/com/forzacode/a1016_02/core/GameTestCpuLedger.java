package com.forzacode.a1016_02.core;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Test runs only: the server thread's CPU time each game test costs (gametest.mixin.GameTestCpuMixin feeds it). Vanilla
 * ticks up to 50 tests of a batch together, so a test's JUnit time is the batch's wall time; this counts only the work
 * done on the server thread for that one test: its own ticks (the test method's start, its sequences, timed callbacks and
 * assertions, its finish listeners and the area cleanup), plus placing its structure. Nested work for no test (the next
 * batch, which vanilla starts from inside the last test's finish) is taken out of the enclosing test. Not counted: the
 * shared server tick (levels, entities, block ticks, light, chunk loading waited on), worker threads (world generation,
 * light, IO). At the end of the run it writes a csv next to the run's JUnit report: build/gametest-cpu.csv for
 * build/gametest-report.xml, build/gametest-cpu-part<N>.csv for build/gametest-report-part<N>.xml.
 */
public final class GameTestCpuLedger {
	private static final class Frame {
		final String id;
		final boolean setup;
		final long cpu0 = CpuClock.nanos();
		final long wall0 = System.nanoTime();
		long childCpu;
		long childWall;

		Frame(String id, boolean setup) {
			this.id = id;
			this.setup = setup;
		}
	}

	private static final class Entry {
		long cpu;
		long setupCpu;
		long wall;
		int ticks;
	}

	private static final ArrayDeque<Frame> STACK = new ArrayDeque<>();
	private static final Map<String, Entry> ENTRIES = new HashMap<>();
	private static final long START_WALL = System.nanoTime();
	private static final AtomicBoolean WRITTEN = new AtomicBoolean();
	private static volatile Thread serverThread;

	static {
		Runtime.getRuntime().addShutdownHook(new Thread(GameTestCpuLedger::write, "a1016_02 game test cpu"));
	}

	private GameTestCpuLedger() {
	}

	/** Starts a frame on the server thread: work for test {@code id} (null: for no test). False off the server thread. */
	public static boolean enter(String id, boolean setup) {
		Thread t = Thread.currentThread();
		if (serverThread == null) {
			serverThread = t;
		} else if (serverThread != t) {
			return false;
		}
		synchronized (ENTRIES) {
			STACK.push(new Frame(id, setup));
		}
		return true;
	}

	/** Ends the frame {@link #enter} started (only when it returned true); {@code tick}: it was one of the test's ticks. */
	public static void exit(boolean tick) {
		long cpu1 = CpuClock.nanos();
		long wall1 = System.nanoTime();
		synchronized (ENTRIES) {
			Frame f = STACK.pop();
			long cpu = cpu1 - f.cpu0;
			long wall = wall1 - f.wall0;
			Frame parent = STACK.peek();
			if (parent != null) {
				parent.childCpu += cpu;
				parent.childWall += wall;
			}
			if (f.id == null) {
				return;
			}
			Entry e = ENTRIES.computeIfAbsent(f.id, k -> new Entry());
			long own = Math.max(0, cpu - f.childCpu);
			e.cpu += own;
			if (f.setup) {
				e.setupCpu += own;
			}
			e.wall += Math.max(0, wall - f.childWall);
			if (tick) {
				e.ticks++;
			}
		}
	}

	/** Writes the csv once (end of the run, or the JVM's shutdown if the server never got there). */
	public static void write() {
		String report = System.getProperty("fabric-api.gametest.report-file");
		if (report == null || !WRITTEN.compareAndSet(false, true)) {
			return;
		}
		Path reportPath = Path.of(report);
		String name = reportPath.getFileName().toString();
		String csvName = name.startsWith("gametest-report") && name.endsWith(".xml")
				? "gametest-cpu" + name.substring("gametest-report".length(), name.length() - 4) + ".csv"
				: (name.endsWith(".xml") ? name.substring(0, name.length() - 4) : name) + "-cpu.csv";
		Path out = reportPath.resolveSibling(csvName);
		List<Map.Entry<String, Entry>> rows;
		synchronized (ENTRIES) {
			rows = new ArrayList<>(ENTRIES.entrySet());
		}
		rows.sort((a, b) -> Long.compare(b.getValue().cpu, a.getValue().cpu));
		long sum = 0;
		StringBuilder sb = new StringBuilder("id,cpu_ms,ticks,wall_ms,setup_cpu_ms\n");
		for (Map.Entry<String, Entry> r : rows) {
			Entry e = r.getValue();
			sum += e.cpu;
			sb.append(r.getKey()).append(',').append(ms(e.cpu)).append(',').append(e.ticks).append(',').append(ms(e.wall))
					.append(',').append(ms(e.setupCpu)).append('\n');
		}
		Thread st = serverThread;
		long serverCpu = -1;
		try {
			if (st != null && ManagementFactory.getThreadMXBean().isThreadCpuTimeSupported()) {
				serverCpu = ManagementFactory.getThreadMXBean().getThreadCpuTime(st.threadId());
			}
		} catch (UnsupportedOperationException ignored) {
		}
		long processCpu = -1;
		if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
			processCpu = os.getProcessCpuTime();
		}
		sb.append("# clock: ").append(CpuClock.kind()).append('\n');
		sb.append("# tests_cpu_ms: ").append(ms(sum)).append('\n');
		sb.append("# server_thread_cpu_ms: ").append(serverCpu < 0 ? "n/a" : ms(serverCpu)).append('\n');
		sb.append("# process_cpu_ms: ").append(processCpu < 0 ? "n/a" : ms(processCpu)).append('\n');
		sb.append("# wall_ms_since_first_test_class_load: ").append(ms(System.nanoTime() - START_WALL)).append('\n');
		try {
			Files.createDirectories(out.getParent());
			Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			System.err.println("a1016_02: could not write " + out + ": " + e);
		}
	}

	private static String ms(long nanos) {
		return String.format(Locale.ROOT, "%.3f", nanos / 1e6);
	}
}
