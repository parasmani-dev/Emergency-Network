> Ownership update: [Current ownership](CURRENT-OWNERSHIP.md) supersedes the older phase/path assignments below. Technical acceptance criteria remain applicable.

# Team workflow v2

Supersedes the earlier Phase-1-only assignment. Read TEAM-SPLIT.md for ownership and FRIEND-HANDOFF.md for the contributor's full tasks.

## Branches

- main: reviewed integration and shared scaffold.
- team/platform: Codex, Phases 2,3,4,6,10 plus Phase 0 build setup.
- team/domain: contributor, Phases 1,5,7,8,9.
- Old build/phase-0 and protocol/phase-1 are preserved; do not continue new work there by default.

Each workstream has one owner. For small later PRs, use a fresh phase branch from reviewed main, retaining ownership. Avoid accumulating five phases into one final PR.

## Contributor start

```powershell
git clone https://github.com/parasmani-dev/Emergency-Network.git
cd Emergency-Network
git fetch origin
git switch --track origin/team/domain
```

If already cloned, fetch and switch; commit/preserve current local work before switching. If the branch already exists locally, just switch to it.

Repository access: private repositories require a permitted signed-in account. The owner must invite the contributor and the contributor must accept. This workflow does not itself grant access or change repository visibility.

## Working rules

1. Stage only owned files and inspect the staged diff.
2. Commit small coherent changes and push your own branch.
3. Open a draft PR early; state checks, failures, contract version and open decisions.
4. Review shared interfaces early; continue independent tests/fixtures while review is pending.
5. Merge reviewed working slices frequently. Do not wait until both people finish five phases.
6. Before a new slice, fetch and merge current main into a clean working branch. Do not force-push.
7. Never silently resolve an integration problem by editing the other person's code.
8. If blocked, select the next independent task from TEAM-SPLIT's fallback table and record what remains unverified.

Branch protection is not configured. These are team rules, not enforced permissions. Disjoint paths reduce textual conflicts; semantic conflicts still require review.

## Validation and updates

Each update: changed files, contract version, exact commands/results, blocker, next independent task.

Run domain tests from its independent manifest when it exists:
```powershell
cargo test --manifest-path domain/Cargo.toml
```

Codex's adapters translate domain outputs into platform actions. Domain policies cannot create acceptance/arrival. An untested stub is explicitly labeled, never reported as working integration.
