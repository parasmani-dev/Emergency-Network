# Executed adversarial triage review

Source: 9dea84653f5bf0270eb350bc3aa73c6cf1f4eacb. Rust 1.96.0 GNU Windows. Seven actual Rust API tests: **two controls pass; five regression requirements fail**. No production source changed. Report: 9dea846-triage-checks.json.

## Findings

1. **High priority: stale providers defeat scarcity protection.** One fresh medic plus two AVAILABLE-but-stale medics, a LOW target and a visible CRITICAL medical incident. The fresh medic is proposed for LOW. compute_capability_counts runs before heartbeat filtering, so the two stale medics inflate the count to three even though the candidate loop subsequently excludes them. Count distinct eligible fresh providers using the same local-clock policy as ranking.
2. **High priority: duplicate evidence defeats scarcity protection and inflates score.** Repeating the same MEDICAL capability three times in one responder makes the pool appear to contain three providers. Repeating one peer-witnessed capability twenty times changes the medical match score from 109 to 299 at an unchanged location. Count distinct responder identities per tag and score each required tag once, using a documented evidence-selection rule.
3. **High priority: replayed snapshots defeat scarcity protection and create repeated proposals.** Three copies of the same responder snapshot make the sole medic eligible for LOW and return three proposals for that identity when reservation is disabled. Normalize snapshots by identity before scarcity and proposal generation; define deterministic conflict handling rather than trusting input ordering.

The two passing controls show that a genuinely sole fresh medic is reserved when no inflation is present and that an individually stale responder is excluded. The failure lies in pool aggregation, not absence of the basic reservation branch.

These tests call rank_candidates on typed public inputs without the event ingestion adapter. If an adapter is intended to normalize inputs, that precondition is currently unenforced here and must be implemented and tested at the real boundary. The stale-provider case does not require duplicate inputs. Findings establish wrong local proposals, not an observed physical dispatch or proof that all remote packets reach this API.

## Reproduction

With the local Rust toolchain environment configured:

```text
python qa/run_domain_checks.py --suite triage --source-root <clean-checkout> --expected-sha 9dea84653f5bf0270eb350bc3aa73c6cf1f4eacb --cargo <cargo.exe> --output <report.json>
```

Exit 1 reflects five failing behavioral checks after successful compilation. Test source: qa/triage_adversarial.rs. Treat repeated evidence and identity as idempotent, and derive scarcity only from distinct eligible providers. Regression success requires preserving both passing controls while correcting all five failures.

Antigravity can continue Android milestone A. Queue these production matching fixes before enabling real dispatch proposals in the integrated app. Codex owns this independent QA suite and will recheck the implementation's next fixed SHA through issue #3. No Android, radio, credentials or physical safety is verified by this suite.
