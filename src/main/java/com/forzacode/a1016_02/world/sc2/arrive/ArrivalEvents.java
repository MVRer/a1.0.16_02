package com.forzacode.a1016_02.world.sc2.arrive;

import com.forzacode.a1016_02.core.Remains;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import net.minecraft.server.level.ServerLevel;

/**
 * The event fired when a place has been completed by an arrival (every chunk written, its start attached, the place known).
 * The director does not listen to it and nothing paces on it: an arrival changes no one's pacing, gap, quiet or tension.
 * It is a hook for code that needs to know a place arrived ({@code ArrivalEvents.ARRIVED.register((level, place) -> ...)}).
 */
public final class ArrivalEvents {
	private ArrivalEvents() {
	}

	/** A place arrived. */
	@FunctionalInterface
	public interface Arrived {
		/**
		 * Called on the server thread once an arrival is complete: every chunk written, its light settled, its start
		 * attached, the place known ({@code Remains.known}, {@code Sc2Data}) and its site built in {@code Decided}; before
		 * its crumb line is laid. Nobody is near it then (out of everyone's view when it began).
		 *
		 * @param level the level it arrived in (the overworld in play)
		 * @param place the place as it is now known
		 */
		void arrived(ServerLevel level, Remains.Place place);
	}

	public static final Event<Arrived> ARRIVED = EventFactory.createArrayBacked(Arrived.class, listeners -> (level, place) -> {
		for (Arrived listener : listeners) {
			listener.arrived(level, place);
		}
	});
}
