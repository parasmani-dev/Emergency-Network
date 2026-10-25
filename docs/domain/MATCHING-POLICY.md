# Emergency Network Matching & Triage Policy (Phase 5)

Status: PROPOSED / IMPLEMENTED  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Reviewed with: Codex (`team/platform`)

---

## 1. Objectives & Non-Negotiable Boundaries

The Emergency Network matching policy operates entirely on **local, incomplete, and potentially stale mesh observations**.

### 1.1 Non-Negotiable Invariants
1. **Proposals, Never Mutations**:
   The matching engine produces ranked candidate proposals (`CandidateProposal`) and exclusion reasons (`ExcludedCandidate`). It **never** mutates assignment state, creates an acceptance, or marks an incident resolved. Human consent is strictly required for dispatch (`INV-01`).
2. **Local Ranking ≠ Global Optimum**:
   In a partitioned peer-to-peer radio mesh, no node has global knowledge. The output is explicitly labeled as a **local heuristic ranking**, never a guarantee of global optimality or clinical perfection.
3. **Clinical Urgency Independence**:
   The domain code does not invent arbitrary medical diagnoses. It accepts explicit structured urgency levels (`Low`, `Medium`, `High`, `Critical`) and capability requirements from incident inputs.
4. **Scarcity & Opportunity Cost Awareness**:
   A sole qualified responder with scarce capabilities (e.g., advanced life support, swift water boat) must not be squandered on a low-urgency task when a higher-urgency compatible task is visible in the local mesh.
5. **Freshness & Staleness Discipline**:
   Lack of recent radio heartbeat translates to `StaleAvailability` or `Unknown` (`INV-04`). Stale responders are demoted or excluded, never assumed available.
6. **Re-offer After Decline Without Cancellation**:
   If a responder declines or is unreachable, the matching engine generates a proposal for the next best candidate. It never declares the victim resolved or closes the incident.

---

## 2. Input Models

```
LocalContext
├── evaluation_monotonic_ms (local monotonic reference)
├── heartbeat_timeout_ms (threshold for stale availability)
├── all_active_incidents (locally visible competing incidents)
└── known_responders (snapshots of available/busy responders)
```

### 2.1 Responder Snapshot
- `responder_pubkey`: Ed25519 public key (64 hex characters).
- `availability_status`:
  - `Available`: Actively listening, ready for assignment.
  - `Busy`: Currently assigned to another incident.
  - `Resting`: In mandatory fatigue recovery.
  - `Unknown`: Unreachable or heartbeat timed out.
- `last_heartbeat_monotonic_ms`: Monotonic timestamp of last received beacon.
- `capabilities`: List of capability tags with evidence levels (`SelfClaimed`, `PeerWitnessed`, `CryptographicCredential`).
- `equipment`: List of physical equipment items.
- `location`: `LocationEstimate` with uncertainty radius.

### 2.2 Incident Snapshot
- `incident_id`: UUIDv4.
- `raw_text`: Preserved user text.
- `urgency`: `Low`, `Medium`, `High`, `Critical`.
- `required_capabilities`: Tags required for response.
- `required_equipment`: Equipment required for response.
- `location`: `LocationEstimate`.
- `reported_monotonic_ms`: Monotonic timestamp of incident report.

---

## 3. Matching & Scarcity Algorithm

For an active incident $I_{\text{target}}$ and candidate responder $R$:

### Step 1: Hard Eligibility Filter
Responder $R$ is immediately excluded (`ExcludedCandidate`) if:
- `availability_status == Busy` ➔ Exclusion: `StatusBusy`.
- `availability_status == Resting` ➔ Exclusion: `StatusResting`.
- `evaluation_monotonic_ms - last_heartbeat_monotonic_ms > heartbeat_timeout_ms` ➔ Exclusion: `StaleAvailability`.
- Missing any strictly required capability ➔ Exclusion: `CapabilityMismatch`.
- Missing any strictly required equipment ➔ Exclusion: `EquipmentMissing`.

### Step 2: Capability Scarcity Calculation
For each capability $c$, calculate its local rarity across all known active responders $N_{\text{responders}}$:
$$S(c) = \frac{1}{\max(1, \text{Count}(\text{Responders with } c))}$$
If only 1 responder possesses capability $c$, $S(c) = 1.0$ (critical scarcity).

### Step 3: Opportunity Cost Assessment
Does another visible incident $I_{\text{competing}}$ need responder $R$'s scarce capabilities more urgently than $I_{\text{target}}$?
$$\text{UrgencyWeight}(\text{Low}) = 1.0, \quad \text{UrgencyWeight}(\text{Medium}) = 2.0$$
$$\text{UrgencyWeight}(\text{High}) = 4.0, \quad \text{UrgencyWeight}(\text{Critical}) = 8.0$$

If there exists any visible incident $I_k$ such that:
$$\text{UrgencyWeight}(I_k) > \text{UrgencyWeight}(I_{\text{target}}) + 2.0$$
and $I_k$ requires a capability $c \in R.\text{capabilities}$ where $S(c) \ge 0.5$, then responder $R$ is flagged with an **Opportunity Cost Penalty** or excluded with reason:
`ReservedForHigherUrgency { competing_incident_id: I_k.id, reason: "Sole known medic reserved for critical trauma" }`.

### Step 4: Proximity & Uncertainty Scoring
Estimated travel distance $d$ in meters between responder and incident:
$$\text{DistancePenalty} = \min\left(50.0, \frac{d}{100.0}\right)$$
$$\text{UncertaintyPenalty} = \frac{R.\text{location.uncertainty} + I.\text{location.uncertainty}}{20.0}$$

### Step 5: Composite Ranking Score
$$\text{Score}(R, I_{\text{target}}) = \text{BaseCapabilityScore} + \text{EvidenceBonus} - \text{DistancePenalty} - \text{UncertaintyPenalty} - \text{OpportunityCostPenalty}$$

Where:
- $\text{EvidenceBonus}$: $+10.0$ for `PeerWitnessed`, $+20.0$ for `CryptographicCredential`, $+0.0$ for `SelfClaimed`.
- If capability is `SelfClaimed`, the proposal is tagged with `UNVERIFIED_SELF_CLAIM` disclaimer.

---

## 4. Re-offer Policy on Decline or Expiry

When an assignment offer is `declined` or an accepted responder becomes `unreachable`:
1. The incident status remains `OpenUnassigned`.
2. The declining responder's pubkey is appended to `excluded_responders` for that incident.
3. The matching engine re-runs on the remaining pool, proposing candidate #2.
4. The system **never** marks the incident closed or assumes the victim resolved.

---

## 5. Output Data Contract

```rust
pub struct MatchingResult {
    pub incident_id: String,
    pub ranked_candidates: Vec<CandidateProposal>,
    pub excluded_candidates: Vec<ExcludedCandidate>,
    pub local_knowledge_disclaimer: String,
}
```

Every result includes:
`local_knowledge_disclaimer: "LOCAL_RANKING_ONLY: Based strictly on local mesh observations. Does not guarantee global optimality or physical availability. Responders and dispatchers must confirm in person."`
