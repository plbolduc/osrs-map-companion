package com.pbolduc.mapcompanion;

import com.google.inject.Binder;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JLabel;

/**
 * The renderer's stand-in for the client's sprite cache, which needs a running game.
 *
 * <p>The panel asks {@link GameSprites} for an item by id or name and an interface sprite by id;
 * this answers from the website's copies of the same files when {@code OSRS_MAP_PUBLIC} names the
 * map's {@code public} folder — {@code osrs-icons/cache/<sprite id>.png}, and the item sprites by
 * name, for the handful of ids the scenes use. Without it every picture is left empty.
 */
final class Sprites
{
	private Sprites()
	{
	}

	/** The item ids the scenes use, by the website's file for them. */
	static final Map<Integer, String> ITEMS = new HashMap<>();
	/**
	 * The spell icons the scenes use, by the website's copy of the same picture: the client's sprite
	 * cache holds the spellbook's icons, which a renderer without a running game cannot open.
	 */
	static final Map<Integer, String> SPELLS = new HashMap<>();
	/** Items the website keeps only as a travel chip, the same wiki sprite already cut to a step's 16px. */
	static final Map<Integer, String> CHIPS = new HashMap<>();

	static
	{
		ITEMS.put(314, "feather");
		ITEMS.put(32824, "osprey-feather");
		ITEMS.put(2552, "ring-of-dueling-8");
		ITEMS.put(3853, "games-necklace-8");
		ITEMS.put(24955, "barbarian-teleport-tablet");
		ITEMS.put(2722, "clue-scroll-hard");
		ITEMS.put(4151, "abyssal-whip");
		ITEMS.put(net.runelite.api.gameval.ItemID.LUNAR_TABLET_CATHERBY_TELEPORT, "catherby-teleport-tablet");
		ITEMS.put(net.runelite.api.gameval.ItemID.MYSTIC_ROBE_BOTTOM_DARK, "mystic-robe-bottom-dark");
		ITEMS.put(net.runelite.api.gameval.ItemID.TWPART3, "cannon-barrels");
		ITEMS.put(6737, "berserker-ring");
		ITEMS.put(6735, "warrior-ring");
		ITEMS.put(6739, "dragon-axe");
		ITEMS.put(net.runelite.api.gameval.ItemID.ZARYTE_VAMBRACES, "zaryte-vambraces");
		ITEMS.put(net.runelite.api.gameval.ItemID.NIHIL_HORN, "nihil-horn");
		ITEMS.put(net.runelite.api.gameval.ItemID.BROKEN_TORVA_HELM, "torva-full-helm-damaged");
		ITEMS.put(net.runelite.api.gameval.ItemID.BROKEN_TORVA_CHEST, "torva-platebody-damaged");
		ITEMS.put(net.runelite.api.gameval.ItemID.BROKEN_TORVA_LEGS, "torva-platelegs-damaged");
		ITEMS.put(net.runelite.api.gameval.ItemID.GODWARS_GODSWORD_HILT_ANCIENT, "ancient-hilt");
		ITEMS.put(net.runelite.api.gameval.ItemID.NEXPET, "nexling");
		CHIPS.put(net.runelite.api.gameval.ItemID.SAILING_LOG, "captains-log");
		CHIPS.put(net.runelite.api.gameval.ItemID.SAILING_CHARTING_SPYGLASS, "spyglass");
		CHIPS.put(net.runelite.api.gameval.ItemID.SAILING_CHARTING_CROWBAR, "crowbar");
		CHIPS.put(net.runelite.api.gameval.ItemID.SAILING_CHARTING_CURRENT_DUCK, "current-duck");
		CHIPS.put(net.runelite.api.gameval.ItemID.HUNDRED_PIRATE_DIVING_HELMET, "fishbowl-helmet");
		CHIPS.put(net.runelite.api.gameval.ItemID.SAILING_CHARTING_WEATHER_STATION_EMPTY, "portable-weather-station");
		SPELLS.put(1053, "minigame-teleport");
		SPELLS.put(net.runelite.api.gameval.SpriteID.Magicon2.LUMBRIDGE_HOME_TELEPORT, "home-teleport");
		SPELLS.put(net.runelite.api.gameval.SpriteID.MagicNecroOn.DRAYNOR_MANOR_TELEPORT, "draynor-manor-teleport");
		CHIPS.put(32399, "sailors-amulet");
		CHIPS.put(11140, "karamja-gloves");
		CHIPS.put(13103, "karamja-gloves");
		CHIPS.put(11866, "slayer-ring");
		CHIPS.put(12642, "lumberyard-teleport");
		CHIPS.put(12409, "tai-bwo-wannai-teleport");
		CHIPS.put(11745, "teleport-tab-brimhaven");
		CHIPS.put(11978, "amulet-of-glory");
		CHIPS.put(19476, "achievement-diary-cape");
		CHIPS.put(9813, "quest-cape");
		CHIPS.put(12403, "digsite-teleport");
		CHIPS.put(9948, "hunter-cape");
		CHIPS.put(12404, "feldip-hills-teleport");
		CHIPS.put(13393, "xerics-talisman");
		CHIPS.put(22941, "radas-blessing");
		// The website uses one book for both forms. RuneLite looks up the actual item.
		CHIPS.put(net.runelite.api.gameval.ItemID.VEOS_KHAREDSTS_MEMOIRS, "book-of-the-dead");
		CHIPS.put(net.runelite.api.gameval.ItemID.RING_OF_SHADOWS, "ring-of-shadows");
		CHIPS.put(net.runelite.api.gameval.ItemID.NZONE_TELETAB_RIMMINGTON, "teleport-tab-rimmington");
	}

	/** A picture kept beside this file, by its name there; null for one that is not. */
	static BufferedImage kept(String name)
	{
		return read("docs/review-evidence/sidebar-polish-2026-10-29", "sprites/" + name + ".png");
	}

	/** The same item sprite that the live client's ItemManager supplies to Drop luck. */
	static BufferedImage itemImage(int itemId)
	{
		String name = ITEMS.get(itemId);
		return name == null ? null : read(System.getenv("OSRS_MAP_PUBLIC"), "osrs-items/1x/" + name + ".png");
	}

	/**
	 * A monster's picture as GameSprites gives it: a boss's icon, or the item drawn of it on a boss icon's
	 * square. Both are kept beside this file as the game cache holds them, and a monster with neither there
	 * is drawn as one the client has no picture of.
	 */
	static BufferedImage monster(String npc)
	{
		Integer boss = MonsterIcons.spriteFor(npc);
		BufferedImage picture = kept(boss != null ? boss.toString() : "item-" + MonsterIcons.itemFor(npc));
		return boss != null || picture == null ? picture
			: net.runelite.client.util.ImageUtil.resizeCanvas(GameSprites.fit(picture, DropLuckPanel.MONSTER_ICON),
				DropLuckPanel.MONSTER_ICON, DropLuckPanel.MONSTER_ICON);
	}

	/** Drop luck's own pictures: an item's sprite and a monster's. */
	static DropLuckPanel.Pictures dropLuck()
	{
		return new DropLuckPanel.Pictures()
		{
			@Override
			public BufferedImage image(int itemId, Runnable loaded)
			{
				return itemImage(itemId);
			}

			@Override
			public boolean hasMonster(String npc)
			{
				return Sprites.monster(npc) != null;
			}

			@Override
			public void monster(String npc, JLabel label)
			{
				label.setIcon(new javax.swing.ImageIcon(Sprites.monster(npc)));
			}
		};
	}

	static void bind(Binder binder)
	{
		String root = System.getenv("OSRS_MAP_PUBLIC");
		binder.bind(GameSprites.class).toInstance(new GameSprites(null, null, null)
		{
			@Override
			public boolean hasMonster(String npc)
			{
				return Sprites.monster(npc) != null;
			}

			@Override
			public void monster(String npc, JLabel label)
			{
				label.setIcon(new javax.swing.ImageIcon(Sprites.monster(npc)));
			}

			@Override
			void item(JLabel label, int itemId, int box)
			{
				String name = ITEMS.get(itemId);
				if (name != null)
				{
					show(label, read(root, "osrs-items/1x/" + name + ".png"), box);
				}
				else if (CHIPS.containsKey(itemId))
				{
					show(label, read(root, "osrs-icons/1x/" + CHIPS.get(itemId) + ".png"), box);
				}
				else
				{
					/* A crate, which the website keeps no copy of: kept beside this file, drawn from the game cache. */
					show(label, kept("item-" + itemId), box);
				}
			}

			@Override
			void itemNamed(JLabel label, String name, int box)
			{
				show(label, read(root, "osrs-items/1x/" + name.toLowerCase().replace("'", "").replace(' ', '-') + ".png"), box);
			}

			@Override
			void sprite(JLabel label, int spriteId, int box)
			{
				BufferedImage star = worldStar(spriteId);
				if (star != null)
				{
					show(label, star, box);
					return;
				}
				/*
				 * The combat tab's crossed swords is the one sprite the website keeps under a name of its own.
				 * It also stands in for the multi-combat zone's swords, which the website has no copy of.
				 */
				BufferedImage kept = read(root, spriteId == net.runelite.api.gameval.SpriteID.SideIcons.COMBAT
					|| spriteId == net.runelite.api.gameval.SpriteID.OVERLAY_MULTIWAY
					? "osrs-icons/1x/skill-combat.png" : SPELLS.containsKey(spriteId)
					? "osrs-icons/1x/" + SPELLS.get(spriteId) + ".png" : "osrs-icons/cache/" + spriteId + ".png");
				/*
				 * The walking boot and the two Sailing boats a step is drawn by: sprites the website keeps
				 * no copy of, so they are kept beside this file, as the game cache holds them.
				 */
				show(label, kept != null ? kept
					: kept(Integer.toString(spriteId)), box);
			}

			@Override
			void sprite(javax.swing.AbstractButton button, int spriteId, int box)
			{
				BufferedImage star = worldStar(spriteId);
				if (star != null)
				{
					javax.swing.SwingUtilities.invokeLater(() -> button.setIcon(new javax.swing.ImageIcon(fit(star, box))));
				}
			}

			@Override
			void skill(JLabel label, String name, int box)
			{
				if (name == null)
				{
					return;
				}
				show(label, read(root, "osrs-icons/1x/skill-" + name.toLowerCase() + ".png"), box);
			}
		});
	}

	/**
	 * The world switcher's stars are not among the website's files, so the renderer paints a stand-in
	 * of each one's colour and size, in the website's own colours for them: gold for members, grey
	 * for free, solid red for PvP and a red outline for Deadman. The client draws the game's own
	 * sprite. Null for any other sprite.
	 */
	static BufferedImage worldStar(int spriteId)
	{
		boolean members = spriteId == net.runelite.api.gameval.SpriteID.WorldswitcherStars.MEMBERS;
		boolean free = spriteId == net.runelite.api.gameval.SpriteID.WorldswitcherStars.FREE;
		boolean pvp = spriteId == net.runelite.api.gameval.SpriteID.WorldswitcherStars.PVP;
		boolean deadman = spriteId == net.runelite.api.gameval.SpriteID.WorldswitcherStars.DEADMAN;
		if (!members && !free && !pvp && !deadman)
		{
			return null;
		}
		BufferedImage star = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = star.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
		java.awt.Polygon shape = new java.awt.Polygon();
		for (int i = 0; i < 10; i++)
		{
			double r = i % 2 == 0 ? 6.4 : 2.7;
			double a = Math.PI / 2 + i * Math.PI / 5;
			shape.addPoint((int) Math.round(6.5 + r * Math.cos(a)), (int) Math.round(6.5 - r * Math.sin(a)));
		}
		g.setColor(members ? new java.awt.Color(0xF5C542) : free ? new java.awt.Color(0xC9CDD3) : new java.awt.Color(0xE02020));
		if (deadman)
		{
			g.drawPolygon(shape);
		}
		else
		{
			g.fillPolygon(shape);
		}
		g.dispose();
		return star;
	}

	static BufferedImage read(String root, String path)
	{
		if (root == null)
		{
			return null;
		}
		try
		{
			File file = new File(root, path);
			return file.isFile() ? ImageIO.read(file) : null;
		}
		catch (Exception e)
		{
			return null;
		}
	}
}
