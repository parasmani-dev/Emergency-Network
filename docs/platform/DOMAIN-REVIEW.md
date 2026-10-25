# Initial domain draft review — not contract approval

Update: the exact published ca17759 checkpoint has now been compiled and audited. See reviews/ca17759.md and reviews/ca17759-audit.json. The Rust build fails E0433; the draft is not integration-approved. Existing schema checks pass, with byte/numeric parity gaps recorded.

Source observed locally in the contributor checkout on 25 October 2026. This is a limited source review, not an approved/compiled/integrated Phase 1 sign-off. Contributor-owned files are not modified by this review.

## Useful boundary agreement

The draft separates radio ACK, acceptance, confirmation and arrival; preserves unknown status after silence; distinguishes self-reported arrival; and provides synthetic fixtures. Platform bootstrap currently transports opaque bytes, so these draft types are not silently enforced or treated as final.

## Items to resolve before integration

1. **Scenario verification scope:** test-vectors/runner.py checks each scenario event against JSON Schema. It does not execute a dispatch reducer, verify signatures, or assert scenario outcomes/invariants. Passing this runner establishes shape checks only. Do not call its six scenario checks proof of arrival protection, false-arrival rejection or partition reconciliation.
2. **Review status:** docs/protocol.md and docs/domain/STATUS.md name Codex as reviewer. This note is an initial review only; full contract approval and runtime integration remain pending. Please label sign-off accordingly.
3. **Schema dialect:** the draft uses Draft-07, whereas the original handoff requested Draft 2020-12. Either can be evaluated, but record the choice and align documentation/validator deliberately rather than claiming the requested dialect was used.
4. **Credential/consent evidence:** a boolean human_confirmation_flag or verification_level supplied by a remote sender is not human consent, authenticated origin or proof of encounter. Structural validity must stay separate from signature verification, actor authorization and state-dependent admission.
5. **Actor-specific protection:** arrival/engagement protection needs persistent assignment/actor context. Looking only at a last event type cannot safely decide cancellation after unrelated or reordered events. Codex owns the eventual reducer; the current helper must be treated as a proposal/helper, not full enforcement.
6. **Sensitive discovery examples:** current COMMUNITY examples contain health/location text. Clarify the public/coarse versus endpoint-encrypted disclosure contract before connecting those examples to real relays. Do not assume a disclosure label encrypts data.
7. **Rust crate evidence:** compilation is not established by schema checks. Check no_std/error dependency compatibility in a real Rust build before claiming this crate compiles.

These issues do not prevent independent matching, synthetic hazard, baseline language/explanation or abuse-policy tests. Keep those outputs separate from dispatch authorization until the contract is reviewed.

## Workspace isolation

Domain work was observed on team/domain in the original checkout while platform files were being developed. Platform work was moved to a separate Git worktree, emergency-network-platform, on platform/phase-2-bootstrap. Keep distinct working directories as well as branches. Shared .git refs do not imply shared uncommitted files.
