package com.forzacode.a1016_02.core;

import java.util.List;

/**
 * FIX-FINAL, after SC2-V (docs/SELF_CREATED_2.md, "Verified (SC2-V) and FIX-FINAL"): the mod's own render pipelines
 * step aside for an Iris shaderpack (V-1), and the tests' log capture keeps the mod's lines in the log files (V-3).
 */
public class VerifySc2FinalTests {
	/** What builds a pipeline or a render type of the mod's own, in code (comments and strings blanked). */
	static final List<String> OWN_PIPELINE = List.of("RenderPipeline.builder(", "withFragmentShader(", "withVertexShader(", "RenderTypeInvoker.");
	/** What asks whether a shaderpack draws the frame. */
	static final List<String> PACK_CHECK = List.of("IrisShaders.packInUse()", "ShaderPacks.inUse()");
	/** The mod's shaders as they were checked under Iris + Sodium + Complementary (SC2-V, FIX-FINAL). */
	static final List<String> SHADERS_CHECKED = List.of("entity/him_eyes.fsh");

	/** The capture's lines of this probe (other threads may log the mod's lines meanwhile). */
	static long probes(LogCapture capture, String token) {
		return capture.shown().stream().filter(l -> l.message().contains(token)).count();
	}
}
