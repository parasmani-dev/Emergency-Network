# Executed schema / Rust differential review

Reviewed full SHA: 9dea84653f5bf0270eb350bc3aa73c6cf1f4eacb (merged PR #5). Decision: contract parity NEEDS FIX; existing build/test results remain valid within their scope.

Unlike the previous Python-only parity probes, qa/check_contract_parity.py compiles qa/contract_probe.rs against the actual submitted domain crate. Each case uses identical compact UTF-8 JSON for Rust byte validation, deserialization and shape validation; the schema side includes the same 2048-byte review ceiling. The source is a detached clean worktree; no production files are modified.

Executed with Rust 1.96.0 GNU Windows and the cached dependency toolchain. **55 cases: 46 agreements, 9 divergences.** Corpus: 16 valid fixtures, 12 invalid fixtures, 14 mutations and 13 missing-required-field probes. Complete per-case errors: 9dea846-contract-parity.json.

| Case | Schema | Rust | Required follow-up |
| --- | --- | --- | --- |
| Existing invalid_additional_property fixture | Reject | Accept | Reject unknown envelope fields for this protocol version, consistent with additionalProperties=false |
| Extra envelope field | Reject | Accept | Same unknown-field policy |
| Extra time_record field | Reject | Accept | Apply unknown-field policy to nested structures |
| Extra payload field | Reject | Accept | Apply strictness during typed payload decoding, not only envelope decoding |
| sequence_num serialized as 1.0 | Accept | Reject | Choose/document JSON numeric representation policy; schema integer semantics include mathematically integral floats |
| Uppercase hex public key | Reject | Accept | Align lowercase-only schema and Rust hex checking, or explicitly normalize at a documented boundary |
| Uppercase UUID hex | Reject | Accept | Same identifier normalization decision |
| Explicit null time uncertainty | Reject | Accept | Choose absent vs null representation for unknown and enforce in both layers |
| Explicit null approximate epoch | Reject | Accept | Same optional timestamp policy |

The existing invalid fixture being accepted by Rust is a concrete regression gap. Do not label the shared corpus fully Rust-validated until it is corrected. Unknown fields can also create inconsistent interpretations between implementations; this review does not demonstrate a signature bypass because canonical signing is not implemented here.

Suggested implementation order: unknown-field rejection and shared fixture execution first; then exact identifier and optional-value policy; then numeric representation policy. Treat contract choices as versioned decisions, not changes made merely to make a test green. Full schema/runtime parity for all possible inputs is not proven by this finite corpus.

## Reproduce

Set CARGO_HOME and RUSTUP_HOME to the available project-local toolchain. Run:

```text
python qa/check_contract_parity.py --source-root <clean-checkout> --expected-sha 9dea84653f5bf0270eb350bc3aa73c6cf1f4eacb --cargo <cargo.exe> --output <report.json>
```

The default Rust toolchain is 1.96.0; dependencies must be cached for offline execution. jsonschema is pinned in integration/contract-audit/requirements.txt. Exit 1 is the expected result for this SHA because divergences were found, not a compilation failure. Exit 2 indicates build/harness setup failure.

This is Codex-owned QA. Antigravity can continue its Android milestone while production contract fixes are scheduled through issue #3. No Android, BLE, signature verification, lifecycle reconciliation, real credential or physical dispatch behavior was checked.
