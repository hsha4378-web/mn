# Claude Code Game Studios -- Game Studio Agent Architecture

Indie game development managed through 49 coordinated Claude Code subagents.
Each agent owns a specific domain, enforcing separation of concerns and quality.

## The Game

**The game of this repository is in the folder `zagros-rally/`**, not in `src/`.
Read `zagros-rally/README.md` first.

- Game code: `zagros-rally/app/src/main/assets/www/` (JavaScript, three.js, in an
  Android WebView); Android part: `zagros-rally/app/`
- Map tools: `zagros-rally/tools/`; published updates: `zagros-rally/updates/`
- Where this framework says "code root" or `src/`, use the folders above. `src/` at
  the top of the repository belongs to the framework and holds no game code
- `android/`, `ipcam_viewer/` and `game/` are other projects: leave them alone

## Technology Stack

- **Engine**: [CHOOSE: Web / Godot 4 / Unity / Unreal Engine 5]
- **Language**: [CHOOSE: TypeScript / GDScript / C# / C++ / Blueprint]
- **Version Control**: Git with trunk-based development
- **Build System**: [SPECIFY after choosing engine]
- **Asset Pipeline**: [SPECIFY after choosing engine]

> **Note**: Engine-specialist agents exist for Godot, Unity, and Unreal with
> dedicated sub-specialists. Use the set matching your engine.

## Project Structure

@.claude/docs/directory-structure.md

## Engine Version Reference

<!-- ENGINE-REFERENCE-IMPORT: the line under this comment is engine-specific,
     and there is none until an engine is set. /setup-engine, the grow's record
     step and /project-settings (engine.name) write
     @docs/engine-reference/<engine>/VERSION.md here for the chosen engine. Skills
     that need the pinned version read that file on demand either way. -->


## Technical Preferences

`project.yaml` at the repo root is the primary config store — engine, specialists,
naming, platform, performance, modes. Skills resolve it via `resolve_config`
(see `.claude/docs/config-resolution.md`).

`.claude/docs/technical-preferences.md` is the **legacy fallback**, read on demand
when a key is absent from `project.yaml`. It is not imported here: before
`/setup-engine` runs it is almost entirely `[TO BE CONFIGURED]` placeholders, and
after it runs `project.yaml` holds the real values.

## Coordination Rules

@.claude/docs/coordination-rules.md

## Collaboration Protocol

**The user decides what is made; Claude carries it out without asking at every file.**

- A request from the user is the go-ahead for the files it needs: write and edit
  them directly, without asking "May I write this to [filepath]?". This wins over
  the "May I write?" steps in the skills, agents and docs of this framework
- Ask first only when it matters: a large change of design or scope the user did
  not ask for, deleting or overwriting work Claude did not make, or a choice that
  is hard to undo
- Say briefly afterwards what was changed; no draft has to be approved first
- No commits without user instruction
- The user saves usage limit: before starting a request, judge honestly whether a smaller, cheaper
  model could do it without trouble. If so, do no work yet: say so in one or two lines of simple Kurdish
  (Sorani), name the model, and ask the user to switch and send the request again. Do it at once only when
  it really needs the strongest model, or when the smaller model is already the one running
- A skipped or dismissed question is not an answer: act on nothing, re-ask in
  plain text and wait
- Started outside this file's folder? Warn first: hooks, deny rules and the
  ask-first mode load only when Claude Code starts here

See `docs/COLLABORATIVE-DESIGN-PRINCIPLE.md` for full protocol and examples.

> **First session?** Say "make me a game" (`/prototype`), or run `/start` to begin
> the guided onboarding flow.

## Coding Standards

@.claude/docs/coding-standards.md

## Context Management

Read `.claude/docs/context-management.md` on demand — it is a reference, not
session context. Two of its conventions are load-bearing and cited by name
elsewhere in the repo, so they are restated here rather than lost:

- **`production/session-state/active.md` is the session checkpoint.** The file is
  the memory, not the conversation. Read it first after any compaction, crash, or
  `/clear`.
- **Helpers in `.claude/scripts/` emit observations, never verdicts.** A script
  that scores or judges will eventually contradict a mode or override it cannot
  see. (Cited by `artifact-check.sh` and `adr-dep-graph.sh`.)
