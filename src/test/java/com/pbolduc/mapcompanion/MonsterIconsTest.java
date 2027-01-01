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

import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.ItemID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** The game's picture for the log's and the Slayer tasks' names: a boss's hiscore icon, or the item drawn of it. */
public class MonsterIconsTest
{
	@Test
	public void aBossHasTheHiscoresIcon()
	{
		assertEquals(Integer.valueOf(4291), MonsterIcons.spriteFor("Nex"));
		assertEquals(Integer.valueOf(4288), MonsterIcons.spriteFor("Chambers of Xeric"));
		assertEquals("the Theatre's own 'the' is not an article", Integer.valueOf(4290), MonsterIcons.spriteFor("Theatre of Blood"));
	}

	@Test
	public void theLogsOwnNamesFindTheirBoss()
	{
		assertEquals(MonsterIcons.spriteFor("Barrows Chests"), MonsterIcons.spriteFor("Barrows"));
		assertEquals(MonsterIcons.spriteFor("The Gauntlet"), MonsterIcons.spriteFor("Crystalline Hunllef"));
		assertEquals(MonsterIcons.spriteFor("The Corrupted Gauntlet"), MonsterIcons.spriteFor("Corrupted Hunllef"));
		assertEquals(MonsterIcons.spriteFor("Vardorvis"), MonsterIcons.spriteFor("Vardorvis (awakened)"));
		assertEquals(MonsterIcons.spriteFor("The Royal Titans"), MonsterIcons.spriteFor("Royal Titans"));
		assertEquals(MonsterIcons.spriteFor("The Royal Titans"), MonsterIcons.spriteFor("Branda the Fire Queen"));
	}

	@Test
	public void aMonsterTheHiscoresDoNotNameHasNone()
	{
		assertNull(MonsterIcons.spriteFor("Abyssal demon"));
		assertNull(MonsterIcons.spriteFor("Chicken"));
	}

	/** A Slayer task names its boss one way, the map another and the hiscores a third. */
	@Test
	public void aSlayerTasksBossFindsItsIcon()
	{
		assertEquals(MonsterIcons.spriteFor("Kraken"), MonsterIcons.spriteFor("The Cave Kraken boss"));
		assertEquals(MonsterIcons.spriteFor("Barrows Chests"), MonsterIcons.spriteFor("Barrows brothers"));
		assertNotNull(MonsterIcons.spriteFor("The Abyssal Sire"));
		for (String gargoyle : new String[] {"Dawn", "Dusk", "Grotesque Guardians"})
		{
			assertEquals(gargoyle, MonsterIcons.spriteFor("The Grotesque Guardians"), MonsterIcons.spriteFor(gargoyle));
			assertNotNull(gargoyle, MonsterIcons.spriteFor(gargoyle));
		}
	}

	/** The task and a kill of one: the game says "Abyssal Demons" for the first and "Abyssal demon" for the other. */
	@Test
	public void anyOtherMonsterHasTheItemTheGameDrawsOfIt()
	{
		assertEquals(ItemID.SLAYERGUIDE_ABYSSALDEMON, MonsterIcons.itemFor("Abyssal Demons"));
		assertEquals(ItemID.SLAYERGUIDE_ABYSSALDEMON, MonsterIcons.itemFor("Abyssal demon"));
		assertEquals(ItemID.SLAYERGUIDE_FOSSILWYVERN, MonsterIcons.itemFor("Fossil Island Wyverns"));
		assertEquals(ItemID.SLAYERGUIDE_FOSSILWYVERN, MonsterIcons.itemFor("Long-tailed Wyvern"));
		assertEquals("none of its own, so none", 0, MonsterIcons.itemFor("Fire Giants"));
		assertEquals(0, MonsterIcons.itemFor("Chicken"));
		assertEquals("a card with no task asks too", 0, MonsterIcons.itemFor(""));
	}

	/** A name written as it is not looked up, twice, or over a boss's own icon would never be drawn. */
	@Test
	public void everyNameInTheTableIsOneThatIsLookedUp()
	{
		Set<String> names = new HashSet<>();
		for (String[] row : GameReads.rows("monster"))
		{
			for (String name : row[0].split(","))
			{
				assertEquals(MonsterIcons.key(name), name);
				assertTrue(name + " twice", names.add(name));
				assertNull(name + " has a boss icon", MonsterIcons.spriteFor(name));
				assertEquals(name, GameReads.ids(row[1])[0], MonsterIcons.itemFor(name));
			}
		}
		assertTrue("the table was read", names.size() > 100);
	}

	/** An item is drawn wider than it is tall; the room held for a picture is a boss icon's square. */
	@Test
	public void anItemFillsTheRoomHeldForABossIcon() throws Exception
	{
		JLabel label = new JLabel();
		new GameSprites(null, null, null)
		{
			@Override
			void item(int itemId, int box, Consumer<BufferedImage> use)
			{
				assertEquals(ItemID.SLAYERGUIDE_ABYSSALDEMON, itemId);
				use.accept(fit(new BufferedImage(36, 32, BufferedImage.TYPE_INT_ARGB), box));
			}
		}.monster("Abyssal demon", label);
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(DropLuckPanel.MONSTER_ICON, label.getIcon().getIconWidth());
		assertEquals(DropLuckPanel.MONSTER_ICON, label.getIcon().getIconHeight());
	}
}
