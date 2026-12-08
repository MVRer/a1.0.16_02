package com.forzacode.a1016_02.entity;

import com.forzacode.a1016_02.entity.sc.NamelessRules;

/**
 * Review R8 (the self-created layer, client and multiplayer), each test failing on {@code self-created} at 5348ede.
 * The drawn fog is atmosphere's own math on vanilla's overworld fog ({@link ScreenshotPlainTests#drawnDuskFog}, as
 * {@code ClientAtmosphere.applyFog} draws it); the armed client reads that frame's fog ({@code NamelessClient.readFog})
 * and asks {@link NamelessRules#hides} with it.
 *
 * <p>Fixed in review (FIX-SC-B): the client reads the drawn fog's own cover of a friend ({@code ScreenshotSpot.Fog.value},
 * each fog on its own, as FIX-PLAIN does), and tells the server where that fog covers {@code fogShare} of a player
 * ({@link NamelessRules#reach}, {@code NamelessReachPayload}); {@code Nameless.fit} refuses when that leaves no band
 * ({@link NamelessRules#bandRefusal}). The test asks the card's whole fit, its rules and then the band from the client's
 * report, and the client's rule with the drawn fog.
 */
public class R8SelfCreatedClientTests {
}
