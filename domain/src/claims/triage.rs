//! Provisional adult START observations. No diagnosis, credential or death determination.
//! Unknown answers never become false. Children require a pediatric assessment.
use serde::{Deserialize, Serialize};
use std::collections::{BTreeMap, BTreeSet};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum TriageLevel {
    Red,
    Yellow,
    Green,
    Black,
    Unassessed,
}
impl TriageLevel {
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Red => "RED",
            Self::Yellow => "YELLOW",
            Self::Green => "GREEN",
            Self::Black => "BLACK",
            Self::Unassessed => "UNASSESSED",
        }
    }
}
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub struct StartAssessmentInput {
    pub age_group: String,
    pub can_walk: Option<bool>,
    pub spontaneous_breathing: Option<bool>,
    pub breathing_after_airway: Option<bool>,
    pub respiratory_rate_over_30: Option<bool>,
    pub radial_pulse_present: Option<bool>,
    pub obeys_commands: Option<bool>,
    pub trained_assessor: bool,
}
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Assessment {
    pub level: TriageLevel,
    pub reason: String,
}
impl StartAssessmentInput {
    pub fn evaluate(&self) -> Assessment {
        use TriageLevel::*;
        let (level, reason) = if self.age_group != "ADULT" {
            (Unassessed, "PEDIATRIC_OR_AGE_UNKNOWN")
        } else if !self.trained_assessor {
            (Unassessed, "TRAINED_ASSESSMENT_REQUIRED")
        } else {
            match self.can_walk {
                Some(true) => (Green, "WALKING"),
                None => (Unassessed, "WALKING_UNKNOWN"),
                Some(false) => match self.spontaneous_breathing {
                    None => (Unassessed, "BREATHING_UNKNOWN"),
                    Some(false) => match self.breathing_after_airway {
                        Some(true) => (Red, "BREATHING_AFTER_AIRWAY"),
                        Some(false) => (Black, "NO_BREATHING_AFTER_AIRWAY"),
                        None => (Unassessed, "AIRWAY_REASSESSMENT_REQUIRED"),
                    },
                    Some(true) => match self.respiratory_rate_over_30 {
                        Some(true) => (Red, "RESPIRATION_OVER_30"),
                        None => (Unassessed, "RESPIRATION_UNKNOWN"),
                        Some(false) => match self.radial_pulse_present {
                            Some(false) => (Red, "RADIAL_PULSE_ABSENT"),
                            None => (Unassessed, "PULSE_UNKNOWN"),
                            Some(true) => match self.obeys_commands {
                                Some(false) => (Red, "CANNOT_FOLLOW_COMMANDS"),
                                Some(true) => (Yellow, "RPM_WITHIN_THRESHOLDS"),
                                None => (Unassessed, "COMMAND_RESPONSE_UNKNOWN"),
                            },
                        },
                    },
                },
            }
        };
        Assessment {
            level,
            reason: reason.into(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Tag {
    pub assessment: StartAssessmentInput,
    pub trapped: bool,
    pub timestamp_ms: u64,
}
impl Tag {
    // Compact signed payload; one anonymous casualty per root, no free text or PII fields.
    pub fn parse(wire: &str) -> Result<Self, String> {
        let p: Vec<_> = wire.split('|').collect();
        if p.len() != 12 || p[0] != "T1" || !["ADULT", "CHILD", "INFANT", "UNKNOWN"].contains(&p[1])
        {
            return Err("Invalid triage payload".into());
        }
        fn answer(s: &str) -> Result<Option<bool>, String> {
            match s {
                "Y" => Ok(Some(true)),
                "N" => Ok(Some(false)),
                "U" => Ok(None),
                _ => Err("Invalid assessment answer".into()),
            }
        }
        let trapped = answer(p[8])?.ok_or("Missing trapped status")?;
        let trained = answer(p[9])?.ok_or("Missing assessor acknowledgement")?;
        if p[10] != "1" {
            return Err("One casualty per tag required".into());
        }
        let timestamp_ms = p[11]
            .parse::<u64>()
            .map_err(|_| "Invalid local timestamp")?;
        if timestamp_ms == 0 || timestamp_ms > 253402300799999 || timestamp_ms.to_string() != p[11]
        {
            return Err("Invalid local timestamp".into());
        }
        Ok(Self {
            assessment: StartAssessmentInput {
                age_group: p[1].into(),
                can_walk: answer(p[2])?,
                spontaneous_breathing: answer(p[3])?,
                breathing_after_airway: answer(p[4])?,
                respiratory_rate_over_30: answer(p[5])?,
                radial_pulse_present: answer(p[6])?,
                obeys_commands: answer(p[7])?,
                trained_assessor: trained,
            },
            trapped,
            timestamp_ms,
        })
    }
}
#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(deny_unknown_fields)]
pub struct TriageRecord {
    pub id: String,
    pub casualty_id: String,
    pub parent: String,
    pub actor: String,
    pub wire: String,
    pub level: TriageLevel,
}
#[derive(Debug, Clone, Serialize, Default)]
pub struct TriageCensusSummary {
    pub total_casualties: u32,
    pub red_immediate: u32,
    pub yellow_delayed: u32,
    pub green_minor: u32,
    pub black_triage: u32,
    pub unassessed: u32,
    pub trapped_count: u32,
    pub conflicts: u32,
    pub pending_or_rejected: u32,
    pub casualties: Vec<Casualty>,
}
#[derive(Debug, Clone, Serialize)]
pub struct Casualty {
    pub casualty_id: String,
    pub event_id: String,
    pub actor: String,
    pub level: TriageLevel,
    pub reason: String,
    pub trapped: bool,
    pub conflict: bool,
    pub wire: String,
}
fn uuid(s: &str) -> bool {
    s.len() == 36
        && s.bytes().enumerate().all(|(i, b)| {
            if [8, 13, 18, 23].contains(&i) {
                b == b'-'
            } else {
                b.is_ascii_digit() || (b'a'..=b'f').contains(&b)
            }
        })
}
pub fn compute_census(records: &[TriageRecord]) -> Result<TriageCensusSummary, String> {
    if records.len() > 512 {
        return Err("Triage history limit exceeded".into());
    }
    let mut all = BTreeMap::<String, &TriageRecord>::new();
    for r in records {
        if !uuid(&r.id)
            || !uuid(&r.casualty_id)
            || (!r.parent.is_empty() && !uuid(&r.parent))
            || r.actor.len() != 64
            || !r
                .actor
                .bytes()
                .all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
        {
            return Err("Invalid triage identifiers".into());
        }
        if let Some(old) = all.insert(r.id.clone(), r) {
            if old != r {
                return Err("Conflicting event identity".into());
            }
        }
    }
    let mut summary = TriageCensusSummary::default();
    let mut accepted = BTreeSet::new();
    for root in all
        .values()
        .filter(|r| r.id == r.casualty_id && r.parent.is_empty())
    {
        let Ok(tag) = Tag::parse(&root.wire) else {
            continue;
        };
        if tag.assessment.evaluate().level != root.level {
            continue;
        }
        let mut reachable = BTreeSet::from([root.id.clone()]);
        loop {
            let before = reachable.len();
            for r in all.values() {
                if r.casualty_id == root.id
                    && r.actor == root.actor
                    && reachable.contains(&r.parent)
                    && !reachable.contains(&r.id)
                    && Tag::parse(&r.wire).is_ok_and(|t| t.assessment.evaluate().level == r.level)
                {
                    reachable.insert(r.id.clone());
                }
            }
            if reachable.len() == before {
                break;
            }
        }
        let leaves: Vec<_> = reachable
            .iter()
            .filter(|id| {
                !all.values()
                    .any(|r| reachable.contains(&r.id) && r.parent == **id)
            })
            .collect();
        // Concurrent reassessments need human review; never choose by untrusted wall-clock.
        let conflict = leaves.len() != 1;
        let selected = all[leaves.first().map(|s| s.as_str()).unwrap_or(&root.id)];
        let current = Tag::parse(&selected.wire)?;
        let result = current.assessment.evaluate();
        let level = if conflict {
            TriageLevel::Unassessed
        } else {
            result.level
        };
        let trapped = if conflict {
            leaves
                .iter()
                .any(|id| Tag::parse(&all[id.as_str()].wire).is_ok_and(|t| t.trapped))
        } else {
            current.trapped
        };
        summary.total_casualties += 1;
        summary.trapped_count += u32::from(trapped);
        summary.conflicts += u32::from(conflict);
        match level {
            TriageLevel::Red => summary.red_immediate += 1,
            TriageLevel::Yellow => summary.yellow_delayed += 1,
            TriageLevel::Green => summary.green_minor += 1,
            TriageLevel::Black => summary.black_triage += 1,
            TriageLevel::Unassessed => summary.unassessed += 1,
        }
        summary.casualties.push(Casualty {
            casualty_id: root.id.clone(),
            event_id: selected.id.clone(),
            actor: root.actor.clone(),
            level,
            reason: if conflict {
                "CONCURRENT_REASSESSMENT".into()
            } else {
                result.reason
            },
            trapped,
            conflict,
            wire: selected.wire.clone(),
        });
        accepted.extend(reachable);
    }
    summary.pending_or_rejected = (all.len() - accepted.len()) as u32;
    Ok(summary)
}

#[cfg(test)]
mod tests {
    use super::*;
    fn input() -> StartAssessmentInput {
        Tag::parse("T1|ADULT|N|Y|U|N|Y|Y|N|Y|1|1")
            .unwrap()
            .assessment
    }
    #[test]
    fn clinical_branches() {
        let i = input();
        assert_eq!(i.evaluate().level, TriageLevel::Yellow);
        let mut x = i.clone();
        x.can_walk = Some(true);
        assert_eq!(x.evaluate().level, TriageLevel::Green);
        for field in 0..3 {
            let mut x = i.clone();
            match field {
                0 => x.respiratory_rate_over_30 = Some(true),
                1 => x.radial_pulse_present = Some(false),
                _ => x.obeys_commands = Some(false),
            }
            assert_eq!(x.evaluate().level, TriageLevel::Red);
        }
    }
    #[test]
    fn apnea_requires_reassessment() {
        let mut i = input();
        i.spontaneous_breathing = Some(false);
        assert_eq!(i.evaluate().level, TriageLevel::Unassessed);
        i.breathing_after_airway = Some(true);
        assert_eq!(i.evaluate().level, TriageLevel::Red);
        i.breathing_after_airway = Some(false);
        assert_eq!(i.evaluate().level, TriageLevel::Black);
    }
    #[test]
    fn missing_and_pediatric_answers_never_classify() {
        for age in ["CHILD", "INFANT", "UNKNOWN"] {
            let mut i = input();
            i.age_group = age.into();
            i.can_walk = Some(true);
            assert_eq!(i.evaluate().level, TriageLevel::Unassessed);
        }
        let mut i = input();
        i.trained_assessor = false;
        assert_eq!(i.evaluate().level, TriageLevel::Unassessed);
        i = input();
        i.radial_pulse_present = None;
        assert_eq!(i.evaluate().level, TriageLevel::Unassessed);
    }
    fn record(n: u8, parent: &str) -> TriageRecord {
        TriageRecord {
            id: format!("00000000-0000-0000-0000-{n:012}"),
            casualty_id: "00000000-0000-0000-0000-000000000001".into(),
            parent: parent.into(),
            actor: "a".repeat(64),
            wire: "T1|ADULT|N|Y|U|N|Y|Y|N|Y|1|1".into(),
            level: TriageLevel::Yellow,
        }
    }
    #[test]
    fn duplicates_reordering_and_updates_count_once() {
        let r = record(1, "");
        let mut u = record(2, &r.id);
        u.wire = "T1|ADULT|Y|U|U|U|U|U|Y|Y|1|1".into();
        u.level = TriageLevel::Green;
        let c = compute_census(&[u.clone(), r.clone(), r.clone()]).unwrap();
        assert_eq!(c.total_casualties, 1);
        assert_eq!(c.green_minor, 1);
        assert_eq!(c.trapped_count, 1);
        assert_eq!(compute_census(&[r, u]).unwrap().green_minor, 1);
    }
    #[test]
    fn orphan_and_unauthorized_update_cannot_overwrite() {
        let r = record(1, "");
        let mut u = record(2, &r.id);
        assert_eq!(compute_census(&[u.clone()]).unwrap().total_casualties, 0);
        u.actor = "b".repeat(64);
        let c = compute_census(&[r, u]).unwrap();
        assert_eq!(c.yellow_delayed, 1);
        assert_eq!(c.pending_or_rejected, 1);
    }
    #[test]
    fn fork_is_explicit_not_last_clock_wins() {
        let r = record(1, "");
        let a = record(2, &r.id);
        let b = record(3, &r.id);
        let c = compute_census(&[b, a, r]).unwrap();
        assert_eq!(c.total_casualties, 1);
        assert_eq!(c.unassessed, 1);
        assert_eq!(c.conflicts, 1);
    }
    #[test]
    fn payload_and_budget_fail_closed() {
        assert!(Tag::parse("T1|ADULT|N|Y|U|N|Y|Y|N|Y|100|1").is_err());
        assert!(compute_census(&vec![record(1, ""); 513]).is_err());
        let mut r = record(1, "");
        r.level = TriageLevel::Black;
        assert_eq!(compute_census(&[r]).unwrap().total_casualties, 0);
    }
}
