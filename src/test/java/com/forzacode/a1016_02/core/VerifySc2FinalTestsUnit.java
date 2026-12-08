package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import com.forzacode.a1016_02.A1016_02;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link VerifySc2FinalTests} (no world needed). */
class VerifySc2FinalTestsUnit {
	/**
	 * V-1: Iris draws a pipeline it was never told about outside the pack's buffers (an ERROR in the log and a stray line
	 * on screen). Every class that builds a pipeline or render type of its own asks whether a pack is in use (and then
	 * draws through vanilla's), and the mod's shaders are the ones checked under a pack: a new one needs the same check
	 * ({@code ./gradlew runDevGallery -Pgallery.iris}, docs "How to use the gallery").
	 */
	@Test
	void everyPipelineOfTheModsOwnStepsAsideForAShaderpack() throws Exception {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found");
		List<String> own = new ArrayList<>();
		List<String> unchecked = new ArrayList<>();
		try (Stream<Path> walk = Files.walk(sources)) {
			for (Path file : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				String code = VerifySc2SideTests.code(Files.readString(file));
				if (file.getFileName().toString().equals("RenderTypeInvoker.java") || VerifySc2FinalTests.OWN_PIPELINE.stream().noneMatch(code::contains)) {
					continue;
				}
				String rel = sources.relativize(file).toString().replace('\\', '/');
				own.add(rel);
				if (VerifySc2FinalTests.PACK_CHECK.stream().noneMatch(code::contains)) {
					unchecked.add(rel);
				}
			}
		}
		assertTrue(own.contains("com/forzacode/a1016_02/entity/client/HimEyesLayer.java"), "the scan missed the eyes' pipeline: " + own);
		assertTrue(unchecked.isEmpty(), "a pipeline of the mod's own is drawn under a shaderpack too: " + unchecked);

		Path shaders = sources.getParent().resolve("resources/assets/a1016_02/shaders");
		List<String> found = new ArrayList<>();
		if (Files.isDirectory(shaders)) {
			try (Stream<Path> walk = Files.walk(shaders)) {
				walk.filter(Files::isRegularFile).forEach(p -> found.add(shaders.relativize(p).toString().replace('\\', '/')));
			}
		}
		Collections.sort(found);
		assertTrue(found.equals(VerifySc2FinalTests.SHADERS_CHECKED), "the mod's shaders changed; check them under Iris (runDevGallery -Pgallery.iris) and update this list: "
				+ found);

		// Without Iris (the test server has none) no pack is in use, so the eyes keep their own pass.
		Class<?> iris = Class.forName("com.forzacode.a1016_02.entity.client.IrisShaders");
		Method inUse = iris.getDeclaredMethod("packInUse");
		inUse.setAccessible(true);
		assertTrue(Boolean.FALSE.equals(inUse.invoke(null)), "a shaderpack in use without Iris");
	}

	/**
	 * V-3: a line of the mod's logger reaches the root's appenders (the log files, the console) before, during and after
	 * a capture, nested ones too, and the logger's config is as it was once the last one closes.
	 */
	@Test
	void theModsLinesStillReachTheLogFilesDuringAndAfterACapture() {
		LoggerContext context = ((Logger) LogManager.getLogger(A1016_02.MOD_ID)).getContext();
		LoggerConfig before = context.getConfiguration().getLoggerConfig(A1016_02.MOD_ID);
		String token = UUID.randomUUID().toString().substring(0, 8);
		List<String> atRoot = Collections.synchronizedList(new ArrayList<>());
		AbstractAppender probe = new AbstractAppender("a1016-root-probe-" + token, null, null, true, Property.EMPTY_ARRAY) {
			@Override
			public void append(LogEvent event) {
				String message = event.getMessage().getFormattedMessage();
				if (message.contains(token)) {
					atRoot.add(message.substring(message.indexOf(':') + 2, message.indexOf(token) - 1));
				}
			}
		};
		probe.start();
		LoggerConfig root = context.getConfiguration().getRootLogger();
		root.addAppender(probe, null, null);
		try {
			A1016_02.LOGGER.info("[a1016] probe: before {}", token);
			try (LogCapture capture = LogCapture.open()) {
				A1016_02.LOGGER.info("[a1016] probe: inside {}", token);
				assertTrue(capture.shown().stream().anyMatch(l -> l.message().contains("inside " + token)), "the capture missed its line");
			}
			A1016_02.LOGGER.info("[a1016] probe: after {}", token);
			try (LogCapture outer = LogCapture.open()) {
				try (LogCapture inner = LogCapture.open()) {
					A1016_02.LOGGER.info("[a1016] probe: nested {}", token);
					assertTrue(VerifySc2FinalTests.probes(inner, token) == 1 && VerifySc2FinalTests.probes(outer, token) == 1, "the nested captures: " + inner.shown() + " / " + outer.shown());
				}
				A1016_02.LOGGER.info("[a1016] probe: outer {}", token);
				assertTrue(VerifySc2FinalTests.probes(outer, token) == 2, "the outer capture after the inner closed: " + outer.shown());
			}
			A1016_02.LOGGER.info("[a1016] probe: last {}", token);
		} finally {
			root.removeAppender(probe.getName());
			probe.stop();
		}
		assertTrue(atRoot.equals(List.of("before", "inside", "after", "nested", "outer", "last")), "what reached the root's appenders: " + atRoot);
		LoggerConfig after = context.getConfiguration().getLoggerConfig(A1016_02.MOD_ID);
		assertTrue(after.getName().equals(before.getName()) && after.isAdditive() == before.isAdditive(),
				"the logger's config was " + before.getName() + " (additive " + before.isAdditive() + "), is " + after.getName() + " (additive " + after.isAdditive() + ")");
	}
}
