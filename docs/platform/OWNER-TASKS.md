# Your role — product owner and test coordinator

You do not need to write code. Send answers in the chat; Codex can record them without asking you to edit source or resolve Git conflicts.

## Task 1: device inventory (10 minutes)

List:
- Number of available Android phones and models.
- Android version of each, if known.
- Whether you can use two phones together and later three.
- Whether these are your own/consented test devices.
- Whether installing a debug test APK is possible.
- Availability of USB data cables and a laptop.

Do not enable debugging, install software or perform risky outdoor tests until there is a concrete test build and instructions.

## Task 2: ten fictional test stories (20–30 minutes)

For each:
- what the victim reports, in their own words;
- approximate/uncertain location description;
- available responders/equipment;
- one complication (low battery, refusal, partition, conflicting report);
- what you expect the app to display or ask;
- what it must never claim.

Use invented people/locations. No real health data, phone numbers or exact home addresses. You are specifying expectations, not clinical treatment or medical urgency rules.

Example: "A household requests medicine help; location is uncertain; one responder says they have a boat; the route has an unconfirmed flood report. The app should ask for capability/route confirmation and must not label either verified."

## Task 3: choose the initial demo (5 minutes)

Recommended: two phones exchange a request; a responder accepts; a third phone later demonstrates relay delivery. Simulation covers partitions/attackers separately. Decide:
- First language plus second language/code-mixed pair.
- Which fictional scenario should open the demo.
- Who will act as victim and responder during a controlled indoor exercise.

## Monitor both contributors (5 minutes per check-in)

GitHub:
- Branch commits show published changes, not completed functionality.
- PRs show reviewable work. Read the PR's tests and limitations.
- Actions show automated checks once the workflow exists on the relevant branch.
- Green CI is not device verification or phase completion.

Ask each contributor to maintain:
- Platform: docs/platform/STATUS.md
- Domain: docs/domain/STATUS.md

Each note should say: current task, files/commit, exact checks/results, blocker, next independent task, evidence level. The domain note belongs to your friend; Codex will not invent it.

From the local clone:
```powershell
python scripts/team_status.py --refresh
```
The script uses normal Git access; without refresh, the displayed refs may be stale. It reads published status notes and never turns commit counts into completion percentages.

Local isolation: the contributor's checkout is emergency-network; Codex uses emergency-network-platform on platform/phase-2-bootstrap. Never switch the branch in a working folder another contributor is actively using. On separate computers each person uses their own clone. On one computer use distinct clones/worktrees.

## What not to merge yet

Do not merge a PR merely because documentation exists or a CI check is green. Ask:
1. What behavior changed?
2. Which exact checks passed?
3. What remains unverified?
4. Does it change the other workstream's contract?
5. Is this ready to integrate, or still a draft?

Share the friend's PR/commit URL here when it is ready for review. Codex cannot observe unpushed work on their machine.
