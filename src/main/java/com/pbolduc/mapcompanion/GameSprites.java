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

import com.google.inject.*;
import java.awt.image.*;
import java.util.*;
import java.util.function.*;
import javax.annotation.*;
import javax.swing.*;
import lombok.*;
import net.runelite.api.Skill;
import net.runelite.client.game.*;
import net.runelite.client.util.*;
import static com.pbolduc.mapcompanion.DropLuckPanel.MONSTER_ICON;

/**
 * The game's own pictures for the sidebar and the box over the game: an item's sprite from
 * {@link ItemManager}, and an interface sprite — a world-map icon, a spell — from {@link SpriteManager}.
 *
 * <p>Only from the client's own cache, never from the map. A picture per search row or route step
 * fetched from a server would be a request to a third party on every search, for a sprite the game already holds on this machine.
 *
 * <p>Both managers answer later: an item sprite loads on the client thread, and an interface sprite
 * is read there once the cache is up. Each picture is set on its label on the event thread when it
 * arrives, so a row is laid out at once with an empty slot of the right size and fills in. A box
 * drawn over the game is handed its picture on the client thread instead, where it is drawn.
 */
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
class GameSprites implements DropLuckPanel.Pictures
{
	@Nullable
	private final ItemManager items;
	@Nullable
	private final SpriteManager sprites;
	@Nullable
	private final SkillIconManager skills;

	/**
	 * A skill's small icon, the one the game draws beside a level, by the skill's name as the map
	 * words it ("Woodcutting"). A name that is no skill gets no picture.
	 */
	void skill(JLabel label, String name, int box)
	{
		if (skills == null || name == null)
		{
			return;
		}
		Skill skill;
		try
		{
			skill = Skill.valueOf(name.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException notASkill)
		{
			return;
		}
		show(label, skills.getSkillImage(skill, true), box);
	}

	/** An item's sprite, shrunk to fit {@code box} square when it is larger, on {@code label}. */
	void item(JLabel label, int itemId, int box)
	{
		if (items == null || itemId <= 0)
		{
			return;
		}
		var image = items.getImage(itemId);
		image.onLoaded(() -> show(label, image, box));
		show(label, image, box);
	}

	/**
	 * An item's sprite by its exact name, for an item the map names no id for — a drop no shop
	 * stocks, such as an abyssal whip. Asked of the client's own table of tradeable items, and only a
	 * name that is exactly one item there gets a picture; anything else gets none rather than the
	 * nearest spelling's.
	 */
	void itemNamed(JLabel label, String name, int box)
	{
		if (items == null)
		{
			return;
		}
		Integer found = null;
		for (var price : items.search(name))
		{
			if (price.getName().equalsIgnoreCase(name))
			{
				if (found != null && found != price.getId())
				{
					return;
				}
				found = price.getId();
			}
		}
		if (found != null)
		{
			item(label, found, box);
		}
	}

	/** The items game-reads.txt pictures by name, because the price index cannot. */
	private static final List<String[]> TRAVEL_ITEMS = GameReads.rows("item");

	/** Diary rings are not in the tradeable price index; the map also calls lunar tablets "tablet". */
	void farmTravelItem(JLabel label, String name, int box)
	{
		int known = farmTravelItemId(name);
		if (known > 0)
		{
			item(label, known, box);
		}
		else
		{
			itemNamed(label, name, box);
		}
	}

	static int farmTravelItemId(String name)
	{
		for (var row : TRAVEL_ITEMS)
		{
			if (row[0].equalsIgnoreCase(name))
			{
				return GameReads.ids(row[1])[0];
			}
		}
		return 0;
	}

	/** An interface sprite — its archive in {@code net.runelite.api.gameval.SpriteID}, frame 0. */
	void sprite(JLabel label, int spriteId, int box)
	{
		sprite(spriteId, box, image -> paint(label::setIcon, image));
	}

	/** The same, on a button: a filter chip that carries the game's own mark beside its word. */
	void sprite(AbstractButton button, int spriteId, int box)
	{
		sprite(spriteId, box, image -> paint(button::setIcon, image));
	}

	/**
	 * An item's sprite for a box drawn over the game, fitted to {@code box} and handed to {@code use}
	 * on the client thread once the client has drawn it. Never the blank image the item cache hands
	 * out first: a box drawn every frame draws nothing in its place until this answers.
	 */
	void item(int itemId, int box, Consumer<BufferedImage> use)
	{
		if (items == null || itemId <= 0)
		{
			return;
		}
		var image = items.getImage(itemId);
		if (image != null)
		{
			image.onLoaded(() -> use.accept(fit(image, box)));
		}
	}

	/**
	 * An interface sprite for a box drawn over the game, fitted and handed to {@code use} once read:
	 * at once when the client holds it already, and otherwise on the client thread.
	 */
	void sprite(int spriteId, int box, Consumer<BufferedImage> use)
	{
		if (sprites == null || spriteId <= 0)
		{
			return;
		}
		sprites.getSpriteAsync(spriteId, 0, (Consumer<BufferedImage>) image ->
		{
			if (image != null)
			{
				use.accept(fit(image, box));
			}
		});
	}

	/** Set on the event thread, at the sprite's own size when it fits, so pixel art stays crisp. */
	static void show(JLabel label, @Nullable BufferedImage image, int box)
	{
		if (image == null)
		{
			return;
		}
		paint(label::setIcon, fit(image, box));
	}

	private static void paint(Consumer<Icon> apply, BufferedImage image)
	{
		SwingUtilities.invokeLater(() -> apply.accept(new ImageIcon(image)));
	}

	static BufferedImage fit(BufferedImage image, int box)
	{
		return image.getWidth() <= box && image.getHeight() <= box
			? image : ImageUtil.resizeImage(image, box, box, true);
	}

	@Override
	public BufferedImage image(int itemId, Runnable loaded)
	{
		var image = items == null ? null : items.getImage(itemId);
		if (image != null)
		{
			image.onLoaded(loaded);
		}
		return image;
	}

	@Override
	public boolean hasMonster(String npc)
	{
		return MonsterIcons.spriteFor(npc) != null ? sprites != null : items != null && MonsterIcons.itemFor(npc) > 0;
	}

	@Override
	public void monster(String npc, JLabel label)
	{
		var id = MonsterIcons.spriteFor(npc);
		if (id == null)
		{
			/* On a boss icon's square, which is the room held for it: an item is wider than it is tall. */
			item(MonsterIcons.itemFor(npc), MONSTER_ICON,
				image -> paint(label::setIcon, ImageUtil.resizeCanvas(image, MONSTER_ICON, MONSTER_ICON)));
		}
		else if (sprites != null)
		{
			sprites.addSpriteTo(label, id, 0);
		}
	}
}
