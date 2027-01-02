# Notes for coding agents

Read [`CONTRIBUTING.md`](CONTRIBUTING.md) before changing anything. Follow **Rules a change
must keep** and [Commits and pull requests](CONTRIBUTING.md#commits-and-pull-requests).

- **Done means** `./gradlew clean build -PruneLiteVersion=1.13.10` passes, and a test added for a
  fix fails when the fix is reverted.
- **The Hub reviews an update automatically only under 200k tokens** of `src/main/java` without
  comments. `SourceSizeTest` fails above 740,000 characters. The Hub decides eligibility.
  Keep tables and words a player reads in `src/main/resources`, which it does not count.
- **The plugin's game readers are unverified until seen in a live client.** A green build does not
  prove an id, a varbit or an event order; [`docs/live-checks.md`](docs/live-checks.md) lists
  what still needs checking in game.
- **The network disclosure is a promise.** If a change sends something new, update
  [`docs/network.md`](docs/network.md) and
  [`docs/plugin-hub-submission.md`](docs/plugin-hub-submission.md) in the same commit.
  For a new kind of information raise `Pairing.DISCLOSURE_VERSION` too, which asks every player to
  press Connect again;
  `NetworkDisclosureTest` pins what a snapshot carries. The README is published
  on RuneLite's site at the pinned commit, so it is written for players: how the requests work
  belongs in `docs/network.md`, and building in `CONTRIBUTING.md`.
- **Write for the reviewer.** Read the staged diff before writing a commit and the full branch
  diff before drafting a PR. Use a concrete subject such as `Count each raid reward once in Drop Luck`.
  Read the review thread before replying and answer the specific question. Keep prompts, session
  logs, private details and canned summaries out of public text. Preserve accurate attribution.
- **Clean up before the first push.** Fold local fixups into the change they belong to. Leave
  published history alone unless the owner explicitly authorizes a rewrite of that branch.
- **When asked to merge here, use Squash and merge.** Use the reviewed PR title as the subject
  and check the final message for copied commit lists and missing co-author credits. For a
  Plugin Hub update, use the [submission guide](docs/plugin-hub-submission.md#submit).
- **The README is the Plugin Hub page:** CONTRIBUTING's section of that name.
- **Ask before** pushing, opening a Plugin Hub pull request, or anything else that leaves this
  checkout.

## Keep the Plugin Hub README current

- When a change adds, removes or alters a player-facing feature, control, default or pictured
  surface, review the README in the same pull request and refresh the affected text and pictures.
  Internal changes that leave it accurate need no README edit. Website changes count when they
  affect a feature this README describes.
- Keep the introduction short and lead with features. Put each useful picture in the section
  for the feature it explains, before the explanation; use a focused component capture where
  it tells the story better than a whole sidebar. Keep setup concise and technical detail in docs.
- Keep release history on the website's **What's new** page, linked from the README. Describe
  permanent features in their feature sections rather than repeating them in a version changelog.
- Keep the server notice under **Getting started**, in one line with the privacy policy's link.
  RuneLite's warning at install names the IP address and what is sent. The plugin names every
  field itself, over Connect and in Settings, so the README does not list them.
- Check the relevant plugin and website code and branches before claiming a feature is missing
  or complete. Label website features clearly; a game reader is not itself a sidebar page.
- Capture actual UI with synthetic names and real game sprites where available. Check missing
  sprites against the screenshot fixture before treating them as product bugs. Record stand-ins
  and pending live-client checks in the picture's evidence; never claim a renderer is a game visit.
- After an affected README change, read it as a new player, check links and picture files, and
  inspect a phone preview in both themes for legibility and overflow. Keep capture provenance in
  `docs/review-evidence/`; `readme-2026-11-13.md`, `readme-2026-11-14.md`, `readme-2026-11-29.md`,
  `readme-2026-11-30.md`, `readme-2026-12-27.md` and `readme-2027-01-01.md` record the current sidebar pictures, `tasks-cards-2026-11-11.md` the
  Slayer cards, and `readme-2026-11-06.md` and `readme-2026-11-02.md` the website pictures, with
  their limitations.
