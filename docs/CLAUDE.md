# Docs rules

## Folders

| Folder | Holds |
|---|---|
| `handoffs/` | Context and starter prompts for the next dev/agent session. |
| `research/` | Investigations, option comparisons, review findings. |
| `ops/` | Infra, deploy, runbooks, cost, incidents. |
| `adr/` | Architecture decisions (`NNNN-<decision>.md`). |
| `specs/` | Living per-feature specs + `INDEX.md`. Written only by the `spec-memory-sync` subagent, which owns the format and limits (`~/.claude/agents/spec-memory-sync.md`). |
| `memory/` | `INDEX.md` routes to one file per domain, each starting with a `## Rules` list. Written only by `spec-memory-sync`, which owns the format. |

Create a folder when its first file needs it. No other top-level folders and nothing new at the `docs/` root: ask the user first. Files that were there before these rules stay where they are.

## File names

- Default is dated: `YYYY-MM-DD-<topic>.md`. This covers changes, research, runbooks and handoffs.
- Undated `<feature>[-<topic>].md` only for the living reference of a complete feature. Edit it in place, never add a second one.
- `<topic>` is short kebab-case. Leave out words the folder already says (`-handoff`, `-guide`, `-doc`).
