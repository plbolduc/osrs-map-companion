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

import java.util.Locale;
import java.util.regex.*;
import javax.annotation.*;
import lombok.*;

/**
 * Finding a group code inside whatever the player actually pasted.
 *
 * <p>The code used to be typed into a settings field, six characters at a time, usually from a
 * phone photo of a Discord message — and that is the friction this class removes. What lands on a
 * clipboard is almost never a bare code: it is an invite link, or a whole invite message, or the
 * reader's own <i>RuneLite code</i> from the map's panel, which is the group code with a personal
 * suffix on it ({@code ABC234-K7PQ2M3X}). So the join field takes all of them and digs the code
 * out, rather than making a player work out which part of a sentence is the six characters.
 *
 * <p><b>The suffix is the half that matters most and is easiest to lose.</b> It binds this
 * installation to the browser that minted it, which is how the map stops guessing which dot is the
 * reader. It rides in on the same paste and is stored beside the code until the map says it has
 * been claimed — see {@link Pairing}.
 *
 * <p><b>Why the patterns are tried in an order.</b> A pasted invite message contains the code more
 * than once ("…/map?join=ABC234&task=companion — code ABC234"), and a RuneLite code contains a
 * bare code inside it. Reading the most specific form first is what makes one paste of the whole
 * message land the same code as one paste of the link, and what stops {@code ABC234-K7PQ2M3X}
 * being read as a bare {@code ABC234} with the suffix silently dropped.
 *
 * <p><b>And why some of them are anchored to the whole paste.</b> The last pattern reads the
 * grouped form the map's panel prints, {@code ABC 234} and {@code ABC 234-K7PQ2M3X}, which is what
 * somebody has when they are typing a code off one screen rather than copying it. Two runs of three
 * are a shape ordinary English is full of, so it only ever matches a paste that is nothing else.
 *
 * <p><b>And the code a friend reads in the game's chat</b>, {@code K7PQ 2M3X}, is typed by hand more
 * often than it is pasted. It names an invite rather than a group, so it is the one find with no
 * {@link #code}. Alone or after the word <i>code</i>, and never without a digit: the map puts one in
 * every code it makes, so that no word of eight letters is one.
 *
 * <p><b>Why a bare six-character token is accepted last, and reluctantly.</b> The alphabet has no
 * {@code O}, {@code I}, {@code L}, {@code U}, {@code 0} or {@code 1}, which rules out most English
 * words, but not all of them — {@code SYSTEM} is six legal characters. Every more specific form is
 * therefore tried first, and the bare form only matches a token standing on its own, so a code
 * inside a longer run of letters and digits is not one.
 */
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class JoinCode
{
	/**
	 * The map's alphabet, character for character — {@code lib/companion-code.ts}.
	 *
	 * <p>No {@code 0/O}, {@code 1/I/L} or {@code U/V} confusion, because this is read off a screen
	 * and typed into a game client. The suffix uses the same alphabet, which is the whole reason
	 * one pattern can describe both halves of a RuneLite code.
	 */
	static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";

	static final int CODE_LENGTH = 6, SUFFIX_LENGTH = 8;

	/** The length of a code for the game's chat: the map's {@code CHAT_CODE_LENGTH}. */
	static final int CHAT_LENGTH = 8;

	/**
	 * The length of a member secret, which is the one thing in this file nobody ever pastes.
	 *
	 * <p>It lives here anyway because this class is where the map's alphabet is written down, and a
	 * second copy of that alphabet is a second thing to keep in step with {@code lib/companion-code.ts}.
	 * Thirty-two characters of it is what the map issues; see {@link #isWellFormedSecret}.
	 */
	static final int SECRET_LENGTH = 32;

	private static final String CH = "[" + ALPHABET + "]";

	/**
	 * A boundary that is not part of a code.
	 *
	 * <p>Letters and digits, rather than {@code \b}: a word boundary would happily find six legal
	 * characters inside {@code K7PQ2M3XABC234}, and a code that arrives glued to something else is
	 * a paste that went wrong rather than a code.
	 */
	private static final String START = "(?<![A-Z0-9])", END = "(?![A-Z0-9])",
		CODE = group(CODE_LENGTH), SUFFIX = group(SUFFIX_LENGTH);

	private static String group(int length)
	{
		return "(" + CH + "{" + length + "})";
	}

	/** {@code ABC234-K7PQ2M3X} — the reader's own code from the map's Connect RuneLite card. */
	private static final Pattern RUNELITE_CODE = Pattern.compile(START + CODE + "-" + SUFFIX + END);

	/** An invite link, whether pasted alone or inside the message it arrived in. */
	private static final Pattern LINK = Pattern.compile("JOIN=" + CODE + END);

	/** The length of an invite's token: the map's {@code INVITE_TOKEN_LENGTH}. */
	static final int INVITE_LENGTH = 16;

	/**
	 * The token beside the code in an invite link, {@code &i=…}: what actually admits somebody.
	 *
	 * <p>Read only from a paste that is a link, because it only means anything beside a link's code,
	 * and only as a parameter — {@code ?} or {@code &} before it — so a sixteen-character run of
	 * letters elsewhere in a message is never taken for a key.
	 */
	private static final Pattern INVITE = Pattern.compile("[?&]I=" + group(INVITE_LENGTH) + END);

	/** The words this plugin's own invite message uses: "…— code ABC234". */
	private static final Pattern LABELLED = Pattern.compile("CODE\\s*[:=]?\\s*" + CODE + END);

	/** Six characters standing on their own. */
	private static final Pattern BARE = Pattern.compile(START + CODE + END);

	/**
	 * The panel prints two halves, as in {@code ABC 234}. A typed RuneLite code may also include
	 * the suffix, as in {@code ABC 234-K7PQ2M3X}. Match only the entire paste because ordinary
	 * phrases such as "the map" can also consist of two valid halves.
	 */
	private static final Pattern GROUPED = Pattern.compile("^" + group(3) + "[ -]" + group(3) + "(?:-" + SUFFIX + ")?$");

	private static final String CHAT = group(CHAT_LENGTH / 2) + "[ -]?" + group(CHAT_LENGTH / 2);

	/** {@code K7PQ 2M3X} as a friend was told it: all there is, or what the message calls a code. */
	private static final Pattern CHAT_ALONE = Pattern.compile("^" + CHAT + "$"),
		CHAT_LABELLED = Pattern.compile("CODE\\s*[:=]?\\s*" + CHAT + END);

	/** Six characters, ungrouped, as stored and sent on every request. Null beside a {@link #chatCode} alone. */
	public final String code;

	/**
	 * Eight characters, or null when the paste carried no suffix.
	 *
	 * <p>Null is an ordinary outcome, not a failure: a bare code still joins, and the map answers
	 * a member it does not recognise by asking for the RuneLite code — which is a sentence a player
	 * can act on.
	 */
	@Nullable
	public final String suffix;

	/**
	 * Sixteen characters, or null when the paste was not an invite link.
	 *
	 * <p>The key a friend's invite carries. With it the plugin asks the map to let this RuneLite in
	 * ({@link ConnectClient#join}); without it a code joins only a group that still admits by code.
	 */
	@Nullable
	public final String invite;

	/** Eight characters a friend sent in the game, or null. The map says which group they are for. */
	@Nullable
	public final String chatCode;

	/**
	 * Read a code out of arbitrary pasted text, or return null.
	 *
	 * <p>Null means "nothing in here is a code", and the panel answers it with one sentence. It
	 * does not mean the text was malformed in some interesting way: a RuneLite code whose suffix
	 * did not survive the copy still yields its six-character code, because refusing text that
	 * visibly contains a code helps nobody.
	 */
	@Nullable
	public static JoinCode parse(@Nullable String pasted)
	{
		if (pasted == null)
		{
			return null;
		}
		/** Upper case once, here: a code read aloud, retyped or lower-cased is the same code. */
		var text = pasted.toUpperCase(Locale.ROOT);

		var full = RUNELITE_CODE.matcher(text);
		if (full.find())
		{
			return new JoinCode(full.group(1), full.group(2), null, null);
		}
		var link = LINK.matcher(text);
		if (link.find())
		{
			var invite = INVITE.matcher(text);
			return new JoinCode(link.group(1), null, invite.find() ? invite.group(1) : null, null);
		}
		for (var pattern : new Pattern[] {CHAT_ALONE, CHAT_LABELLED})
		{
			var chat = pattern.matcher(text.trim());
			if (chat.find() && isWellFormedChatCode(chat.group(1) + chat.group(2)))
			{
				return new JoinCode(null, null, null, chat.group(1) + chat.group(2));
			}
		}
		for (var pattern : new Pattern[] {LABELLED, BARE})
		{
			var matcher = pattern.matcher(text);
			if (matcher.find())
			{
				return new JoinCode(matcher.group(1), null, null, null);
			}
		}
		/** Most specific first here too: the suffixed form ends where the bare one does not. */
		// The third capture is null when the player entered only the two halves of the code.
		var grouped = GROUPED.matcher(text.trim());
		return grouped.find() ? new JoinCode(grouped.group(1) + grouped.group(2), grouped.group(3), null, null) : null;
	}

	/** True for exactly six characters of the map's alphabet. */
	public static boolean isWellFormedCode(@Nullable String value)
	{
		return isWellFormed(value, CODE_LENGTH);
	}

	/**
	 * True for exactly eight characters of the same alphabet.
	 *
	 * <p>Checked rather than assumed because the suffix is stored in a settings field a player can
	 * type into, and an unsendable header is better than a malformed one: a wrong suffix is ignored
	 * by the map, but a header this plugin knows is nonsense should not be sent at all.
	 */
	public static boolean isWellFormedSuffix(@Nullable String value)
	{
		return isWellFormed(value, SUFFIX_LENGTH);
	}

	/** True for exactly eight characters of it with a digit among them, as the map makes every code for the chat. */
	static boolean isWellFormedChatCode(@Nullable String value)
	{
		return isWellFormed(value, CHAT_LENGTH) && value.chars().anyMatch(Character::isDigit);
	}

	/**
	 * True for exactly thirty-two characters of the same alphabet.
	 *
	 * <p>Checked in both directions, and each direction is a different worry. On the way in, a
	 * reply that carries something other than a secret is a map this build does not understand, and
	 * storing whatever arrived would put a header on every later request that can only ever be
	 * refused. On the way out, this comes from a config key, and config keys can be edited.
	 */
	public static boolean isWellFormedSecret(@Nullable String value)
	{
		return isWellFormed(value, SECRET_LENGTH);
	}

	private static boolean isWellFormed(@Nullable String value, int length)
	{
		if (value == null || value.length() != length)
		{
			return false;
		}
		for (int i = 0; i < value.length(); i++)
		{
			if (ALPHABET.indexOf(value.charAt(i)) < 0)
			{
				return false;
			}
		}
		return true;
	}

	/** {@code ABC234} as {@code ABC 234}, the way the map's panel prints it, and a chat code in two fours. For labels only. */
	public static String forDisplay(String code)
	{
		int half = code.length() / 2;
		return code.length() == CODE_LENGTH || code.length() == CHAT_LENGTH ? code.substring(0, half) + " " + code.substring(half) : code;
	}
}
