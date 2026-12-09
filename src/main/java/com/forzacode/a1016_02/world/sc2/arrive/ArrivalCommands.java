package com.forzacode.a1016_02.world.sc2.arrive;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.forzacode.a1016_02.core.CommandHooks;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /a1016 sc 34} (development only, op level 2 through the shared root; for tests and the reviewer), answering only
 * the op who ran it: the clock, the ration, the build under way and the deferred sites nearest the op (kind, distance,
 * hour, due or not, near a travelled path or not, why not now); {@code sc 34 a} forces the next arrival now
 * ({@link Arrivals#force}: the ration, the hours and the trail set aside, the where-rules kept).
 */
final class ArrivalCommands {
	/** How many sites are listed. */
	static final int LISTED = 8;

	private ArrivalCommands() {
	}

	static void register() {
		CommandHooks.register((root, context) -> root.then(Commands.literal("sc").then(Commands.literal("34").executes(ArrivalCommands::list)
				.then(Commands.literal("a").executes(ArrivalCommands::force)))));
	}

	private static int list(CommandContext<CommandSourceStack> ctx) {
		MinecraftServer server = ctx.getSource().getServer();
		Arrivals arrivals = Arrivals.LIVE;
		Arrivals.Env env = Arrivals.LIVE_ENV;
		Snapshot snapshot = env.snapshot();
		Sc34Config c = snapshot != null && snapshot.sites() != null ? snapshot.sites() : Sc34Config.get();
		ArrivalData data = env.data(server);
		double hours = env.hours(server);
		ArrivalRules.Ration r = data.ration();
		say(ctx, String.format(Locale.ROOT, "34: h %.2f, clock %s, %s; %d arrived, ration %s; trail %d cells; last: %s", hours,
				snapshot != null && Sites.open(c, snapshot.stage(), hours) ? "open" : "shut", env.gate(server) == null ? "awake" : env.gate(server),
				r.arrivals(), ArrivalRules.rationAllows(c, r, hours) ? "free" : "spent", data.trail().size(), arrivals.last()));
		ArrivalBuild b = arrivals.running();
		if (b != null) {
			say(ctx, String.format(Locale.ROOT, "34: building a %s, %s, %d of %d chunks written", b.site().kind(), b.step(), b.written().cardinality(),
					b.boxChunks().size()));
		}
		BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
		List<ArrivalRules.Site> sites = arrivals.sites(env.level(server), c, snapshot != null ? snapshot.spawn() : BlockPos.ZERO, false);
		sites.sort(Comparator.comparingDouble(s -> Sites.distance(s.box(), at.getX(), at.getZ())));
		List<ArrivalRules.Viewer> viewers = ArrivalRules.viewers(env.present(env.level(server)));
		List<BlockPos> bases = env.bases(env.level(server));
		say(ctx, "34: " + sites.size() + " deferred");
		for (ArrivalRules.Site s : sites.subList(0, Math.min(LISTED, sites.size()))) {
			String now = !Sites.mayArrive(c, s.size()) ? "never" : ArrivalRules.refusalNow(c, s.box(), viewers, bases);
			int walked = data.trail().again(s.box(), c.pathRadius, hours - c.pathHours);
			say(ctx, String.format(Locale.ROOT, "34: %s %s %.0f off, h %.1f%s, %s, %s, %s", s.kind().substring(1), s.size().name().toLowerCase(Locale.ROOT),
					Sites.distance(s.box(), at.getX(), at.getZ()), s.hour(), s.hour() < s.arrival() ? " (advanced)" : "", s.due(hours) ? "due" : "not due",
					walked == 0 ? "off the paths" : walked == 1 ? "near a path" : "near a path walked " + walked + " times", now == null ? "may arrive" : now));
		}
		return 1;
	}

	private static int force(CommandContext<CommandSourceStack> ctx) {
		say(ctx, "34 a: " + Arrivals.LIVE.force(ctx.getSource().getServer()));
		return 1;
	}

	private static void say(CommandContext<CommandSourceStack> ctx, String line) {
		ctx.getSource().sendSuccess(() -> Component.literal("[a1016] " + line), false);
	}
}
