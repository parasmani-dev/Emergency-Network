# Final sprint: simplified reports and advisory setup (0.14)

## Demo

Update all phones without uninstalling/clearing data. New report → **Try a demo sentence** inserts an ordinary input into the editable composer; it uses the same real Rust/JNI analysis as manually typed text. No canned outputs or demo-only inference path exists.

Tested examples are listed in the verification checkpoint after execution:

1. `Ground floor is flooded with water. I need a boat. No medical assistance needed.`
2. `paani ki tanki bhar gayi hai mujhe boat chahiye and medical assistance nhi chahiye`
3. `भूतल पर पानी भर गया है चिकित्सा सहायता नहीं चाहिए`

Expected meanings: English has a flood observation, boat need and explicitly negated medical need. Hinglish has a full water-tank observation (not automatically a flood), boat need and explicitly negated medical need. Hindi has a flood observation and explicitly negated medical need. Finite parser coverage is not universal language understanding. Unknown clauses retain their exact text with a clarification label; they are not silently turned into a capability.

Composer output, Hub cards and Command request cards show the interpreted clauses without repeating the full source sentence as a second headline. Hub keeps the original signed wording under a collapsed **Original message** disclosure, preserving an audit trail; the transmitted signed source bytes are not rewritten. Read that source when details, names, quantities or other context matter; the interpretation is not a replacement for source verification. Raw source and evidence also remain in exports and detailed evidence. English/Hindi/Hinglish support remains finite and no claim is made that every sentence converts correctly.

## Command activation

1. Open Hub once so the shared identity/journal is loaded.
2. Open Command → **Enable this device for prototype advisories**.
3. Read the full-key/local-approval explanation, enter a unit/camp name, then **Approve locally & enable**. Confirm the phone credential when configured.
4. Expand Broadcast public advisory → New official advisory → choose CAMP_LOCATION, enter a title/directions → Sign advisory.
5. Return to Hub: the camp advisory is visible. With connected phones, signed history propagates and storage receipts appear. Each receiving phone separately decides whether to approve this authority key. A local approval is not government accreditation.

This publishes to connected app phones, **not a website**. There is no website/government endpoint configured. Use Share reports with officials for an explicitly selected external recipient. A storage receipt does not prove a camp exists or an official read a notice.

## Simplification

The Hub direct-peer diagnostic list is removed; **Connect phones / manage sharing** remains so phones can still connect. The Hazards/uncertainty screen no longer exposes proposed-path coordinate inputs or assessment controls. Shared hazard reporting, history and backend assessment tests remain. The report's old route action is now View shared hazards.
