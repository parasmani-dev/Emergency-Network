# Emergency Network Claim Interpretation & Honest Explanations (Phase 8)

Status: PROPOSED / IMPLEMENTED  
Workstream: Domain (`team/domain`)  
Owner: Contributor  
Reviewed with: Codex (`team/platform`)

---

## 1. Safety Principles & Parsing Invariants

In high-stress disaster communications, messages are frequently fragmented, written in code-mixed vernacular (e.g. Hindi-English / Hinglish), or contain critical negations.

### 1.1 Non-Negotiable Invariants
1. **Negation Protection ("No Boat" ≠ "Has Boat")**:
   A message stating "no boat available", "boat nahi hai", or "cannot swim" must **never** be parsed as an affirmative capability. A negated keyword must yield `NegationStatus::Negated` or be excluded from capability matching.
2. **Procedure Assertion ≠ Credential or Equipment**:
   A text stating "can perform emergency dialysis" or "can deliver baby" is a **self-reported assertion**. It must never be treated as verified medical licensure or physical equipment possession (`INV-07`).
3. **Ambiguity Triggers Confirmation, Not Hallucination**:
   Unseen vocabulary, ambiguous distress cries (e.g. "something bad happened upstairs"), or low-confidence extractions must trigger `requires_human_confirmation = true` rather than invented certainty.
4. **Verbatim Raw Text Preservation (`INV-05`)**:
   Extracted structured tags are accompanied by exact char-offset provenance into the original raw text. The original string is displayed to first responders.
5. **Factual Grounded Explanations**:
   The domain explanation engine uses deterministic structured templates drawn strictly from proven facts:
   - Cites explicit distance and known travel hazards.
   - Discloses evidence limitations (e.g., "Self-claimed skill; no credential verified").
   - Explicitly presents a decline option to the responder.
   - Never fabricates danger levels, clinical advice, or unseen routes.

---

## 2. Negation & Code-Mixed Vernacular Rules

The deterministic parser handles:
- **English Negation Patterns**: `"no "`, `"not "`, `"neither "`, `"without "`, `"cannot "`, `"lack "`, `"out of "`.
- **Hinglish / Hindi Negation Patterns**: `"nahi "`, `"nahin "`, `"mat "`, `"bina "`.
- **Code-Mixed Keyword Mapping**:
  - `paani`, `jal`, `water`, `flood`, `dubo` ➔ `FLOOD_WATER`
  - `dawaii`, `dawa`, `insulin`, `medicine`, `tablet` ➔ `MEDICATION`
  - `kashti`, `nao`, `boat`, `shikara` ➔ `BOAT_TRANSPORT`
  - `saans`, `oxygen`, `cylinder` ➔ `OXYGEN_SUPPLY`
  - `bhookh`, `khana`, `ration`, `food` ➔ `FOOD_RATION`

---

## 3. Grounded Explanation Templates

Generated explanations follow the pattern:
```text
"[Incident {id}] {Urgency} priority at ~{distance}m. Match: {reasons}. Caution: {hazards}. Action: Tap Accept to confirm or Decline to pass."
```
Example:
> *"Incident #42: CRITICAL priority at ~450m. Match: verified TRAUMA_KIT present. Caution: edge flooded (navigable with BOAT_TRANSPORT); skill is self-claimed. Action: Tap Accept to confirm or Decline to pass."*
