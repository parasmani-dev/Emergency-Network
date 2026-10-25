# Emergency Network Hazard & Route Policy (Phase 7)

Status: PROPOSED / IMPLEMENTED  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Reviewed with: Codex (`team/platform`)

---

## 1. Objectives & Safety Principles

In natural disasters (floods, earthquakes, fires), physical infrastructure degrades rapidly. Roads submerge, bridges collapse, and power lines drop. 

### 1.1 Non-Negotiable Invariants
1. **Asymmetric Route Safety Policy**:
   It is easy to flag a danger; it is hard to declare a route clear. A single observation of an impassable flood or downed power line is sufficient to close or restrict a path. Conversely, an **uncorroborated "all-clear" report cannot automatically erase a hazard** or restore an edge to safe status.
2. **Location is an Estimate with Uncertainty**:
   GPS coordinates are never treated as ground truth. All locations are represented as `(latitude, longitude, uncertainty_radius_m, source, age)`.
3. **Capability-Aware Traversal**:
   An edge classified as `IMPASSABLE_ON_FOOT` due to waist-deep water may still be navigable by a responder equipped with `BOAT_TRANSPORT` and trained in swift-water rescue. The route evaluation engine must check capability compatibility per edge.
4. **Hold and Reroute, Never Send Responders into the Unknown**:
   If all known candidate paths are blocked by hazards or have conflicting uncorroborated safety reports, the system produces `HoldHazardBlocked` or `NoSafeRouteKnown`. It never emits an unverified route as "safe".
5. **No Synthetic Safety Illusion**:
   All synthetic routing evaluations and local graph traversals are explicitly stamped:
   `"SYNTHETIC_ROUTE_ESTIMATE_ONLY: Synthetic graph routing does not guarantee physical flood or route safety. Responders must observe on-scene physical conditions."`

---

## 2. Hazard Data Model

### 2.1 Hazard Observation Structure
```rust
pub struct HazardObservation {
    pub hazard_id: String,
    pub hazard_type: HazardType,
    pub severity: HazardSeverity,
    pub center_location: LocationEstimate,
    pub radius_meters: f64,
    pub reported_monotonic_ms: u64,
    pub reporter_pubkey: String,
    pub corroborations: Vec<String>,
    pub is_all_clear: bool,
}
```

### 2.2 Severity Levels
- `CAUTION`: Navigable with heightened alertness (e.g. wet road, shallow standing water < 10 cm).
- `IMPASSABLE_ON_FOOT`: Water depth 10–50 cm or thick mud. Navigable only with high-clearance 4x4 or specialized water rescue gear.
- `IMPASSABLE_ALL_VEHICLES`: Deep rushing flood water (> 50 cm), collapsed bridge, active electrical fire. Requires watercraft (`BOAT_TRANSPORT`) or air support.
- `TOTAL_DESTRUCTION`: Active fire wall, chemical plume, or total structural collapse. Strictly forbidden to all ground responders.

---

## 3. Asymmetric Hazard Clearance & Corroboration

```
[ Hazard Report ] ──(1 Report)──> [ Edge Blocked / Restricted ]
                                             │
      [ Uncorroborated All-Clear ] ──────────┼──> REJECTED (Uncertainty Retained)
                                             │
      [ Corroborated All-Clear ]   ──────────┴──> [ Edge Re-Opened ]
      (>= 2 Independent Witnesses
       OR Original Reporting Key)
```

1. **Closure Rule**: Any validly signed `HazardObservation` with `is_all_clear == false` that intersects a graph edge immediately restricts that edge.
2. **Clearance Rule**: An incoming report with `is_all_clear == true` clears the restriction **only if**:
   - The reporting key is identical to the original reporting key (`reporter_pubkey == original_reporter_pubkey`); **OR**
   - At least 2 independent peer keys have corroborated the all-clear observation.
3. **Conflicting Reports**: If active reports conflict (e.g., Key A reports "Flooded 1m" 5 minutes ago, Key B reports "Road Dry" 1 minute ago without corroboration), the outcome is `UncertainPassability` with a recommendation to hold or find an alternate detour.

---

## 4. Route Decision Outcomes

The pure function `evaluate_route_safety(...)` produces one of four explicit outcomes:

1. `SafeToProceed`: A sequence of known edges is traversable within responder capabilities.
2. `HoldHazardBlocked`: The primary path is blocked by an active hazard, and no safe alternate exists. Identifies the blocking hazard ID and required capability (e.g. `BOAT_TRANSPORT`).
3. `NoSafeRouteKnown`: No connected path exists in the local graph between origin and destination.
4. `UncertainPassability`: Conflicting or stale observations make passability ambiguous. Advises human reconnaissance or standing by.
