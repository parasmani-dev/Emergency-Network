> Ownership update: [Current ownership](docs/CURRENT-OWNERSHIP.md) supersedes the older phase/path assignments below. Technical acceptance criteria remain applicable.

# Emergency Network

Android-first research prototype for decentralized victim/responder coordination over peer radio. No operational server/account/internet requirement.

**Status:** scaffold and source/build investigation only. No successful core/APK build, integrated application or physical radio result is claimed.

## Start here

- [Five-phase-each team plan](docs/TEAM-SPLIT.md)
- [Contributor's complete five-phase handoff](docs/FRIEND-HANDOFF.md)
- [Workflow and branch commands](docs/TEAM-WORKFLOW.md)
- [Coordination/interface contract](docs/COORDINATION-CONTRACT.md)
- [Full implementation acceptance gates](docs/IMPLEMENTATION-PLAN.md)

These links are relative to the repository. If browser access fails, sign into an account with repository access, accept the owner's collaborator invitation, or read the files after cloning.

## Team split

Phase 0 remains Codex-led setup. The ten product phases are split five each:

| Workstream | Branch | Phases |
|---|---|---|
| Platform / Codex | team/platform | 2 simulator/state; 3 Android; 4 BLE; 6 reconciliation; 10 integrated evaluation |
| Domain / contributor | team/domain | 1 protocol/types; 5 matching; 7 hazards/routes; 8 language/explanations; 9 trust/abuse |

Equal phase counts do not guarantee equal effort. Use explicit interfaces, fixtures and independent tests to keep moving while integration is pending. Old build/phase-0 and protocol/phase-1 branches are retained but superseded as workstreams.

Provisional stack: Rust core/domain library + Kotlin Android shell. DisasterMesh is a foundation candidate. Model/router integration requires separate experiments. Do not merge four upstream builds.

A signature proves key control, not a medical qualification. Network partitions can cause concurrent dispatch. Preserve these limits.

New project source licensing is pending an owner decision; upstream licenses remain unchanged. Never commit credentials or real health/location logs.
