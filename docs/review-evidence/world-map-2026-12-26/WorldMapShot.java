package com.pbolduc.mapcompanion;

import com.google.gson.Gson;
import com.pbolduc.mapcompanion.CompanionSnapshot.Boat;
import com.pbolduc.mapcompanion.RelayResponse.MemberDot;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.worldmap.WorldMap;
import net.runelite.api.worldmap.WorldMapData;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.overlay.worldmap.WorldMapOverlay;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;

/**
 * Paints the README's world map: four made-up friends, their next meetup and the player's boat
 * between Falador, Varrock and Lumbridge, the pointer on Cara.
 *
 * <p>Every pin, its place, the ones held at the edge and the words under the pointer are drawn by the
 * plugin's own {@link GroupMarkers}, {@link DestinationMarker}, {@link BoatPins} and {@link MapEdge}
 * through RuneLite's own {@link WorldMapOverlay}, at the size the game draws them and at double
 * resolution. The ground under them is not the game's window: it is the website's clean base map, one
 * 256px square for each 64 by 64 tiles of the surface, named {@code <region x>_<region y>.png}. The
 * map project's {@code TileExport} makes them from the game cache, with no icon and no label, so the
 * game's own map icons are missing here. They are not kept in this repository.
 *
 * <p>Reproduce from the plugin root after {@code ./gradlew harnessJar}, as SidebarPolishShot's class
 * comment does, compiling this file with it, then {@code java … com.pbolduc.mapcompanion.WorldMapShot
 * <out folder> <folder of squares>}.
 */
public class WorldMapShot
{
	private static final Rectangle VIEW = new Rectangle(0, 0, 520, 330);
	private static final WorldPoint MIDDLE = new WorldPoint(3140, 3285, 0), CARA = new WorldPoint(3224, 3229, 0);
	private static final float ZOOM = 1.5f;

	public static void main(String[] args) throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		Client client = client(new HarnessGame().client(), new Point(
			(int) (VIEW.getCenterX() + (CARA.getX() - MIDDLE.getX()) * ZOOM),
			(int) (VIEW.getCenterY() + (MIDDLE.getY() - CARA.getY()) * ZOOM) - 12));
		ClientThread now = new ClientThread()
		{
			@Override
			public void invoke(Runnable action)
			{
				action.run();
			}

			@Override
			public void invokeLater(Runnable action)
			{
				action.run();
			}
		};
		WorldMapPointManager points = new WorldMapPointManager();
		MapEdge edge = new MapEdge(client);

		DestinationState destinations = new DestinationState(new Gson());
		destinations.acceptSocial(meetup(), true);
		DestinationRoute route = new DestinationRoute();
		HarnessConfig config = new HarnessConfig(new HarnessStore(), "http://127.0.0.1:9");
		config.set("showDestination", true);
		DestinationMarker marker = new DestinationMarker(points, destinations, config, now, route,
			new FarmRunRoute(new FarmRunState(), destinations, route, now));
		marker.edge = edge;
		marker.sync();
		GroupMarkers friends = new GroupMarkers(points, now);
		friends.edge = edge;
		friends.show(Arrays.asList(
			friend("Cara", "#e11d48", CARA.getX(), CARA.getY(), 302, false),
			friend("Dax", "#2563eb", 3429, 3537, 416, false),
			/* Not heard from lately: his pin is drawn faded. */
			friend("Rob", "#16a34a", 3164, 3487, 302, true),
			friend("Mina", "#d97706", 3013, 3355, 330, false)));
		Boat boat = new Boat();
		boat.slot = 1;
		boat.port = "Port Sarim";
		new BoatPins(points, now).sync(Collections.singletonList(boat));

		var made = WorldMapOverlay.class.getDeclaredConstructor(Client.class, WorldMapPointManager.class);
		made.setAccessible(true);
		WorldMapOverlay overlay = made.newInstance(client, points);
		/* The first pass finds which pins the edge holds, which change their picture for the second. */
		overlay.render(new BufferedImage(VIEW.width, VIEW.height, BufferedImage.TYPE_INT_ARGB).createGraphics());
		BufferedImage image = new BufferedImage(VIEW.width * 2, VIEW.height * 2, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.scale(2, 2);
		ground(g, new File(args[1]));
		g.setFont(FontManager.getRunescapeFont());
		overlay.render(g);
		g.dispose();
		File file = new File(args[0], "world-map-friends.png");
		ImageIO.write(image, "png", file);
		System.out.println(file + " " + VIEW.width + "x" + VIEW.height);
		System.exit(0);
	}

	/** The squares in view, each 64 tiles a side. A missing one is an error, not a hole in the picture. */
	private static void ground(Graphics2D g, File squares) throws Exception
	{
		double side = 64 * ZOOM;
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		for (int rx = left(0) / 64; rx <= left(VIEW.width) / 64; rx++)
		{
			for (int ry = top(VIEW.height) / 64; ry <= top(0) / 64; ry++)
			{
				g.drawImage(ImageIO.read(new File(squares, rx + "_" + ry + ".png")),
					(int) Math.round(VIEW.getCenterX() + (rx * 64 - MIDDLE.getX()) * ZOOM),
					(int) Math.round(VIEW.getCenterY() + (MIDDLE.getY() - (ry * 64 + 64)) * ZOOM),
					(int) Math.ceil(side), (int) Math.ceil(side), null);
			}
		}
	}

	/** The game tile a pixel of the view stands on, across and down. */
	private static int left(int x)
	{
		return (int) Math.floor(MIDDLE.getX() + (x - VIEW.getCenterX()) / ZOOM);
	}

	private static int top(int y)
	{
		return (int) Math.floor(MIDDLE.getY() - (y - VIEW.getCenterY()) / ZOOM);
	}

	private static MemberDot friend(String name, String colour, int x, int y, int world, boolean stale)
	{
		MemberDot dot = new MemberDot();
		dot.id = "member-" + name.toLowerCase();
		dot.name = name;
		dot.colour = colour;
		dot.x = x;
		dot.y = y;
		dot.world = world;
		dot.stale = stale;
		return dot;
	}

	private static RelayResponse.StreamDirective meetup()
	{
		RelayResponse.Meetup meetup = new RelayResponse.Meetup();
		meetup.id = "barrows";
		meetup.title = "Barrows run";
		meetup.near = "near Varrock West bank";
		meetup.world = 302;
		meetup.x = 3185;
		meetup.y = 3436;
		meetup.startsAtMs = System.currentTimeMillis() + 80 * 60_000L;
		meetup.mine = "going";
		meetup.who = new ArrayList<>();
		RelayResponse.StreamDirective directive = new RelayResponse.StreamDirective();
		directive.relayEpoch = "fixture-relay-epoch";
		directive.roster = new ArrayList<>();
		directive.events = new ArrayList<>(Collections.singletonList(meetup));
		return directive;
	}

	/** The harness's client with its world map open on {@link #MIDDLE}, filling the view, and a pointer over it. */
	private static Client client(Client game, Point pointer)
	{
		WorldMapData data = answer(WorldMapData.class, "surfaceContainsPosition", true);
		WorldMap map = answer(WorldMap.class, "getWorldMapData", data,
			"getWorldMapPosition", new Point(MIDDLE.getX(), MIDDLE.getY()), "getWorldMapZoom", ZOOM);
		Widget window = answer(Widget.class, "getBounds", VIEW, "isHidden", false);
		return (Client) Proxy.newProxyInstance(WorldMapShot.class.getClassLoader(), new Class<?>[]{Client.class}, (proxy, method, args) ->
		{
			switch (method.getName())
			{
				case "getWidget":
					return args.length == 1 && (args[0].equals(InterfaceID.Worldmap.MAP_CONTAINER)
						|| args[0].equals(InterfaceID.Worldmap.BOTTOM_GRAPHIC0)) ? window : null;
				case "getWorldMap":
					return map;
				case "getCanvasWidth":
					return VIEW.width;
				case "getCanvasHeight":
					return VIEW.height;
				case "getMouseCanvasPosition":
					return pointer;
				default:
					try
					{
						return method.invoke(game, args);
					}
					catch (InvocationTargetException e)
					{
						throw e.getCause();
					}
			}
		});
	}

	/** A game interface that answers the methods named and nothing else. */
	private static <T> T answer(Class<T> type, Object... answers)
	{
		return type.cast(Proxy.newProxyInstance(WorldMapShot.class.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
		{
			for (int i = 0; i < answers.length; i += 2)
			{
				if (answers[i].equals(method.getName()))
				{
					/* RuneLite moves the rectangle it is given, and a widget hands out a new one each time. */
					return answers[i + 1] instanceof Rectangle ? new Rectangle((Rectangle) answers[i + 1]) : answers[i + 1];
				}
			}
			Class<?> back = method.getReturnType();
			return back == boolean.class ? (Object) false : back == int.class ? (Object) 0 : back.isInstance(proxy) ? proxy : null;
		}));
	}
}
