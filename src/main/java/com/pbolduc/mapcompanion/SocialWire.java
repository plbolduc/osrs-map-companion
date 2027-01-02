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

import com.google.gson.*;
import com.pbolduc.mapcompanion.RelayResponse.*;
import java.lang.reflect.Type;
import java.util.*;
import java.util.function.*;
import java.util.regex.*;
import javax.annotation.*;
import lombok.experimental.*;
import static com.pbolduc.mapcompanion.RouteWire.*;

/**
 * Reading the group's friends and meetups from the map without letting a bad row cost the reply.
 *
 * <p>The roster and the meetups ride on the same reply and frame as the claim receipt, the member
 * secret and the milestone acknowledgements, as a route does ({@link RouteWire}), so they are read
 * the same way: the value whole, then each row on its own, a row that cannot be read dropped while
 * the rest and everything around them stand. A value that is not a list at all reads as absent,
 * which is today's sidebar.
 *
 * <p>Then bounded, because every string here was typed by somebody in the group and is drawn by
 * this client: names, landmarks, titles and news folded and cut; a colour that is not
 * {@code #rrggbb} dropped for the fallback; a presence or an answer outside the map's vocabulary
 * dropped rather than guessed; a meetup off the map dropped; at most a group's worth of rows.
 */
@UtilityClass
class SocialWire
{
	/** The map's own limit on a group (MAX_MEMBERS_PER_GROUP in its relay). */
	final int MAX_ROSTER = GroupMarkers.MAX_MEMBERS;
	/** A week of meetups; the map caps a group's at far fewer. */
	final int MAX_MEETUPS = 20;
	private final int MAX_ID = 64, MAX_NAME = 40, MAX_NEAR = 80, MAX_TITLE = 60,
		MAX_NEWS = 80, MAX_COORDINATE = 16_383;
	private final Pattern COLOUR = Pattern.compile("#[0-9a-fA-F]{6}");
	final Set<String> PRESENCES = new HashSet<>(Arrays.asList("online", "idle", "offline"));
	/** What a member may answer, as the map's {@code EVENT_ANSWERS} spells it. */
	final List<String> ANSWERS = Arrays.asList("going", "maybe", "no", "on_my_way");
	private final Set<String> ROLL_UP = new HashSet<>(Arrays.asList("going", "maybe", "no", "on_my_way", "arrived"));

	/**
	 * The annotation is on fields only. Asking the injected Gson to decode a whole
	 * row uses its normal class adapter, without calling this field hook again.
	 * A malformed optional field costs that field, never the rest of the reply.
	 */
	abstract class Field<T> implements JsonDeserializer<T>, JsonSerializer<T>
	{
		@Override
		public JsonElement serialize(T value, Type type, JsonSerializationContext context)
		{
			return context.serialize(value, type);
		}
	}

	public final class Lenient extends Field<Object>
	{
		@Override
		public Object deserialize(JsonElement tree, Type type, JsonDeserializationContext context)
		{
			try
			{
				if (type == Route.class)
				{
					return RouteWire.normalize(context.deserialize(tree, type));
				}
				if (type == FarmRun.class)
				{
					return FarmRunWire.normalize(context.deserialize(tree, type));
				}
				if (type == ClanOpen.class)
				{
					return clan(context.deserialize(tree, type));
				}
				return type == SlayerOptions.class ? SlayerWire.normalize(context.deserialize(tree, type)) : null;
			}
			catch (RuntimeException unreadable)
			{
				return null;
			}
		}
	}

	public final class LenientRoster extends Field<List<RosterRow>>
	{
		@Override
		public List<RosterRow> deserialize(JsonElement tree, Type type, JsonDeserializationContext context)
		{
			return list(tree, context, RosterRow.class, MAX_ROSTER, SocialWire::row);
		}
	}

	public final class LenientMeetups extends Field<List<Meetup>>
	{
		@Override
		public List<Meetup> deserialize(JsonElement tree, Type type, JsonDeserializationContext context)
		{
			return list(tree, context, Meetup.class, MAX_MEETUPS, SocialWire::meetup);
		}
	}

	public final class LenientChecks extends Field<List<ClanCheck>>
	{
		@Override
		public List<ClanCheck> deserialize(JsonElement tree, Type type, JsonDeserializationContext context)
		{
			return list(tree, context, ClanCheck.class, MAX_ROSTER, SocialWire::check);
		}
	}

	@Nullable
	private ClanOpen clan(ClanOpen open)
	{
		var clean = new ClanOpen();
		clean.name = text(open.name, MAX_NAME);
		clean.rankName = text(open.rankName, MAX_NAME);
		clean.minRank = open.minRank;
		return clean.name == null || clean.rankName == null ? null : clean;
	}

	/** Never printed, so only what cannot be asked is dropped. A friend's question names no clan. */
	@Nullable
	private ClanCheck check(@Nullable ClanCheck check)
	{
		return check == null || id(check.id) == null || Words.blank(check.name) ? null : check;
	}

	@Nullable
	private <R> List<R> list(JsonElement tree, JsonDeserializationContext context, Class<R> type, int cap, UnaryOperator<R> clean)
	{
		if (!tree.isJsonArray())
		{
			return null;
		}
		var kept = new ArrayList<R>();
		for (var element : tree.getAsJsonArray())
		{
			if (kept.size() >= cap)
			{
				break;
			}
			try
			{
				var row = clean.apply(context.deserialize(element, type));
				if (row != null)
				{
					kept.add(row);
				}
			}
			catch (RuntimeException unreadable)
			{
				// Keep the other members and meetups even when a row is unreadable.
			}
		}
		return kept;
	}

	@Nullable
	RosterRow row(@Nullable RosterRow row)
	{
		if (row == null)
		{
			return null;
		}
		var id = id(row.id);
		if (id == null)
		{
			return null;
		}
		var clean = new RosterRow();
		clean.id = id;
		var name = text(row.name, MAX_NAME);
		clean.name = name == null ? "Member" : name;
		clean.colour = colour(row.colour);
		clean.presence = row.presence != null && PRESENCES.contains(row.presence) ? row.presence : null;
		clean.world = row.world != null && row.world > 0 && row.world <= 2500 ? row.world : null;
		clean.near = text(row.near, MAX_NEAR);
		clean.nearYou = Boolean.TRUE.equals(row.nearYou) ? Boolean.TRUE : null;
		clean.routable = row.routable;
		clean.luck = text(row.luck, MAX_NEWS);
		if (row.news != null)
		{
			var title = text(row.news.title, MAX_NEWS);
			if (title != null && row.news.atMs > 0)
			{
				Integer itemId = row.news.itemId != null && row.news.itemId > 0 ? row.news.itemId : null;
				clean.news = new News(text(row.news.kind, 20), title, row.news.atMs, text(row.news.skill, 20),
					itemId);
			}
		}
		return clean;
	}

	@Nullable
	Meetup meetup(@Nullable Meetup meetup)
	{
		if (meetup == null)
		{
			return null;
		}
		var id = id(meetup.id);
		var title = text(meetup.title, MAX_TITLE);
		if (id == null || title == null || meetup.startsAtMs <= 0
			|| meetup.x <= 0 || meetup.y <= 0 || meetup.x > MAX_COORDINATE || meetup.y > MAX_COORDINATE
			|| meetup.plane < 0 || meetup.plane > 3)
		{
			return null;
		}
		var clean = new Meetup();
		clean.id = id;
		clean.title = title;
		clean.x = meetup.x;
		clean.y = meetup.y;
		clean.plane = meetup.plane;
		clean.world = meetup.world != null && meetup.world > 0 && meetup.world <= 2500 ? meetup.world : null;
		clean.startsAtMs = meetup.startsAtMs;
		clean.near = text(meetup.near, MAX_NEAR);
		clean.mine = meetup.mine != null && ANSWERS.contains(meetup.mine) ? meetup.mine : null;
		var who = new ArrayList<MeetupAnswer>();
		if (meetup.who != null)
		{
			for (var face : meetup.who)
			{
				if (face == null || face.answer == null || !ROLL_UP.contains(face.answer) || who.size() >= MAX_ROSTER + 1)
				{
					continue;
				}
				var kept = new MeetupAnswer();
				var name = text(face.name, MAX_NAME);
				kept.name = name == null ? "Member" : name;
				kept.colour = colour(face.colour);
				kept.answer = face.answer;
				kept.you = Boolean.TRUE.equals(face.you) ? Boolean.TRUE : null;
				who.add(kept);
			}
		}
		clean.who = who;
		return clean;
	}

	@Nullable
	private String colour(@Nullable String colour)
	{
		return colour != null && COLOUR.matcher(colour).matches() ? colour : null;
	}

	@Nullable
	private String id(@Nullable String id)
	{
		return RouteWire.validId(id, MAX_ID) ? id : null;
	}
}
