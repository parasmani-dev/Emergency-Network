# Parallel team workflow

## Shared baseline

The initial scaffold is shared on main. Both feature branches start from that same commit. main is for reviewed integration. Branch protection settings have not been configured; these are workflow rules, not enforced guarantees.

## Ownership

| Path | Owner |
|---|---|
| README.md, AGENTS.md, .gitignore, .gitattributes | Senior |
| docs/TEAM-WORKFLOW.md, docs/COORDINATION-CONTRACT.md, docs/IMPLEMENTATION-PLAN.md, docs/PHASE-1-HANDOFF.md | Senior |
| docs/build/**, scripts/**, upstream-manifest.json, .github/**, future build manifests/lockfiles | Phase 0 senior |
| docs/protocol.md, docs/threat-model.md, docs/invariants.md, docs/phase-1/** | Phase 1 contributor |
| schemas/**, test-vectors/** | Phase 1 contributor, proposals until reviewed |
| core/**, android/**, simulator/** | Unassigned until Phase 0/1 integration review |

Phase 1 must not edit root files, build manifests or lockfiles. Phase 0 must not edit Phase 1-owned files while that branch is under development. Integration changes occur after the first PR is merged, or by explicit ownership transfer.

## Contributor commands

After the initial scaffold and branch have been pushed:

```powershell
git clone https://github.com/parasmani-dev/Emergency-Network.git
cd Emergency-Network
git fetch origin
git switch --track origin/protocol/phase-1
```

If the local branch already exists, use `git switch protocol/phase-1` instead of recreating it.

Work in small coherent commits:

```powershell
git status --short
git add docs/protocol.md docs/threat-model.md docs/invariants.md docs/phase-1 schemas test-vectors
git diff --cached --stat
git commit -m "Specify dispatch lifecycle and bounded event contract"
git push -u origin protocol/phase-1
```

Only stage paths that exist and belong to your role. Inspect the staged diff. Never commit local model weights, tools, upstream checkouts or credentials.

Open a draft PR from protocol/phase-1 to main, titled "Phase 1: protocol, threats and invariants". Request the senior review. Do not merge your own PR or push directly to main. Share the PR URL with the team.

## Sync and review

- Daily short update: completed deliverable, evidence, blocker/question, next task.
- The senior reviews draft protocol decisions before implementation depends on them.
- To incorporate reviewed main changes: commit your work, `git fetch origin`, then `git merge origin/main`. Resolve deliberately; do not force-push.
- Keep the friend branch as one-person ownership. Senior review comments should not silently rewrite it.
- Expected merge order: Phase 0 build baseline, then Phase 1 protocol. Either may merge first if independently complete, but both gates are required before Phase 2 implementation.
- The senior performs an integration review after both merge: source pin/toolchain assumptions vs protocol representation/crypto capabilities.
- Each next phase gets a fresh branch from current main and fresh path ownership.

Separate files reduce textual merge conflicts; they do not eliminate design conflicts. Raise contract changes early. No guarantee of zero merge conflicts is made.
