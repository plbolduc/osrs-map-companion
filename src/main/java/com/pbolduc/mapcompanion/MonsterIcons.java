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

import java.util.*;
import javax.annotation.*;
import lombok.experimental.*;
import net.runelite.client.hiscore.*;

/**
 * A monster's picture: the game's own boss icon, the one its hiscores and RuneLite's hiscore panel
 * show, and for any other monster the item that pictures it in the game's Slayer guide, where there
 * is one. Both are read from the game's own files by RuneLite. Nothing is bundled or fetched, so a
 * monster the game keeps no picture of has none.
 */
@UtilityClass
class MonsterIcons
{
	/** Hiscore name to its sprite, by {@link #key}. */
	private final Map<String, Integer> SPRITES = new HashMap<>();
	/** The log's names the hiscores spell another way: the Gauntlet's chest counts as a Hunllef kill. */
	private final Map<String, String> SAME = new HashMap<>();
	/** The item that pictures a monster with no boss icon, by {@link #key}. */
	private final Map<String, Integer> ITEMS = new HashMap<>();

	static
	{
		for (HiscoreSkill skill : HiscoreSkill.values())
		{
			if (skill.getType() == HiscoreSkillType.BOSS && skill.getSpriteId() > 0)
			{
				SPRITES.putIfAbsent(key(skill.getName()), skill.getSpriteId());
			}
		}
		for (var row : GameReads.rows("boss"))
		{
			SAME.put(row[0], row[1]);
		}
		for (var row : GameReads.rows("monster"))
		{
			for (var name : row[0].split(","))
			{
				ITEMS.put(name, GameReads.ids(row[1])[0]);
			}
		}
	}

	/** The sprite of a monster's icon, or null for one the hiscores do not name. */
	@Nullable
	Integer spriteFor(String npc)
	{
		String key = key(npc);
		return SPRITES.get(SAME.getOrDefault(key, key));
	}

	/** The item that pictures a monster the hiscores do not name, or zero for none. */
	int itemFor(String npc)
	{
		return ITEMS.getOrDefault(key(npc), 0);
	}

	/** Lower case, without "the" or a version's "(awakened)": "Vardorvis (awakened)" is Vardorvis. */
	String key(String name)
	{
		return name.toLowerCase(Locale.ROOT).replace(" (awakened)", "").replaceAll("(^| )the ", "$1").trim();
	}
}
