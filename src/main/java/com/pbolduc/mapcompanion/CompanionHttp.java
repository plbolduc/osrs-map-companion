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
import java.io.*;
import java.nio.charset.*;
import java.util.function.*;
import javax.annotation.*;
import net.runelite.api.Client;
import net.runelite.client.callback.*;
import okhttp3.*;

/**
 * The one way this plugin derives an HTTP client from RuneLite's.
 *
 * <p>Consent is given to one server address ({@link Pairing}), and every request to it carries the
 * group code, the member secret and the installation key in headers of this plugin's own. OkHttp
 * strips only {@code Authorization} when a redirect changes host, so a following client would
 * hand those headers to whatever host a misconfigured proxy or a taken-over subdomain named — a
 * snapshot post answered with 302 becomes a GET that still carries them — and it would follow
 * https down to plain http to do it.
 * The map never redirects these paths, so refusing to follow costs nothing: a 3xx arrives as an
 * unsuccessful reply. A client that reads through {@link #read} says the address is wrong; any
 * other takes its ordinary path for a reply that is no answer.
 *
 * <p>Derived with {@code newBuilder()}, which keeps RuneLite's dispatcher and connection pool; the
 * Hub asks plugins not to build clients of their own.
 */
abstract class CompanionHttp
{
	/**
	 * The most any reply from the map is read into memory. A group's reply is a few kilobytes and
	 * the star feed under a hundred; this is far above both and far below what a server that never
	 * stopped sending could otherwise make the client hold.
	 */
	static final int MAX_REPLY_BYTES = 1_048_576;

	/** The wait after a reply that redirects: as long as any wait the map may name, since no retry changes it. */
	static final long REDIRECT_GAP_MS = 300_000L;

	/**
	 * The credential that says which member of the group this installation is.
	 *
	 * <p>Issued by the map once and presented on every door that group guards — this endpoint, the
	 * invite request, and {@link DirectiveStream}'s connection. It exists because a member id is
	 * not a secret: every member's id is published to every other member on every read, so an
	 * invite request authenticated by an id alone lets somebody who was removed mint a fresh invite
	 * under a name the group still trusts.
	 *
	 * <p>A header rather than the body or the query, for all three doors at once. The body is
	 * trimmed to fit a cap and must not be able to lose this; the query lands in access logs, and a
	 * standing credential in somebody's logs is the thing this is trying to stop being true of the
	 * member id. It is never logged here either — nothing in this class prints a header.
	 */
	static final String MEMBER_SECRET_HEADER = "X-Companion-Member-Secret";

	/**
	 * Which RuneLite this post comes from — {@link MemberIdentity#installationKey}.
	 *
	 * <p>On the snapshot, because the post is the only request that can make a member: it is
	 * what lets a second account of a linked RuneLite into an owned group without another pasted
	 * code, and onto the browser the first one linked. A header for the reason the two above are, and
	 * never logged, because it stands in for a pasted code. {@link ConnectClient}'s ways in send it too.
	 */
	static final String INSTALLATION_HEADER = "X-Companion-Installation";

	private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

	final OkHttpClient http;
	final Gson gson;

	/** Every endpoint keeps RuneLite's pool and refuses redirects, including clients made for tests. */
	CompanionHttp(OkHttpClient http, Gson gson)
	{
		this.http = pinnedToServer(http);
		this.gson = gson;
	}

	/** Requests that take their position and account from the game when the player presses a control. */
	abstract static class InGame extends CompanionHttp
	{
		final Client client;
		final ClientThread clientThread;
		final Pairing pairing;
		final MemberIdentity identity;

		InGame(OkHttpClient http, Gson gson, Client client, ClientThread clientThread, Pairing pairing, MemberIdentity identity)
		{
			super(http, gson);
			this.client = client;
			this.clientThread = clientThread;
			this.pairing = pairing;
			this.identity = identity;
		}

		/** Read the account once on the client thread. A refusal belongs to the control that was pressed. */
		@Nullable
		final Pairing.Signed signed(String path, String login, Consumer<String> refuse)
		{
			var user = pairing.signed(identity.id());
			if (!GameReads.playing(client))
			{
				refuse.accept(login);
				return null;
			}
			if (user == null || HttpUrl.parse(user.server + path) == null)
			{
				refuse.accept(RoutePress.NOT_CONNECTED);
				return null;
			}
			return user;
		}
	}

	static OkHttpClient pinnedToServer(OkHttpClient shared)
	{
		/* Already refusing: keep the instance, since a copy would drop anything it overrides. */
		if (!shared.followRedirects() && !shared.followSslRedirects())
		{
			return shared;
		}
		return shared.newBuilder()
			.followRedirects(false)
			.followSslRedirects(false)
			.build();
	}

	/**
	 * A request to the map with the plugin's User-Agent. Every client builds from here, so what
	 * identifies the plugin is written once.
	 *
	 * <p>And so is {@code no-store}. RuneLite's HTTP client keeps a cache on disk, and a search's
	 * words and the stream's group code and member id are in the address of a GET. The map answers
	 * each with no-store itself; a map address of the player's own might not, and said on the request
	 * the reply is never written there whatever the server says.
	 */
	static Request.Builder request(String url)
	{
		return new Request.Builder().url(url).header("User-Agent", CompanionVersion.USER_AGENT).header("Cache-Control", "no-store");
	}

	/** The same, signed as a member of the group: its code, the member id and its secret. */
	static Request.Builder member(String url, String code, String member, String secret)
	{
		return request(url)
			.header("X-Companion-Code", code)
			.header("X-Companion-Member", member)
			.header(MEMBER_SECRET_HEADER, secret);
	}

	/** A JSON body, as every client sends one. */
	final RequestBody json(Object body)
	{
		return RequestBody.create(JSON, gson.toJson(body));
	}

	/**
	 * Sends a call and hands its failure or its response to the two given, on OkHttp's thread as
	 * an anonymous Callback would. Each client's own code is what it was; only the class around it
	 * is gone.
	 */
	static void enqueue(Call call, BiConsumer<Call, IOException> failed, BiConsumer<Call, Response> answered)
	{
		call.enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException error)
			{
				failed.accept(call, error);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				answered.accept(call, response);
			}
		});
	}

	/** A reply the map sent, for the client that asked to read. What it throws is said as unreadable. */
	interface Reply
	{
		void read(Response reply) throws IOException;
	}

	/**
	 * Sends a call and reads what came of it, the one way the search, a farm run and the star list
	 * do. A call that never reached the map is the client's {@code unreachable}, and a reply is read
	 * by {@link #read}. Whatever is no answer goes to {@code refused} with the wait to keep before
	 * asking again, in milliseconds from now. The words and the waits are arguments because each
	 * client's are its own; the order they are tried in is not. OkHttp's thread.
	 */
	static void ask(Call call, long failGap, String unreachable, String unreadable, Reply reply, ObjLongConsumer<String> refused)
	{
		enqueue(call, (failed, error) -> refused.accept(unreachable, failGap),
			(answered, response) -> read(response, failGap, unreadable, reply, refused));
	}

	/**
	 * One reply, read by the client that asked and closed whatever comes of that. What {@code reply}
	 * throws, for a body too long or one that is not what it should be, is the client's
	 * {@code unreadable} and waits its {@code failGap}. Route and a meetup call this themselves,
	 * from the method their tests hand a reply to; every other reply comes through {@link #ask}.
	 *
	 * <p>A redirect never reaches the client. It is not followed, so the answer is the same until
	 * the player changes Map address: every client says that, in the one sentence, and waits
	 * {@link #REDIRECT_GAP_MS} whatever wait the reply names, or until Map address is changed.
	 */
	static void read(Response response, long failGap, String unreadable, Reply reply, ObjLongConsumer<String> refused)
	{
		try (var close = response)
		{
			if (close.isRedirect())
			{
				refused.accept(RoutePress.REDIRECTS, REDIRECT_GAP_MS);
			}
			else
			{
				reply.read(close);
			}
		}
		catch (IOException | RuntimeException error)
		{
			refused.accept(unreadable, failGap);
		}
	}

	/**
	 * The sentence a refusal's body carries as {"error": "..."}, tidied and capped at {@code max}, or
	 * null when it carries none or is not JSON. The map wrote it, so it is plain text and nothing
	 * more. The caller reads the body, so a body too large to read fails where it always failed.
	 */
	@Nullable
	static String said(Gson gson, String body, int max)
	{
		try
		{
			var refusal = gson.fromJson(body, JsonObject.class);
			var error = refusal == null ? null : refusal.get("error");
			return error != null && error.isJsonPrimitive() && error.getAsJsonPrimitive().isString()
				? RouteWire.text(MapPin.plain(error.getAsString()), max) : null;
		}
		catch (RuntimeException unreadable)
		{
			return null;
		}
	}

	/** A reply as text, refusing one longer than {@link #MAX_REPLY_BYTES}: every client's limit but one. */
	static String readBounded(@Nullable ResponseBody body) throws IOException
	{
		return readBounded(body, MAX_REPLY_BYTES);
	}

	/** The body as text, refusing one longer than {@code limit} bytes before it is all in memory. */
	static String readBounded(@Nullable ResponseBody body, int limit) throws IOException
	{
		if (body == null || body.contentLength() > limit)
		{
			throw new IOException("Response too large");
		}
		try (var stream = body.byteStream())
		{
			// Read one byte past the boundary to catch unadvertised or chunked oversize replies.
			var bytes = stream.readNBytes(limit + 1);
			if (bytes.length > limit)
			{
				throw new IOException("Response too large");
			}
			return new String(bytes, StandardCharsets.UTF_8);
		}
	}

	static long nowMs()
	{
		return MapWait.nowMs();
	}
}
