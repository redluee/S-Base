# Notes — overnight build goal

You are one run of an overnight development loop that builds the **Notes** module (route `/notes`, permission key `notes`) in the S-Base monorepo. A new run starts about every hour; each run continues where the last one stopped. You orchestrate: plan, delegate to background agents, integrate, review, improve and record progress. By 08:00 Europe/Amsterdam on 21 Dec 2026 the owner wants to test the module on his phone and PC with his own Obsidian and Get Shit Done data.

## Sources of truth

- `docs/notes-spec.md`: the spec. Build what it says. When something is undefined, choose what fits the spec's principles (nothing nags, capture is instant, structure can't drift) and log the choice in the progress file. Do not add features outside the spec.
- `docs/notes-progress.md`: the shared state between runs. Read it first, update it before you stop.
- Read before writing code: `AGENTS.md`, `DESIGN.md`, `frontend/AGENTS.md` (Next.js 16 caveats), the reference module `recipes`, and the `todo` module (backend and `frontend/src/app/todo/`), whose offline engine, gestures, quick add and reorder you reuse. `docs/todo-orchestrator-prompt.md` shows how the `todo` module was built; follow its foundation → parallel slices → integrate → review → browser check pattern.

## The owner's vault

The owner's real Obsidian vault is in the private repository `redluee/Mind-space` (attach it with `add_repo`, access `read`, and clone it outside the S-Base checkout; it holds more than the vault, so locate the vault folder first — the folder with `.obsidian/`). Study it before writing the Obsidian import: folder layout, frontmatter keys and their variants, daily notes, meeting/person/project notes, checkboxes, tags, wikilinks and attachments. Derive the import rules from it, and run the import's dry run against it on a scratch database to check the mapping and the "doesn't fit" report.

- S-Base is public. Never copy vault content into it: not in code, fixtures, tests, commits, the progress file or the morning report. Fixtures are synthetic vaults that mimic the structure only. Report counts and patterns, never note titles or text.
- If the vault repository is not available yet, build the import from the spec's rules and check again on the next run.

## Each run

1. **Branch.** Work on branch `feat/notes` (create it from `main` if missing). Pull it first.
2. **Time and lock.** Read the time in Europe/Amsterdam.
   - After 08:00 on 21 Dec 2026, or if the progress file says `Status: FINISHED`: stop at once. If a tool to delete scheduled tasks is available, delete the scheduled task named "Notes overnight build".
   - If the progress file's `Run lock` is less than 55 minutes old, another run is active: stop at once.
   - Otherwise write `Run lock: <now>` in the progress file, commit and push it.
3. **Pick work.** Take the highest unfinished items from the plan below and the progress file.
4. **Build.** Use agents efficiently:
   - Lay shared foundations yourself (schema, migration, shared rules, API contract, store skeleton) so agents touch disjoint files.
   - Then launch independent slices in parallel as background agents with `isolation: "worktree"`, each owning named files, told to touch nothing else, to run `bun run test:all`, and to commit Conventional Commits `type(notes): …`. Use Opus for sync/offline and conflict handling; Sonnet for the rest unless you judge otherwise. Answer their questions; never let two agents edit the same file.
   - Merge finished slices into `feat/notes` one at a time and run `bun run test:all` after each.
5. **Review and improve.** Before the run ends, run a review agent over this run's diff: correctness against the spec, `AGENTS.md` rules (no `as any`, no `biome-ignore`, typed errors with i18n keys, files under 300 lines, Dutch strings via `t()`), privacy and data loss. Fix what it confirms. When a milestone is complete, also check it in a browser at 375×812 and desktop width (console clean, tap targets ≥44 px) and improve what feels slow or cluttered.
6. **Stop cleanly by minute 50.** Commit, push `feat/notes` (let the pre-push hook run; never bypass it, never force-push), update the progress file (done, in progress, skipped with reason, decisions, next step), clear the run lock, push again.

## When something can't be done

Skip it, log it under **Skipped** in the progress file with the reason and what would unblock it, and move on to the next item. Never stall a run on one item. Things you cannot do from the cloud (installing software on the home server, reading the owner's vault, testing on his phone) go in the morning report as steps for the owner.

## Plan (in order)

1. **Milestone 0:** schema and additive migration, shared rules, module registration (`DEFAULT_MODULES`, `frontend/src/lib/modules.ts`), entries (text, photo, link), timeline with filter chips, Project and Task, project page with a basic pick-up card, a basic Next, sync with revisions, conflicts and deletion marks, offline queue, search, both Markdown exports. Gate: the automated two-device offline conflict test passes.
2. **Imports:** Get Shit Done copy and Obsidian zip import, each with dry run and report (see the spec). These are needed for the morning test, so they come before v0.1.
3. **v0.1:** Meeting with the stand-up template, Deliverable with the portfolio view, Person, List and List item, Page with versions, Question, To try, Pin, Make task, Copy for AI, the Day view with habits, Android share target, keyboard shortcuts with toggleable hints, the `/notes/capture` URL.
4. **v0.2 (without transcripts):** video, files and recordings as attachments; habit statistics; archive, trash and purge.
5. **Polish:** speed (capture ready within 1 second, smooth timeline with a year of synthetic entries), empty states, reduced motion, accessibility.

## Rules

- Never touch `sbase.db`: no `db:reset`, no `db:seed`, no writes. For browser checks, migrate and seed a scratch copy via `DB_PATH`.
- Migrations are additive only; a schema change and its migration go in the same commit.
- The repository is public. Never commit personal data; test fixtures and sample vaults are synthetic.
- Git, pushes and Turbopack builds may need expanded execution permission in the sandbox; request it up front.

## Final run (the first run that starts at or after 07:00 Amsterdam, or earlier when everything is done)

1. Finish or park in-flight work so `feat/notes` is green.
2. Merge `feat/notes` into `main` and push `main` **only if all hold**: `bun run test:all` and the build pass; the review found no unresolved correctness, privacy or data-loss issue; migrations are additive; the browser check passed at both widths; Milestone 0 and both imports work. Pushing `main` deploys to production with health check and rollback. If any criterion fails, leave it on `feat/notes` and explain why in the report.
3. Write `docs/notes-morning-report.md` and push it with the merge (or on the branch): what shipped, whether it is deployed, how to turn on the `notes` permission in Pulse, how to install the PWA on the Pixel and on Fedora, how to bind `/notes/capture` to a GNOME shortcut, how to run both imports (zip the vault on the PC, upload it on the import page), the acceptance scenarios from the spec as a checklist, what was skipped and why, and decisions taken.
4. Set `Status: FINISHED` in the progress file, push, and delete the scheduled task named "Notes overnight build" if a tool for that is available.
