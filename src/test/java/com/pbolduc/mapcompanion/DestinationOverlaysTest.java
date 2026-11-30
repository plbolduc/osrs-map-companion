/*
 * Copyright (c) 2026, pbolduc
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.pbolduc.mapcompanion;

import com.google.gson.Gson;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

/**
 * The destination drawn in the game: its tile and name over the scene, and its dot on the minimap,
 * which is a widget and so needs an overlay above widgets or the minimap paints over it. Both draw
 * low, wherever the destination is, and nothing at all when there is none to show, or when the
 * scene is not one they can place it in.
 */
public class DestinationOverlaysTest
{
	private final HarnessGame game = new HarnessGame();
	private final HarnessConfig config = new HarnessConfig(new HarnessStore(), "http://localhost");
	private final DestinationState state = new DestinationState(new Gson());
	private final Injector injector = Guice.createInjector(new AbstractModule()
	{
		@Override
		protected void configure()
		{
			bind(Client.class).toInstance(game.client());
			bind(MapCompanionConfig.class).toInstance(config);
			bind(DestinationState.class).toInstance(state);
		}
	});

	@Test
	public void theTileIsDrawnOverTheSceneAndTheDotOverTheMinimap()
	{
		Overlay scene = injector.getInstance(DestinationSceneOverlay.class);
		Overlay minimap = injector.getInstance(DestinationSceneOverlay.Minimap.class);
		assertEquals(OverlayLayer.ABOVE_SCENE, scene.getLayer());
		assertEquals(OverlayLayer.ABOVE_WIDGETS, minimap.getLayer());
		for (Overlay overlay : new Overlay[] {scene, minimap})
		{
			assertEquals(OverlayPosition.DYNAMIC, overlay.getPosition());
			assertEquals(Overlay.PRIORITY_LOW, overlay.getPriority(), 0f);
		}
	}

	/** No destination, then one with no scene to place it in: neither draws a pixel nor throws. */
	@Test
	public void neitherDrawsWithoutADestinationItCanPlace()
	{
		game.login("Example", 444, 3222, 3218, 0);
		Overlay[] overlays = {injector.getInstance(DestinationSceneOverlay.class), injector.getInstance(DestinationSceneOverlay.Minimap.class)};
		assertDrawsNothing(overlays);
		RelayResponse.Destination there = new RelayResponse.Destination();
		there.x = 3222;
		there.y = 3218;
		there.name = "Lumbridge";
		state.selectLocal(there);
		assertDrawsNothing(overlays);
	}

	private static void assertDrawsNothing(Overlay[] overlays)
	{
		for (Overlay overlay : overlays)
		{
			BufferedImage canvas = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
			Graphics2D graphics = canvas.createGraphics();
			assertNull(overlay.render(graphics));
			graphics.dispose();
			for (int x = 0; x < 8; x++)
			{
				for (int y = 0; y < 8; y++)
				{
					assertEquals(0, canvas.getRGB(x, y));
				}
			}
		}
	}
}
