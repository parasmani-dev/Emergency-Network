# Emergency Network Trust, Ingress Budget & Abuse Policy (Phase 9)

Status: PROPOSED / IMPLEMENTED  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Reviewed with: Codex (`team/platform`)

---

## 1. Core Trust & Abuse Invariants

In an open radio mesh environment, any malicious actor with an SDR or Bluetooth dongle can forge identities, inject false distress calls, or flood the frequency.

### 1.1 Non-Negotiable Invariants
1. **Separation of Orthogonal Trust Dimensions (`INV-12`)**:
   Trust is partitioned into 4 non-overlapping, evidence-backed dimensions:
   - $T_{\text{id}}$: Cryptographic key control (valid signature).
   - $T_{\text{claim}}$: Factual claim truthfulness (physical encounter / corroboration).
   - $T_{\text{hazard}}$: Hazard reporting reliability.
   - $T_{\text{relay}}$: Packet forwarding fidelity without dropping.
   *A high score in routing fidelity never inflates claim truth.*
2. **Correlation Caps (Forty Keys ≠ Forty Witnesses)**:
   An attacker generating 40 Ed25519 keys via a single relay node or single MAC cluster is capped. The effective independent witness count is:
   $$N_{\text{eff}} = \min(N_{\text{keys}}, \text{MAX\_CLUSTER\_WITNESSES})$$
   where $\text{MAX\_CLUSTER\_WITNESSES} = 2$.
3. **Bounded Ingress Budgets**:
   Device resources (CPU, RAM, radio duty cycle, battery) are finite. The ingress filter must reject abusive traffic *before* expensive cryptography or memory allocation.
   - Token bucket per sender key: 2 events/sec steady state, burst of 5 tokens.
   - Unknown-sender SOS quota: Max 10 unverified active requests in memory at any time.
4. **No Claim of Unconditional Anonymity or Total Sybil Elimination**:
   Without a central authority or cellular infrastructure, open radio meshes cannot achieve 100% Sybil immunity. The protocol enforces bounded local impact and explicit uncertainty disclosure.

---

## 2. Ingress Evaluation Policy

Every packet ingress evaluates:
```rust
pub fn evaluate_ingress(
    metadata: &PacketMetadata,
    tracker: &mut IngressBudgetTracker,
) -> IngressDecision
```

Outcomes:
- `Allow`: Packet complies with rate, size, and quota budgets.
- `Defer`: Packet is valid but deferred to preserve battery during high radio congestion.
- `Drop(reason)`: Packet discarded with logged reason (`RateLimitExceeded`, `UnknownSenderSosBudgetExhausted`, `OversizedPayload`, `ReplayDetected`).
