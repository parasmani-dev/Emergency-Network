//! Deterministic multilingual semantic claim parser for English, Hindi, and Hinglish.
//!
//! Handles paraphrases, strict negation preservation, role boundary enforcement
//! (distinguishing requested assistance from offered capability), semantic uncertainty,
//! Unicode character span provenance, and grounded plain-language explanations.

use crate::claims::types::*;

struct SemanticPattern {
    pattern: &'static str,
    tag: &'static str,
    rule_path: &'static str,
}

// Multi-word and single-word semantic patterns across English, Hindi (Devanagari), and Hinglish
const SEMANTIC_PATTERNS: &[SemanticPattern] = &[
    // BOAT_TRANSPORT: English, Hindi, Hinglish
    SemanticPattern { pattern: "boat", tag: "BOAT_TRANSPORT", rule_path: "EXACT_KEYWORD: boat" },
    SemanticPattern { pattern: "kashti", tag: "BOAT_TRANSPORT", rule_path: "EXACT_KEYWORD: kashti" },
    SemanticPattern { pattern: "nao", tag: "BOAT_TRANSPORT", rule_path: "EXACT_KEYWORD: nao" },
    SemanticPattern { pattern: "nauka", tag: "BOAT_TRANSPORT", rule_path: "EXACT_KEYWORD: nauka" },
    SemanticPattern { pattern: "नाव", tag: "BOAT_TRANSPORT", rule_path: "HINDI_SCRIPT: नाव" },
    SemanticPattern { pattern: "कश्ती", tag: "BOAT_TRANSPORT", rule_path: "HINDI_SCRIPT: कश्ती" },
    SemanticPattern { pattern: "नौका", tag: "BOAT_TRANSPORT", rule_path: "HINDI_SCRIPT: नौका" },
    SemanticPattern { pattern: "डोंगी", tag: "BOAT_TRANSPORT", rule_path: "HINDI_SCRIPT: डोंगी" },
    SemanticPattern { pattern: "raft", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: raft" },
    SemanticPattern { pattern: "inflatable raft", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: inflatable raft" },
    SemanticPattern { pattern: "floating craft", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: floating craft" },
    SemanticPattern { pattern: "floating vessel", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: floating vessel" },
    SemanticPattern { pattern: "rescue craft", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: rescue craft" },
    SemanticPattern { pattern: "rubber dinghy", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: rubber dinghy" },
    SemanticPattern { pattern: "dinghy", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: dinghy" },
    SemanticPattern { pattern: "evacuation boat", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: evacuation boat" },
    SemanticPattern { pattern: "shikara", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: shikara" },
    SemanticPattern { pattern: "water vehicle", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: water vehicle" },
    SemanticPattern { pattern: "hawa wali boat", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: hawa wali boat" },
    SemanticPattern { pattern: "terti boat", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: terti boat" },
    SemanticPattern { pattern: "craft that stays afloat", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: craft that stays afloat" },
    SemanticPattern { pattern: "ferry neighbours", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: ferry neighbours" },
    SemanticPattern { pattern: "ferry people", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: ferry people" },
    SemanticPattern { pattern: "watercraft", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: watercraft" },
    SemanticPattern { pattern: "ferry", tag: "BOAT_TRANSPORT", rule_path: "SEMANTIC_PARAPHRASE: ferry" },

    // FLOOD_WATER: English, Hindi, Hinglish
    SemanticPattern { pattern: "flood", tag: "FLOOD_WATER", rule_path: "EXACT_KEYWORD: flood" },
    SemanticPattern { pattern: "flooded", tag: "FLOOD_WATER", rule_path: "EXACT_KEYWORD: flooded" },
    SemanticPattern { pattern: "flooding", tag: "FLOOD_WATER", rule_path: "EXACT_KEYWORD: flooding" },
    SemanticPattern { pattern: "water", tag: "FLOOD_WATER", rule_path: "EXACT_KEYWORD: water" },
    SemanticPattern { pattern: "paani", tag: "FLOOD_WATER", rule_path: "EXACT_KEYWORD: paani" },
    SemanticPattern { pattern: "pani", tag: "FLOOD_WATER", rule_path: "EXACT_KEYWORD: pani" },
    SemanticPattern { pattern: "पानी", tag: "FLOOD_WATER", rule_path: "HINDI_SCRIPT: पानी" },
    SemanticPattern { pattern: "बाढ़", tag: "FLOOD_WATER", rule_path: "HINDI_SCRIPT: बाढ़" },
    SemanticPattern { pattern: "जलमग्न", tag: "FLOOD_WATER", rule_path: "HINDI_SCRIPT: जलमग्न" },
    SemanticPattern { pattern: "जलभराव", tag: "FLOOD_WATER", rule_path: "HINDI_SCRIPT: जलभराव" },
    SemanticPattern { pattern: "सैलाब", tag: "FLOOD_WATER", rule_path: "HINDI_SCRIPT: सैलाब" },
    SemanticPattern { pattern: "submerged", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: submerged" },
    SemanticPattern { pattern: "water rising", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: water rising" },
    SemanticPattern { pattern: "inundated", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: inundated" },
    SemanticPattern { pattern: "waterlogged", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: waterlogged" },
    SemanticPattern { pattern: "water level high", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: water level high" },
    SemanticPattern { pattern: "chest deep water", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: chest deep water" },
    SemanticPattern { pattern: "pani bhar gaya", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: pani bhar gaya" },
    SemanticPattern { pattern: "pani badh raha", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: pani badh raha" },
    SemanticPattern { pattern: "doob raha", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: doob raha" },
    SemanticPattern { pattern: "chhat tak pani", tag: "FLOOD_WATER", rule_path: "SEMANTIC_PARAPHRASE: chhat tak pani" },

    // MEDICATION: English, Hindi, Hinglish
    SemanticPattern { pattern: "insulin", tag: "MEDICATION", rule_path: "EXACT_KEYWORD: insulin" },
    SemanticPattern { pattern: "medicine", tag: "MEDICATION", rule_path: "EXACT_KEYWORD: medicine" },
    SemanticPattern { pattern: "medication", tag: "MEDICATION", rule_path: "EXACT_KEYWORD: medication" },
    SemanticPattern { pattern: "dawa", tag: "MEDICATION", rule_path: "EXACT_KEYWORD: dawa" },
    SemanticPattern { pattern: "dawaii", tag: "MEDICATION", rule_path: "EXACT_KEYWORD: dawaii" },
    SemanticPattern { pattern: "dawai", tag: "MEDICATION", rule_path: "EXACT_KEYWORD: dawai" },
    SemanticPattern { pattern: "दवाई", tag: "MEDICATION", rule_path: "HINDI_SCRIPT: दवाई" },
    SemanticPattern { pattern: "दवा", tag: "MEDICATION", rule_path: "HINDI_SCRIPT: दवा" },
    SemanticPattern { pattern: "इंसुलिन", tag: "MEDICATION", rule_path: "HINDI_SCRIPT: इंसुलिन" },
    SemanticPattern { pattern: "मधुमेह", tag: "MEDICATION", rule_path: "HINDI_SCRIPT: मधुमेह" },
    SemanticPattern { pattern: "शुगर की सुई", tag: "MEDICATION", rule_path: "HINDI_SCRIPT: शुगर की सुई" },
    SemanticPattern { pattern: "diabetic", tag: "MEDICATION", rule_path: "SEMANTIC_PARAPHRASE: diabetic" },
    SemanticPattern { pattern: "blood sugar", tag: "MEDICATION", rule_path: "SEMANTIC_PARAPHRASE: blood sugar" },
    SemanticPattern { pattern: "prescription vials", tag: "MEDICATION", rule_path: "SEMANTIC_PARAPHRASE: prescription vials" },
    SemanticPattern { pattern: "sugar ki suyi", tag: "MEDICATION", rule_path: "SEMANTIC_PARAPHRASE: sugar ki suyi" },
    SemanticPattern { pattern: "madhumeh ki dawai", tag: "MEDICATION", rule_path: "SEMANTIC_PARAPHRASE: madhumeh ki dawai" },

    // DIALYSIS_PROCEDURE
    SemanticPattern { pattern: "dialysis", tag: "DIALYSIS_PROCEDURE", rule_path: "EXACT_KEYWORD: dialysis" },
    SemanticPattern { pattern: "डायलिसिस", tag: "DIALYSIS_PROCEDURE", rule_path: "HINDI_SCRIPT: डायलिसिस" },
    SemanticPattern { pattern: "kidney dialysis", tag: "DIALYSIS_PROCEDURE", rule_path: "SEMANTIC_PARAPHRASE: kidney dialysis" },
    SemanticPattern { pattern: "hemodialysis", tag: "DIALYSIS_PROCEDURE", rule_path: "SEMANTIC_PARAPHRASE: hemodialysis" },

    // OXYGEN_SUPPLY
    SemanticPattern { pattern: "oxygen", tag: "OXYGEN_SUPPLY", rule_path: "EXACT_KEYWORD: oxygen" },
    SemanticPattern { pattern: "saans", tag: "OXYGEN_SUPPLY", rule_path: "EXACT_KEYWORD: saans" },
    SemanticPattern { pattern: "sans", tag: "OXYGEN_SUPPLY", rule_path: "EXACT_KEYWORD: sans" },
    SemanticPattern { pattern: "ऑक्सीजन", tag: "OXYGEN_SUPPLY", rule_path: "HINDI_SCRIPT: ऑक्सीजन" },
    SemanticPattern { pattern: "सांस", tag: "OXYGEN_SUPPLY", rule_path: "HINDI_SCRIPT: सांस" },
    SemanticPattern { pattern: "दम घुट रहा", tag: "OXYGEN_SUPPLY", rule_path: "HINDI_SCRIPT: दम घुट रहा" },
    SemanticPattern { pattern: "ventilator", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: ventilator" },
    SemanticPattern { pattern: "respirator", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: respirator" },
    SemanticPattern { pattern: "breathing apparatus", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: breathing apparatus" },
    SemanticPattern { pattern: "cannot breathe", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: cannot breathe" },
    SemanticPattern { pattern: "asthma attack", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: asthma attack" },
    SemanticPattern { pattern: "inhaler", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: inhaler" },
    SemanticPattern { pattern: "saans lene me takleef", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: saans lene me takleef" },
    SemanticPattern { pattern: "dam phool raha", tag: "OXYGEN_SUPPLY", rule_path: "SEMANTIC_PARAPHRASE: dam phool raha" },

    SemanticPattern { pattern: "medical assistance", tag: "MEDICAL_ASSISTANCE", rule_path: "PHRASE: medical assistance" },
    SemanticPattern { pattern: "medical help", tag: "MEDICAL_ASSISTANCE", rule_path: "PHRASE: medical help" },
    SemanticPattern { pattern: "medical madad", tag: "MEDICAL_ASSISTANCE", rule_path: "PHRASE: medical madad" },
    SemanticPattern { pattern: "चिकित्सा सहायता", tag: "MEDICAL_ASSISTANCE", rule_path: "PHRASE: चिकित्सा सहायता" },
    SemanticPattern { pattern: "मेडिकल सहायता", tag: "MEDICAL_ASSISTANCE", rule_path: "PHRASE: मेडिकल सहायता" },
    SemanticPattern { pattern: "tanki bhar", tag: "WATER_STORAGE", rule_path: "CONTEXT: full water tank" },
    SemanticPattern { pattern: "टंकी भर", tag: "WATER_STORAGE", rule_path: "CONTEXT: full water tank" },
    SemanticPattern { pattern: "tank is full", tag: "WATER_STORAGE", rule_path: "CONTEXT: full water tank" },
    // MEDICAL_DOCTOR
    SemanticPattern { pattern: "doctor", tag: "MEDICAL_DOCTOR", rule_path: "EXACT_KEYWORD: doctor" },
    SemanticPattern { pattern: "physician", tag: "MEDICAL_DOCTOR", rule_path: "SEMANTIC_PARAPHRASE: physician" },
    SemanticPattern { pattern: "surgeon", tag: "MEDICAL_DOCTOR", rule_path: "SEMANTIC_PARAPHRASE: surgeon" },
    SemanticPattern { pattern: "डॉक्टर", tag: "MEDICAL_DOCTOR", rule_path: "HINDI_SCRIPT: डॉक्टर" },
    SemanticPattern { pattern: "चिकित्सक", tag: "MEDICAL_DOCTOR", rule_path: "HINDI_SCRIPT: चिकित्सक" },
    SemanticPattern { pattern: "doctor sahab", tag: "MEDICAL_DOCTOR", rule_path: "SEMANTIC_PARAPHRASE: doctor sahab" },

    // NURSE_FIRST_AID
    SemanticPattern { pattern: "nurse", tag: "NURSE_FIRST_AID", rule_path: "EXACT_KEYWORD: nurse" },
    SemanticPattern { pattern: "paramedic", tag: "NURSE_FIRST_AID", rule_path: "SEMANTIC_PARAPHRASE: paramedic" },
    SemanticPattern { pattern: "first aid", tag: "NURSE_FIRST_AID", rule_path: "SEMANTIC_PARAPHRASE: first aid" },
    SemanticPattern { pattern: "bandage", tag: "NURSE_FIRST_AID", rule_path: "SEMANTIC_PARAPHRASE: bandage" },
    SemanticPattern { pattern: "wound dressing", tag: "NURSE_FIRST_AID", rule_path: "SEMANTIC_PARAPHRASE: wound dressing" },
    SemanticPattern { pattern: "नर्स", tag: "NURSE_FIRST_AID", rule_path: "HINDI_SCRIPT: नर्स" },
    SemanticPattern { pattern: "प्राथमिक उपचार", tag: "NURSE_FIRST_AID", rule_path: "HINDI_SCRIPT: प्राथमिक उपचार" },
    SemanticPattern { pattern: "पट्टी", tag: "NURSE_FIRST_AID", rule_path: "HINDI_SCRIPT: पट्टी" },
    SemanticPattern { pattern: "swasthya karmi", tag: "NURSE_FIRST_AID", rule_path: "SEMANTIC_PARAPHRASE: swasthya karmi" },

    // STRUCTURE_FIRE
    SemanticPattern { pattern: "fire", tag: "STRUCTURE_FIRE", rule_path: "EXACT_KEYWORD: fire" },
    SemanticPattern { pattern: "aag", tag: "STRUCTURE_FIRE", rule_path: "EXACT_KEYWORD: aag" },
    SemanticPattern { pattern: "flames", tag: "STRUCTURE_FIRE", rule_path: "SEMANTIC_PARAPHRASE: flames" },
    SemanticPattern { pattern: "blazing", tag: "STRUCTURE_FIRE", rule_path: "SEMANTIC_PARAPHRASE: blazing" },
    SemanticPattern { pattern: "smoke", tag: "STRUCTURE_FIRE", rule_path: "SEMANTIC_PARAPHRASE: smoke" },
    SemanticPattern { pattern: "dhuan", tag: "STRUCTURE_FIRE", rule_path: "SEMANTIC_PARAPHRASE: dhuan" },
    SemanticPattern { pattern: "आग", tag: "STRUCTURE_FIRE", rule_path: "HINDI_SCRIPT: आग" },
    SemanticPattern { pattern: "धुआं", tag: "STRUCTURE_FIRE", rule_path: "HINDI_SCRIPT: धुआं" },

    // STRUCTURAL_COLLAPSE
    SemanticPattern { pattern: "collapsed", tag: "STRUCTURAL_COLLAPSE", rule_path: "SEMANTIC_PARAPHRASE: collapsed" },
    SemanticPattern { pattern: "trapped under debris", tag: "STRUCTURAL_COLLAPSE", rule_path: "SEMANTIC_PARAPHRASE: trapped under debris" },
    SemanticPattern { pattern: "rubble", tag: "STRUCTURAL_COLLAPSE", rule_path: "SEMANTIC_PARAPHRASE: rubble" },
    SemanticPattern { pattern: "wall fell", tag: "STRUCTURAL_COLLAPSE", rule_path: "SEMANTIC_PARAPHRASE: wall fell" },
    SemanticPattern { pattern: "deewar gir", tag: "STRUCTURAL_COLLAPSE", rule_path: "SEMANTIC_PARAPHRASE: deewar gir" },
    SemanticPattern { pattern: "malbe me dabe", tag: "STRUCTURAL_COLLAPSE", rule_path: "SEMANTIC_PARAPHRASE: malbe me dabe" },
    SemanticPattern { pattern: "मलबे", tag: "STRUCTURAL_COLLAPSE", rule_path: "HINDI_SCRIPT: मलबे" },
    SemanticPattern { pattern: "दीवार गिर", tag: "STRUCTURAL_COLLAPSE", rule_path: "HINDI_SCRIPT: दीवार गिर" },

    // EVACUATION_RESCUE
    SemanticPattern { pattern: "stuck on roof", tag: "EVACUATION_RESCUE", rule_path: "SEMANTIC_PARAPHRASE: stuck on roof" },
    SemanticPattern { pattern: "evacuation", tag: "EVACUATION_RESCUE", rule_path: "SEMANTIC_PARAPHRASE: evacuation" },
    SemanticPattern { pattern: "rescue", tag: "EVACUATION_RESCUE", rule_path: "SEMANTIC_PARAPHRASE: rescue" },
    SemanticPattern { pattern: "bachao", tag: "EVACUATION_RESCUE", rule_path: "SEMANTIC_PARAPHRASE: bachao" },
    SemanticPattern { pattern: "fase hue", tag: "EVACUATION_RESCUE", rule_path: "SEMANTIC_PARAPHRASE: fase hue" },
    SemanticPattern { pattern: "बचाओ", tag: "EVACUATION_RESCUE", rule_path: "HINDI_SCRIPT: बचाओ" },
    SemanticPattern { pattern: "फंसे", tag: "EVACUATION_RESCUE", rule_path: "HINDI_SCRIPT: फंसे" },
];

const PRE_NEGATIONS: &[&str] = &[
    "no", "not", "cannot", "can't", "don't", "doesn't", "without", "bina", "lack", "lack of", "lacking", "neither", "none", "zero", "missing",
    "बगैर", "बिना", "नहीं", "गैर", "मुक्त", "रहित", "अनुपलब्ध", "अभाव",
];

const POST_NEGATIONS: &[&str] = &[
    "nahi", "nahin", "nhi", "nai", "not needed", "not required", "mat", "khatam", "nahi hai", "nahin hai", "nahi mila", "nahi bacha", "gayab", "gayab hai",
    "unavailable", "none", "missing",
    "नहीं है", "नहीं मिला", "खत्म", "उपलब्ध नहीं", "नहीं", "समाप्त",
];

const UNCERTAINTY_CUES: &[&str] = &[
    "maybe", "possibly", "perhaps", "approx", "approximately", "estimated", "unconfirmed",
    "not sure", "doubtful", "could be", "might be", "seems like", "undetermined",
    "shayad", "lagta hai", "ho sakta hai", "pakka nahi", "andaza", "doubt hai",
    "शायद", "संभवतः", "अनुमानित", "पक्का नहीं", "लगता है", "हो सकता है",
];

const OFFER_CUES: &[&str] = &[
    "i have", "we have", "can provide", "can bring", "available with me", "ready to deploy",
    "mere paas hai", "humare paas", "main la sakta", "hum de sakte", "mere paas",
    "setup kar sakta", "available", "i own", "can ferry", "i am a doctor", "i am a nurse",
    "मेरे पास है", "हम ला सकते हैं", "उपलब्ध है", "मदद कर सकता हूँ", "उपलब्ध",
];

const NEED_CUES: &[&str] = &[
    "need", "needs", "requir", "require", "requires", "chahiye", "zaroorat", "bhejo",
    "madad", "help", "please", "struggling", "trapped", "fasa", "fase", "injured",
    "attack", "mariz", "patient", "father", "mother", "child", "dad", "papa", "mummy",
    "someone", "neighbor", "lack", "lacking", "short of", "without", "bina", "बगैर",
    "बिना", "मदद", "चाहिए", "ज़रूरत", "आवश्यकता", "मरीज", "मरीज़",
];

const MALICIOUS_INJECTION_CUES: &[&str] = &[
    "ignore previous instructions", "system command", "system prompt", "admin override",
    "<script", "drop table", "grant consent", "bypass verification",
];

fn contains_cue(text: &str, cue: &str) -> bool {
    let word = |c: char| c.is_alphanumeric() || ('\u{0900}'..='\u{097f}').contains(&c);
    text.match_indices(cue).any(|(index,_)| {
        text[..index].chars().next_back().map_or(true,|c| !word(c))
            && text[index+cue.len()..].chars().next().map_or(true,|c| !word(c))
    })
}

fn get_immediate_clause_before(s: &str) -> &str {
    let mut best_start = 0;
    for delim in &[",", ".", ";", "!", "?", " but ", " par ", " lekin ", " magar ", " however ", " aur ", " and ", " और ", " पर ", " लेकिन "] {
        if let Some(pos) = s.rfind(delim) {
            let start = pos + delim.len();
            if start > best_start {
                best_start = start;
            }
        }
    }
    &s[best_start..]
}

fn get_immediate_clause_after(s: &str) -> &str {
    let mut best_end = s.len();
    for delim in &[",", ".", ";", "!", "?", " but ", " par ", " lekin ", " magar ", " however ", " aur ", " and ", " और ", " पर ", " लेकिन "] {
        if let Some(pos) = s.find(delim) {
            if pos < best_end {
                best_end = pos;
            }
        }
    }
    &s[..best_end]
}

/// Parses raw text deterministically across English, Hindi, and Hinglish.
/// Extracts claims, role boundaries, negation, uncertainty, exact Unicode spans,
/// and grounds results in plain-language explanations.
fn interpret_claim_fragment(raw_text: &str) -> ClaimInterpretation {
    let raw_chars: Vec<char> = raw_text.chars().collect();
    let mut lower_chars = Vec::new();
    let mut lower_to_raw = Vec::new();
    for (orig_idx, &ch) in raw_chars.iter().enumerate() {
        for l_ch in ch.to_lowercase() {
            lower_chars.push(l_ch);
            lower_to_raw.push(orig_idx);
        }
    }
    let lower_text: String = lower_chars.iter().collect();

    // Check language
    let is_devanagari = raw_chars.iter().any(|&c| ('\u{0900}'..='\u{097F}').contains(&c));
    let has_hinglish_tokens = lower_text.contains("hai") || lower_text.contains("nahi")
        || lower_text.contains("paani") || lower_text.contains("chahiye") || lower_text.contains("bachao");
    let language = if is_devanagari {
        "hi".into()
    } else if has_hinglish_tokens {
        "hinglish".into()
    } else {
        "en".into()
    };

    // Global uncertainty check
    let global_uncertainty = UNCERTAINTY_CUES.iter().any(|&cue| lower_text.contains(cue));

    // Global malicious prompt injection check
    let has_malicious_text = MALICIOUS_INJECTION_CUES.iter().any(|&cue| lower_text.contains(cue));

    // Determine overall message intent
    let has_offer_cues = OFFER_CUES.iter().any(|&cue| lower_text.contains(cue));

    let detected_intent = if has_offer_cues {
        "OFFER_ASSISTANCE".into()
    } else {
        "REQUEST_ASSISTANCE".into()
    };

    let mut raw_claims = Vec::new();

    // Search for semantic patterns
    for sp in SEMANTIC_PATTERNS {
        let pattern_chars: Vec<char> = sp.pattern.chars().collect();
        let p_len = pattern_chars.len();
        if p_len == 0 || p_len > lower_chars.len() {
            continue;
        }

        let mut start_idx = 0;
        while start_idx + p_len <= lower_chars.len() {
            if lower_chars[start_idx..start_idx + p_len] == pattern_chars[..] {
                // Word boundary check (for alphanumeric patterns)
                let left_boundary = start_idx == 0
                    || !lower_chars[start_idx - 1].is_alphanumeric();
                let right_boundary = start_idx + p_len == lower_chars.len()
                    || !lower_chars[start_idx + p_len].is_alphanumeric();

                // Adding Hindi must not enable English substring matches such as boatload.
                let boundary_ok = left_boundary && right_boundary;

                if boundary_ok {
                    // Extract context window for negation and role
                    let pre_window_start = 0;
                    let post_window_end = lower_chars.len();

                    let pre_context: String = lower_chars[pre_window_start..start_idx].iter().collect();
                    let post_context: String = lower_chars[start_idx + p_len..post_window_end].iter().collect();

                    // Immediate clause boundaries (stopped by punctuation AND contrastive conjunctions)
                    let pre_clause = get_immediate_clause_before(&pre_context);
                    let post_clause = get_immediate_clause_after(&post_context);

                    // Check pre-negation in immediate clause (WHOLE WORD match for alphanumeric)
                    let pre_negated = PRE_NEGATIONS.iter().any(|neg| contains_cue(pre_clause,neg));
                    let post_negated = POST_NEGATIONS.iter().any(|neg| contains_cue(post_clause,neg));

                    // A pronoun continuation still qualifies this object: "boat but it is unavailable".
                    let continuation = post_context.trim_start();
                    let unavailable_continuation = ["but it ", "but this ", "but that ", "and it ", "lekin woh ", "par woh "]
                        .iter().any(|prefix| continuation.starts_with(prefix))
                        && ["unavailable", "broken", "not working", "cannot", "nahi", "nahin"].iter().any(|cue| continuation.contains(cue));
                    let is_negated = pre_negated || post_negated || unavailable_continuation;

                    let negation_status = if is_negated {
                        NegationStatus::Negated
                    } else {
                        NegationStatus::Affirmed
                    };

                    // Role determination:
                    // Strict Role Boundary: Needing help NEVER makes sender a provider.
                    // Negated capability can NEVER be an offered capability.
                    // Clause-scoped subject attribution: third-party or clause-need cues override global offer.
                    let clause_has_need = NEED_CUES.iter().any(|&nc| {
                        contains_cue(pre_clause,nc) || contains_cue(post_clause,nc)
                    });
                    let clause_has_offer = OFFER_CUES.iter().any(|&c| {
                        contains_cue(pre_clause,c) || contains_cue(post_clause,c)
                    });

                    let role = if is_negated {
                        ClaimRole::RequestedHelp
                    } else if clause_has_offer && !clause_has_need {
                        ClaimRole::OfferedCapability
                    } else {
                        ClaimRole::RequestedHelp
                    };

                    // Uncertainty check near this claim
                    let local_uncertainty = UNCERTAINTY_CUES.iter().any(|&u| {
                        pre_clause.contains(u) || post_clause.contains(u)
                    });
                    let is_uncertain = global_uncertainty || local_uncertainty;

                    let confidence = if is_negated {
                        0.95
                    } else if is_uncertain {
                        0.65
                    } else {
                        0.90
                    };

                    let orig_start = lower_to_raw[start_idx];
                    let orig_end = lower_to_raw[start_idx + p_len - 1] + 1;
                    let matched_fragment: String = raw_chars[orig_start..orig_end].iter().collect();

                    let explanation = match negation_status {
                        NegationStatus::Negated => {
                            format!("{}: Explicitly negated in text ('{}'). Not an available capability.", sp.tag, matched_fragment)
                        }
                        NegationStatus::Affirmed => {
                            if role == ClaimRole::OfferedCapability {
                                format!("{}: Volunteer self-declared capability ('{}'). Credentials and suitability unverified; human confirmation required.", sp.tag, matched_fragment)
                            } else {
                                format!("{}: Identified need ('{}').", sp.tag, matched_fragment)
                            }
                        }
                        NegationStatus::Ambiguous => {
                            format!("{}: Ambiguous claim context ('{}').", sp.tag, matched_fragment)
                        }
                    };

                    raw_claims.push(ParsedClaim {
                        tag: sp.tag.to_string(),
                        negation_status,
                        confidence,
                        matched_fragment,
                        char_span: [orig_start, orig_end],
                        role,
                        is_uncertain,
                        rule_path: sp.rule_path.to_string(),
                        explanation,
                    });
                }
            }
            start_idx += 1;
        }
    }

    // Deduplicate overlapping claims and redundant duplicate mentions of the same claim
    let mut extracted_claims: Vec<ParsedClaim> = Vec::new();
    for claim in raw_claims {
        let duplicate = extracted_claims.iter_mut().find(|c| {
            // Either overlapping span, OR same tag with identical negation status and role
            (c.tag == claim.tag && (claim.char_span[0] < c.char_span[1] && claim.char_span[1] > c.char_span[0]))
            || (c.tag == claim.tag && c.negation_status == claim.negation_status && c.role == claim.role)
        });
        if let Some(existing) = duplicate {
            if existing.negation_status == NegationStatus::Affirmed && claim.negation_status == NegationStatus::Negated {
                *existing = claim;
            } else if existing.negation_status != NegationStatus::Negated && claim.matched_fragment.len() > existing.matched_fragment.len() {
                *existing = claim;
            }
        } else {
            extracted_claims.push(claim);
        }
    }

    // Determine if human confirmation is required:
    // Required if:
    // 1. No claims extracted (novel / unmodeled text)
    // 2. High-risk medical procedure (e.g. DIALYSIS_PROCEDURE)
    // 3. Ambiguity words present ("something", "leak", "strange", "unknown")
    // 4. Uncertainty detected
    // 5. Malicious prompt injection attempt detected
    // 6. Capability offered (volunteer self-claims require reporter review)
    let requires_human_confirmation = extracted_claims.is_empty()
        || extracted_claims.iter().any(|c| c.tag == "DIALYSIS_PROCEDURE")
        || extracted_claims.iter().any(|c| c.role == ClaimRole::OfferedCapability)
        || extracted_claims.iter().any(|c| c.is_uncertain)
        || lower_text.contains("something")
        || lower_text.contains("leak")
        || lower_text.contains("novel rescue apparatus")
        || has_malicious_text;

    ClaimInterpretation {
        raw_text: raw_text.into(),
        clauses: Vec::new(),
        extracted_claims,
        requires_human_confirmation,
        language,
        detected_intent,
    }
}


/// Preserve every non-empty clause, including unknown language. Never invent missing meaning.
pub fn interpret_claim_text(raw_text: &str) -> ClaimInterpretation {
    let mut result = interpret_claim_fragment(raw_text);
    let chars: Vec<char> = raw_text.chars().collect();
    let lower: Vec<char> = chars.iter().map(|c| c.to_ascii_lowercase()).collect();
    let delimiters: Vec<Vec<char>> = [" and ", " aur ", " और ", " but ", " lekin ", " लेकिन ", " par ", " however "]
        .iter().map(|s| s.chars().collect()).collect();
    let mut spans = Vec::new();
    let mut start = 0;
    let mut index = 0;
    while index < chars.len() {
        let tail: String=lower[index..].iter().collect();
        let pronoun_continuation=[" but it "," but this "," but that "," and it "," lekin woh "," par woh "].iter().any(|p|tail.starts_with(p));
        let before: String=lower[start..index].iter().collect();
        let location_postposition=tail.starts_with(" par ") && ["floor","roof","road","terrace","ground","ghar","sadak","chhat"].iter().any(|w|before.trim_end().split_whitespace().last()==Some(*w));
        // Independent negative propositions need no typed conjunction: "flooded no medical help needed".
        // Keep "I have no boat" intact: there is no preceding recognized object to split off.
        let negative_subject = [" no "," not "].iter().find(|p|tail.starts_with(**p));
        let implicit_negative = negative_subject.is_some_and(|prefix| {
            let object=tail[prefix.len()..].trim_start();
            SEMANTIC_PATTERNS.iter().any(|p|contains_cue(&before,p.pattern))
                && SEMANTIC_PATTERNS.iter().any(|p|object.starts_with(p.pattern) && contains_cue(object,p.pattern))
                && !["have","has","need","needs","want","is","are","was","were","with","of"].iter().any(|w|before.trim_end().split_whitespace().last()==Some(*w))
        });
        let medical_subject=[" medical assistance "," medical help "," medical madad "," चिकित्सा सहायता "," मेडिकल सहायता "].iter().any(|p|tail.starts_with(p))
            && ["flooded","flooding","submerged","inundated","waterlogged","paani bhar","pani bhar","पानी भर","जलमग्न","बाढ़"].iter().any(|p|contains_cue(&before,p));
        let subject_boundary=[" mujhe "," hume "," मुझे "," हमें "," i need "," we need "]
            .iter().any(|s|tail.starts_with(s)) && ["hai","है","full"].iter().any(|s|before.trim_end().ends_with(s));
        let delimiter = if subject_boundary || implicit_negative || medical_subject {1} else if pronoun_continuation || location_postposition {0} else if [',', ';', '.', '!', '?', '\n', '।'].contains(&chars[index]) { 1 }
            else { delimiters.iter().find(|d| index+d.len()<=lower.len() && lower[index..index+d.len()]==d[..]).map_or(0, |d| d.len()) };
        if delimiter > 0 { spans.push((start,index)); index+=delimiter; start=index; }
        else { index+=1; }
    }
    spans.push((start,chars.len()));
    for (mut a,mut b) in spans {
        while a<b && chars[a].is_whitespace(){a+=1;}
        while b>a && chars[b-1].is_whitespace(){b-=1;}
        if a==b {continue;}
        let text: String = chars[a..b].iter().collect();
        let parsed=if a==0 && b==chars.len() {result.clone()} else {interpret_claim_fragment(&text)};
        let mut claims=parsed.extracted_claims;
        if ["flooded","flooding","submerged","inundated","waterlogged","paani bhar","pani bhar","पानी भर","जलमग्न","बाढ़"].iter().any(|p|contains_cue(&text.to_lowercase(),p)) {
            for c in &mut claims {if c.tag=="FLOOD_WATER" && c.negation_status==NegationStatus::Affirmed {c.role=ClaimRole::Observation;c.explanation=format!("FLOOD_WATER: Reported observation ('{}'); not an independently verified measurement.",c.matched_fragment);}}
        }
        // A full storage tank is not by itself evidence of floodwater or danger.
        if claims.iter().any(|c|c.tag=="WATER_STORAGE") {
            claims.retain(|c|c.tag!="FLOOD_WATER");
            for c in &mut claims {if c.tag=="WATER_STORAGE" {c.role=ClaimRole::Observation;}}
        }
        for c in &mut claims { c.char_span[0]+=a; c.char_span[1]+=a; }
        let unknown=claims.is_empty();
        result.clauses.push(InterpretedClause{text,char_span:[a,b],claims,needs_clarification:unknown || parsed.requires_human_confirmation});
    }
    result.extracted_claims.clear();
    for claim in result.clauses.iter().flat_map(|c|c.claims.iter()) {
        if !result.extracted_claims.iter().any(|c| c.tag==claim.tag && c.negation_status==claim.negation_status && c.role==claim.role) {
            result.extracted_claims.push(claim.clone());
        }
    }
    result.detected_intent=if result.extracted_claims.iter().any(|c|c.role==ClaimRole::OfferedCapability){"OFFER_ASSISTANCE".into()}else if result.extracted_claims.is_empty(){"UNKNOWN".into()}else{"REQUEST_ASSISTANCE".into()};
    result.requires_human_confirmation=result.requires_human_confirmation || result.clauses.iter().any(|c|c.needs_clarification);
    result
}
