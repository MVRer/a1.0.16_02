package com.forzacode.a1016_02.core;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * SC2-0a, the side rule (D-098, docs/SELF_CREATED_2.md, "Network and sync"): a dedicated server never loads a client
 * class, so (1) no class outside a client package ({@code *.client}, {@code *.mixin.client} and what is under them)
 * names a client-only class: {@code net.minecraft.client}, {@code com.mojang.blaze3d} or Fabric's client API, by import
 * or written out in its code (comments aside); (2) no mixin in a client package is listed on the common or server side
 * of its mixin config, and every one on the client side is in a client package; the {@code client} entrypoints are in
 * client packages and the {@code main} ones are not. And (3) the callers of {@code MobTamper.hunt} (D-096): only the hunts, {@code accident.sc2}. Read from
 * the mod's own sources ({@code src/main}: what a server runs; the game test sources run in development only).
 */
public class VerifySc2SideTests {
	/**
	 * What only a client has: the merged jar's packages a dedicated server's jar lacks (R12-42 added the last four: the
	 * renderer's {@code renderpearl}, Realms, and Fabric's client implementation).
	 */
	static final List<String> CLIENT_ONLY = List.of("net.minecraft.client.", "com.mojang.blaze3d.", "net.fabricmc.fabric.api.client.", "com.mojang.renderpearl.",
			"com.mojang.realmsclient.", "net.minecraft.realms.", "net.fabricmc.fabric.impl.client.");
	/** The mod's own client classes (R12-41): any of its packages with a {@code client} segment. */
	private static final Pattern MOD_CLIENT = Pattern.compile("com\\.forzacode\\.a1016_02\\.(?:[A-Za-z0-9_]+\\.)*client\\.");
	/** What {@link #clientNamed} calls a name of the mod's own client classes. */
	static final String MOD_CLIENT_NAME = "the mod's own client classes";
	/** Where {@code hunt} may be called from (and the two files that declare and implement it). */
	static final String HUNT_CALLERS = "com/forzacode/a1016_02/accident/sc2/";
	static final Set<String> HUNT_DECLARED = Set.of("com/forzacode/a1016_02/core/MobTamper.java", "com/forzacode/a1016_02/atmosphere/mob/MobTamperImpl.java");
	/** A call (or a declaration) of a method named {@code hunt}. */
	private static final Pattern HUNT_CALL = Pattern.compile("(?<![\\w$])hunt\\s*\\(");

	// --- the rules, on text ---

	/** True if the file (a path under {@code src/main/java}) is in a client package: one of its packages is {@code client}. */
	static boolean isClientPackage(String rel) {
		String[] parts = rel.split("/");
		for (int i = 0; i < parts.length - 1; i++) {
			if (parts[i].equals("client")) {
				return true;
			}
		}
		return false;
	}

	/** Each client-only prefix the source's code (comments aside) names, once each. */
	static List<String> clientNamed(String source) {
		String code = code(source);
		Set<String> named = new LinkedHashSet<>();
		for (String prefix : CLIENT_ONLY) {
			if (code.contains(prefix)) {
				named.add(prefix);
			}
		}
		if (MOD_CLIENT.matcher(code).find()) {
			named.add(MOD_CLIENT_NAME);
		}
		return List.copyOf(named);
	}

	/** The lines of every call of a method named {@code hunt} in the source's code (comments and strings aside). */
	static List<Integer> huntCalls(String source) {
		String code = code(source);
		List<Integer> lines = new ArrayList<>();
		Matcher call = HUNT_CALL.matcher(code);
		while (call.find()) {
			lines.add((int) code.substring(0, call.start()).chars().filter(c -> c == '\n').count() + 1);
		}
		return lines;
	}

	/** The source with its comments blanked (line breaks kept) and its string and char literals emptied. */
	static String code(String source) {
		StringBuilder out = new StringBuilder(source.length());
		int i = 0;
		while (i < source.length()) {
			char c = source.charAt(i);
			char next = i + 1 < source.length() ? source.charAt(i + 1) : '\0';
			if (c == '/' && next == '/') {
				while (i < source.length() && source.charAt(i) != '\n') {
					i++;
				}
			} else if (c == '/' && next == '*') {
				i += 2;
				while (i < source.length() && !(source.charAt(i) == '*' && i + 1 < source.length() && source.charAt(i + 1) == '/')) {
					if (source.charAt(i) == '\n') {
						out.append('\n');
					}
					i++;
				}
				i += 2;
			} else if (c == '"' || c == '\'') {
				boolean block = c == '"' && source.startsWith("\"\"\"", i);
				String end = block ? "\"\"\"" : String.valueOf(c);
				i += block ? 3 : 1;
				out.append(c).append(c);
				while (i < source.length() && !source.startsWith(end, i)) {
					if (source.charAt(i) == '\\') {
						i++;
					} else if (source.charAt(i) == '\n') {
						out.append('\n');
					}
					i++;
				}
				i += end.length();
			} else {
				out.append(c);
				i++;
			}
		}
		return out.toString();
	}

	static String rel(Path sources, Path file) {
		return sources.relativize(file).toString().replace('\\', '/');
	}

	static Set<String> names(JsonObject object, String key) {
		Set<String> names = new LinkedHashSet<>();
		if (object != null && object.get(key) instanceof JsonArray array) {
			for (JsonElement element : array) {
				names.add(element.isJsonPrimitive() ? element.getAsString() : element.getAsJsonObject().get("value").getAsString());
			}
		}
		return names;
	}
}
