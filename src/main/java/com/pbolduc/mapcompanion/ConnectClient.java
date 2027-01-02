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
import com.google.inject.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.*;
import javax.annotation.*;
import lombok.*;
import lombok.experimental.NonFinal;
import okhttp3.*;

/**
 * The plugin's own way into a group, its way out to the map as the player, and the group's name:
 * <i>Connect</i>, <i>Join</i> with a pasted invite, <i>Open the map</i> and <i>Rename group</i>.
 *
 * <p><b>Why the plugin asks for a group at all.</b> Making a group and joining one both used to
 * happen in a browser: the map's panel made the group and handed the plugin a RuneLite code to
 * paste. This asks the map for that same code, so everything after the answer is the path a pasted
 * code already takes. The code is kept by {@link Pairing}, its suffix is sent until the map says
 * {@code claimed}, and the map issues the member secret.
 *
 * <ul>
 *   <li><b>Connect</b> — {@code POST /api/companion/connect} with the name the group starts with,
 *       <i>Bob's group</i> after the character pressing. The map makes a group whose maker is this
 *       RuneLite. On the login screen there is no character and nothing is sent: the map names it
 *       "Our group", and it is renamed once one has logged in.
 *   <li><b>Join</b> — the same address with the group's code and the invite's token out of a pasted
 *       link, or the short code a friend sent in the game alone. The map spends one use of the invite.
 *   <li><b>Open the map</b> — {@code POST /api/companion/link} under the member's own headers. The
 *       map answers with a one-time link that opens the map as this member, and as the group's owner
 *       when this RuneLite made the group. The token is in the link's fragment, which no browser
 *       sends to a server. On the login screen the member is any character of this RuneLite the
 *       group has issued a secret to.
 *   <li><b>Rename group</b> — {@code PATCH /api/companion/group} with the new name, under the same
 *       headers, for a member the map has said may ({@code groupOwner}): the group's maker, or a
 *       member bound to an owner's browser.
 *   <li><b>Remove from group</b> — {@code DELETE /api/companion/member} with the member id of the
 *       friend to remove, under the same headers, for the same member Rename is offered to. The map
 *       refuses anybody who runs the group, who is removed on the website.
 *   <li><b>Join my clan's group</b> — {@code POST /api/companion/clan/join} with the clan's name and this
 *       character's name and world, and <b>Open to my clan</b> — {@code PUT} and {@code DELETE
 *       /api/companion/clan}, for the same member Rename is offered to, with the clan's name, the lowest
 *       rank let in and this character's name. {@link #answer} sends one word to a question about one
 *       player, from a RuneLite whose player pressed either button: see {@link ClanWatch}.
 *   <li><b>Leave group</b> — {@code POST /api/companion/leave} under each forgotten secret's own
 *       headers, once each, so the group stops listing a member that no longer exists anywhere.
 * </ul>
 *
 * <p><b>What it sends.</b> The installation key the snapshot already carries, so the map knows which
 * RuneLite made or joined a group, on Connect the character's name in the group's, and on Join what the player pasted or typed. Open the map
 * sends the code, member id and secret every member request sends, and Rename group sends them with
 * the new name, Remove from group with the friend's member id, and Leave group only the headers. Nothing else about the character: a group is made before anything is shared, and the sharing
 * choices are offered after.
 *
 * <p><b>When.</b> Only on a press, and one at a time, but for Leave group's, which wait for nothing. On the map the plugin was installed for, the
 * install warning was the notice; a different map address is asked about by name first. Nothing is
 * retried: a refusal is a sentence for the player, and a link that cannot be had opens the plain map.
 *
 * <p><b>Threads.</b> Presses are Swing's; the call and its answer are OkHttp's. The answer is handed
 * to the caller, which takes it back to Swing.
 */
@Singleton
final class ConnectClient extends CompanionHttp
{
	static final String CONNECT = "/api/companion/connect";
	static final String LINK = "/api/companion/link";
	static final String GROUP = "/api/companion/group";
	static final String MEMBER = "/api/companion/member";
	static final String LEAVE = "/api/companion/leave";
	static final String CLAN = "/api/companion/clan";
	static final String CLAN_JOIN = "/api/companion/clan/join";
	static final String CLAN_ANSWER = "/api/companion/clan/answer";
	static final String FRIEND = "/api/companion/friend";

	static final String UNREACHABLE = Words.of("connect.unreachable"), BUSY = Words.of("connect.busy"),
		FAILED = Words.of("connect.failed"), ONE_AT_A_TIME = "Still waiting for the map.";
	/** The longest sentence the map is trusted to have written; anything longer is not one of its own. */
	static final int MAX_SENTENCE = 200;

	/** What a press came back with: a code to keep as if pasted, or a sentence for the player. */
	@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
	static final class Outcome
	{
		@Nullable
		final JoinCode joined;
		/** The group's name, as the map spelled it, or null for a group it has not named. */
		@Nullable
		final String name, message;
		/** The map's own words behind either, which the clan's presses and a friend's read more of. */
		@NonFinal
		Answer said = new Answer();

		static Outcome joined(JoinCode joined, @Nullable String name)
		{
			return new Outcome(joined, name, null);
		}

		static Outcome refused(String message)
		{
			return new Outcome(null, null, message);
		}

		/** A rename the map took: the name as it now has it, and no code to keep. */
		static Outcome named(String name)
		{
			return new Outcome(null, name, null);
		}

		/** A removal the map took, or a friend who has not answered yet: nothing to keep and nothing to say. */
		static Outcome removed()
		{
			return new Outcome(null, null, null);
		}
	}

	/** What the clan's two presses send: the map reads from each only what that one needs. */
	@RequiredArgsConstructor
	static final class ClanAsk
	{
		final String clan, name;
		Integer world, minRank;
		String rankName;
		Boolean beside;
		List<String> skip;
	}

	/** What the map answers. {@code runeliteCode} is absent when it needs no ticket. */
	static final class Answer
	{
		String code, name, runeliteCode;
		/** The clan's group it found, or the friend who let this player in with the world they said they were on. */
		RelayResponse.ClanOffer clan;
		RelayResponse.ClanVoucher friend;
		/** The friend has not answered yet. */
		boolean waiting;
		/** {@code /api/companion/link}'s answer, then a refusal's one word, its sentence and who was there first. */
		String url, reason, error, openedBy;
	}

	/** For the two the map holds up to eight seconds, while somebody in the group is asked. */
	private final OkHttpClient patient;
	private boolean busy;

	@Inject
	ConnectClient(OkHttpClient http, Gson gson)
	{
		super(http, gson);
		patient = this.http.newBuilder().readTimeout(20, TimeUnit.SECONDS).build();
	}

	/** Connect: make a group, which the map names when {@code name} is null. */
	void start(String server, String installationKey, @Nullable String name, Consumer<Outcome> done)
	{
		send(http, server + CONNECT, installationKey, name == null ? Map.of() : Map.of("name", name), null, done);
	}

	/** Join: spend the invite {@code by} holds, its code and the token beside it, or the one its code from the chat stands for. */
	void join(String server, String installationKey, JoinCode by, Consumer<Outcome> done)
	{
		send(http, server + CONNECT, installationKey, by, by.code, done);
	}

	/** Join my clan's group: the map finds it, and somebody in it is asked whether the clan has this player. */
	void joinClan(String server, String installationKey, ClanAsk ask, Consumer<Outcome> done)
	{
		send(patient, server + CLAN_JOIN, installationKey, ask, null, done);
	}

	/** Open the group to the clan, or change the rank it is open from; a null {@code ask} closes it again. */
	void openClan(@Nullable Pairing.Signed as, @Nullable ClanAsk ask, Consumer<Outcome> done)
	{
		press(as, CLAN, ask == null ? "DELETE" : "PUT", ask == null ? Map.of() : ask, this::readRemove, done);
	}

	/** One press as the member, or FAILED with no secret to sign it with: one is certain to be refused. */
	private void press(@Nullable Pairing.Signed as, String path, String method, Object body, Function<Response, Outcome> read,
		Consumer<Outcome> done)
	{
		if (as == null)
		{
			done.accept(Outcome.refused(FAILED));
			return;
		}
		sendOne(http, as.at(path).method(method, json(body)).build(), done, read);
	}

	/**
	 * Ask a friend to be let in. The map holds it a few seconds and says {@code waiting} when they have not
	 * answered by then. Beside the presses that go one at a time, since a friend may take minutes.
	 */
	Call askFriend(String server, String installationKey, Object ask, BiConsumer<Call, Outcome> done)
	{
		var call = patient.newCall(request(server + FRIEND).header(INSTALLATION_HEADER, installationKey).post(json(ask)).build());
		enqueue(call, (gone, error) -> done.accept(gone, Outcome.refused(UNREACHABLE)),
			(answered, response) -> done.accept(answered, read(response, null)));
		return call;
	}

	/** Let in a friend who asked, or not. */
	void answerFriend(@Nullable Pairing.Signed as, Object said, Consumer<Outcome> done)
	{
		press(as, FRIEND + "/answer", "POST", said, this::readRemove, done);
	}

	/** What this client can say about the players the map asked about. Not waited for: an answer that is lost is asked again. */
	void answer(@Nullable Pairing.Signed as, List<RelayResponse.ClanSaid> said)
	{
		if (as != null)
		{
			tell(as, CLAN_ANSWER, Map.of("answers", said));
		}
	}

	private void tell(Pairing.Signed as, String path, Object body)
	{
		enqueue(http.newCall(as.at(path).post(json(body)).build()), (call, error) -> {}, (call, response) -> response.close());
	}

	private void send(OkHttpClient by, String address, String installationKey, Object ask, @Nullable String expectedCode,
		Consumer<Outcome> done)
	{
		var url = HttpUrl.parse(address);
		if (url == null || !JoinCode.isWellFormedSecret(installationKey))
		{
			done.accept(Outcome.refused(FAILED));
			return;
		}
		var request = request(address)
			.header(INSTALLATION_HEADER, installationKey)
			.post(json(ask))
			.build();
		sendOne(by, request, done, response -> read(response, expectedCode));
	}

	/**
	 * Sends one of Connect, Join, Rename and Remove, or refuses at once while another is in flight:
	 * the sidebar disables its buttons while it waits, and this holds when a press beats the repaint.
	 */
	private void sendOne(OkHttpClient by, Request request, Consumer<Outcome> done, Function<Response, Outcome> read)
	{
		synchronized (this)
		{
			if (busy)
			{
				done.accept(Outcome.refused(ONE_AT_A_TIME));
				return;
			}
			busy = true;
		}
		enqueue(by.newCall(request),
			(call, error) -> finish(done, Outcome.refused(UNREACHABLE)),
			(call, response) -> finish(done, read.apply(response)));
	}

	private void finish(Consumer<Outcome> done, Outcome outcome)
	{
		synchronized (this)
		{
			busy = false;
		}
		done.accept(outcome);
	}

	/**
	 * One answer to Connect or Join, as the code to keep or the sentence to print.
	 *
	 * <p>The code the map hands back is checked as hard as a pasted one, and harder: a RuneLite code
	 * whose group is not the one in the same answer, or not the one the player pasted, is a map this
	 * build does not understand, and keeping it would post this player somewhere they did not choose.
	 * Package-private for its test; OkHttp's thread.
	 */
	Outcome read(Response response, @Nullable String expectedCode)
	{
		return reply(response, text ->
		{
			var answer = gson.fromJson(text, Answer.class);
			if (answer != null && answer.waiting)
			{
				return Outcome.removed();
			}
			if (answer == null || !JoinCode.isWellFormedCode(answer.code)
				|| (expectedCode != null && !expectedCode.equals(answer.code)))
			{
				return Outcome.refused(FAILED);
			}
			var joined = JoinCode.parse(answer.runeliteCode != null ? answer.runeliteCode : answer.code);
			if (joined == null || !joined.code.equals(answer.code)
				|| (answer.runeliteCode != null && joined.suffix == null))
			{
				return Outcome.refused(FAILED);
			}
			var outcome = Outcome.joined(joined, Pairing.tidyName(answer.name));
			outcome.said = answer;
			return outcome;
		});
	}

	/**
	 * Rename the group, as a member who runs it. The sidebar offers this only after the map said this
	 * member may, so a refusal is rare and is printed as the map wrote it; a name the map did not take
	 * is never kept.
	 */
	void rename(@Nullable Pairing.Signed as, String name, Consumer<Outcome> done)
	{
		press(as, GROUP, "PATCH", Map.of("name", name), this::readRename, done);
	}

	/** One answer to a rename: the name the map now has, or why not. Package-private for its test. */
	Outcome readRename(Response response)
	{
		return reply(response, text ->
		{
			var answer = gson.fromJson(text, Answer.class);
			var named = answer == null ? null : Pairing.tidyName(answer.name);
			return named != null ? Outcome.named(named) : Outcome.refused(FAILED);
		});
	}

	/**
	 * Remove a friend from the group, as a member who runs it. Offered only where Rename is, so a
	 * refusal is rare; the one the map gives on purpose, for somebody who runs the group too, is
	 * printed as it wrote it, and says to use the website.
	 */
	void remove(@Nullable Pairing.Signed as, String friend, Consumer<Outcome> done)
	{
		press(friend.isEmpty() ? null : as, MEMBER, "DELETE", Map.of("memberId", friend), this::readRemove, done);
	}

	/** One answer to a removal: done, or why not. The map answers 204 with no body. Package-private for its test. */
	Outcome readRemove(Response response)
	{
		return reply(response, text -> Outcome.removed());
	}

	/**
	 * Leave group's word to the map, once for every secret {@link Pairing#leave} forgot, under that
	 * secret's own headers: the map then drops this installation's characters from the group, rather
	 * than list them there grey for weeks.
	 *
	 * <p>Best-effort and never waited for. The local leave has already happened when this is called,
	 * so an answer has nothing left to change: it is closed unread, a failure is dropped, nothing is
	 * retried, and the one-at-a-time guard is not taken, since a map that is slow or down must not
	 * hold the next Connect. A map whose door this build predates refuses it, which costs the ghost.
	 */
	void leave(Iterable<Pairing.Signed> held)
	{
		for (var as : held)
		{
			tell(as, LEAVE, Map.of());
		}
	}

	/**
	 * An answer read the way all four read one: refused as {@link #whenRefused} says, otherwise what
	 * {@code read} makes of the text, and FAILED for a reply too long or not the shape it expects.
	 */
	private Outcome reply(Response response, Function<String, Outcome> read)
	{
		try (var close = response)
		{
			var text = readBounded(close.body());
			var refused = whenRefused(close, text);
			return refused != null ? refused : read.apply(text);
		}
		catch (IOException | RuntimeException unreadable)
		{
			return Outcome.refused(FAILED);
		}
	}

	/**
	 * What Connect, Join, Rename and Remove say to an answer the map refused: busy, the map's own sentence, or
	 * FAILED when it wrote none. Null for an answer it did not refuse, which the caller reads.
	 */
	@Nullable
	private Outcome whenRefused(Response response, String text)
	{
		if (response.code() == 429 || response.code() == 503)
		{
			return Outcome.refused(BUSY);
		}
		if (response.isSuccessful())
		{
			return null;
		}
		var refusal = gson.fromJson(text, Answer.class);
		var sentence = refusal == null ? null : sentence(refusal.error);
		var outcome = Outcome.refused(sentence != null ? sentence : FAILED);
		if (refusal != null)
		{
			outcome.said = refusal;
		}
		return outcome;
	}

	/**
	 * Open the map: a one-time link for the browser about to open, or null when there is none to be had.
	 *
	 * <p>Null for every failure — unreachable, refused, a legacy group, an answer on another map — and
	 * the caller opens the plain map then, which is all the button did before. No secret means the map
	 * has not issued one yet, and asking without it is a request certain to be refused.
	 */
	void link(@Nullable Pairing.Signed as, Consumer<String> done)
	{
		if (as == null)
		{
			done.accept(null);
			return;
		}
		var request = as.at(LINK).post(json(Map.of())).build();
		enqueue(http.newCall(request),
			(call, error) -> done.accept(null),
			(call, response) -> done.accept(readLink(response, request.url())));
	}

	/** The link out of an answer, if it is one this plugin will open. Package-private for its test. */
	@Nullable
	String readLink(Response response, HttpUrl asked)
	{
		try (var close = response)
		{
			if (!close.isSuccessful())
			{
				return null;
			}
			var link = gson.fromJson(readBounded(close.body()), Answer.class);
			return link != null && isMapLink(asked, link.url) ? link.url : null;
		}
		catch (IOException | RuntimeException unreadable)
		{
			return null;
		}
	}

	/**
	 * Whether a link is one to hand the player's browser: on the map that was asked, and the map's own
	 * page with the token where the map puts it, in the fragment.
	 *
	 * <p>The browser this opens is about to be made into this player, so the address is checked as an
	 * invite's is ({@link RelayClient#isInviteUnder}) and then held to the one shape the map makes: a
	 * server that answered with anywhere else would have the player's browser carry a key there.
	 */
	static boolean isMapLink(HttpUrl asked, @Nullable String link)
	{
		if (!RelayClient.isInviteUnder(asked, link))
		{
			return false;
		}
		var parsed = HttpUrl.parse(link);
		var fragment = parsed == null ? null : parsed.fragment();
		return parsed != null && parsed.encodedPath().endsWith("/map") && fragment != null
			&& fragment.matches("link=[" + JoinCode.ALPHABET + "]{24}");
	}

	/**
	 * A sentence the map wrote, or null when what arrived is not one: one line, no markup, and short.
	 * The map's refusals are its own words rather than anything a member typed, but they are still
	 * text from a server, and the sidebar draws them in HTML labels.
	 */
	@Nullable
	static String sentence(@Nullable String said)
	{
		if (said == null)
		{
			return null;
		}
		var plain = said.replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").trim();
		return plain.isEmpty() || plain.length() > MAX_SENTENCE ? null : plain;
	}
}
