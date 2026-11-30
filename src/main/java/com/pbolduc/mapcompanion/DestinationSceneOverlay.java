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

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.annotation.Nullable;
import javax.inject.Inject;
import net.runelite.api.*;
import net.runelite.api.Point;
import net.runelite.api.coords.*;
import net.runelite.client.ui.overlay.*;
import net.runelite.client.util.Text;
import static com.pbolduc.mapcompanion.RelayResponse.Destination;

/**
 * The destination, drawn where the player is actually looking.
 *
 * <p>The world-map point is only visible with the world map open. When the target is in the
 * loaded scene this paints the tile, and {@link Minimap} a minimap dot, so you can walk to it
 * without opening the map. They draw. That is all they do — no menu entry, no click handling.
 *
 * <p>Off the minimap, nothing. An arrow computed from a few pixels of projection is wrong by
 * a few degrees, which is worse than none, and RuneLite's own clue plugin makes the same
 * choice.
 */
public class DestinationSceneOverlay extends Overlay
{
	static final Color MARKER = new Color(245, 158, 11);

	/** Package-private for {@link Minimap}, which draws from the same client. */
	final Client client;
	private final MapCompanionConfig config;
	private final DestinationState state;

	@Inject
	private DestinationSceneOverlay(Client client, MapCompanionConfig config, DestinationState state)
	{
		this.client = client;
		this.config = config;
		this.state = state;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPriority(Overlay.PRIORITY_LOW);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Destination destination = shown(config, state);
		if (destination == null)
		{
			return null;
		}
		try
		{
			for (LocalPoint local : localPoints(client, destination))
			{
				draw(graphics, destination, local);
			}
		}
		catch (RuntimeException | LinkageError e)
		{
			/** Draw nothing. An overlay that throws is worse than one that is quiet. */
			return null;
		}
		return null;
	}

	/** The destination at one of the tiles it is drawn on: here its tile, and its name over it. */
	void draw(Graphics2D graphics, Destination destination, LocalPoint local)
	{
		String label = label(destination) + elsewhere(destination, client.getWorld());
		Polygon poly = Perspective.getCanvasTilePoly(client, local);
		if (poly != null)
		{
			OverlayUtil.renderPolygon(graphics, poly, MARKER);
		}
		Point text = Perspective.getCanvasTextLocation(client, graphics, local, label, 0);
		if (text != null)
		{
			OverlayUtil.renderTextLocation(graphics, text, label, Color.WHITE);
		}
	}

	/**
	 * The destination's dot on the minimap, from the same destination and the same tiles.
	 *
	 * <p>Its own overlay because the minimap is a widget: drawn on the scene layer with the tile, the
	 * dot was painted over by the minimap itself and never seen. Above widgets is where RuneLite's
	 * Ground Markers draws its minimap squares for the same reason.
	 */
	static final class Minimap extends DestinationSceneOverlay
	{
		@Inject
		private Minimap(Client client, MapCompanionConfig config, DestinationState state)
		{
			super(client, config, state);
			setLayer(OverlayLayer.ABOVE_WIDGETS);
		}

		@Override
		void draw(Graphics2D graphics, Destination destination, LocalPoint local)
		{
			Point mini = Perspective.localToMinimap(client, local);
			if (mini != null)
			{
				OverlayUtil.renderMinimapLocation(graphics, mini, MARKER);
			}
		}
	}

	/** The destination to draw, or null when there is none or it is not to be shown. */
	@Nullable
	static Destination shown(MapCompanionConfig config, DestinationState state)
	{
		if (!config.showDestination() && !state.hasLocalDestination())
		{
			return null;
		}
		return state.getDestination();
	}

	/**
	 * The name as drawn in the game scene, cut to a label's length: one line over the scene, where a
	 * long one would crowd a friend's screen.
	 */
	static String label(Destination destination)
	{
		String name = name(destination.name, 40);
		return name == null ? "Destination" : name;
	}

	/**
	 * A destination's name made safe to draw, here and in the step box. RuneLite reads
	 * {@code <col=…>} tags in both, and any member of the group can set the destination, so tags and
	 * control characters come out, runs of spaces close up, and the name is cut to {@code max}
	 * characters. Null when nothing is left.
	 */
	@Nullable
	static String name(@Nullable String typed, int max)
	{
		String name = typed == null ? "" : RouteWire.oneLine(Text.removeTags(typed));
		if (name.isEmpty())
		{
			return null;
		}
		return name.length() > max ? name.substring(0, max - 1) + "…" : name;
	}

	/**
	 * The destination's world, as the label and the step box add it: only while the player is on
	 * another world, where it says which to hop to. On that world it is one more thing to read.
	 */
	static String elsewhere(Destination destination, int currentWorld)
	{
		return destination.world == null || destination.world == currentWorld ? "" : " (W" + destination.world + ")";
	}

	/**
	 * Where the destination is in the loaded scene, on the floor being looked at: none when it is
	 * elsewhere, and more than one inside an instance that copies its chunk more than once.
	 *
	 * <p>The top-level world view: the destination is a tile of the world, not of a boat's deck,
	 * and it is drawn on the scene the world is loaded into. Read through {@code WorldView} rather
	 * than the client's deprecated plane and instance helpers, which assume there is only one view
	 * and are on their way out of the API.
	 */
	static List<LocalPoint> localPoints(Client client, Destination destination)
	{
		WorldView view = client.getTopLevelWorldView();
		if (view == null)
		{
			return Collections.emptyList();
		}
		WorldPoint target = new WorldPoint(destination.x, destination.y, destination.plane);
		Collection<WorldPoint> locals = WorldPoint.toLocalInstance(view, target);
		List<LocalPoint> out = new ArrayList<>(locals.size());
		for (WorldPoint wp : locals)
		{
			if (wp.getPlane() != view.getPlane())
			{
				continue;
			}
			LocalPoint local = LocalPoint.fromWorld(view, wp);
			if (local != null && view.contains(local))
			{
				out.add(local);
			}
		}
		return out;
	}
}
