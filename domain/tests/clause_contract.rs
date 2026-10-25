use emergency_network_domain::claims::{interpret_claim_text,NegationStatus};
#[test] fn owner_unpunctuated_flood_sentence_separates_medical_negation(){
 let raw="ground floor is flooded with water no medical assistance needed";
 let p=interpret_claim_text(raw);
 assert_eq!(p.clauses.len(),2,"{p:?}");
 assert_eq!(p.clauses[0].text,"ground floor is flooded with water");
 assert_eq!(p.clauses[1].text,"no medical assistance needed");
 assert!(p.clauses[0].claims.iter().any(|c|c.tag=="FLOOD_WATER" && c.negation_status==NegationStatus::Affirmed && c.role==emergency_network_domain::claims::ClaimRole::Observation));
 assert!(p.clauses[1].claims.iter().any(|c|c.tag=="MEDICAL_ASSISTANCE" && c.negation_status==NegationStatus::Negated));
 assert!(!p.extracted_claims.iter().any(|c|c.tag=="BOAT_TRANSPORT"));
}
#[test] fn implicit_clauses_work_in_supported_languages_without_swallowing_negation(){
 for raw in ["ground floor is flooded medical assistance is not needed","ground floor par paani bhar gaya hai medical assistance nahi chahiye","भूतल पर पानी भर गया है चिकित्सा सहायता नहीं चाहिए"] {
  let p=interpret_claim_text(raw);assert_eq!(p.clauses.len(),2,"{p:?}");
  assert!(p.clauses[0].claims.iter().any(|c|c.tag=="FLOOD_WATER" && c.negation_status==NegationStatus::Affirmed),"{p:?}");
  assert!(p.clauses[1].claims.iter().any(|c|c.tag=="MEDICAL_ASSISTANCE" && c.negation_status==NegationStatus::Negated),"{p:?}");
  let chars:Vec<char>=raw.chars().collect();for c in &p.clauses{assert_eq!(c.text,chars[c.char_span[0]..c.char_span[1]].iter().collect::<String>());}
 }
}
#[test] fn no_object_does_not_create_an_affirmative_offer(){
 for raw in ["I have no boat","we have no medical assistance","no medical assistance needed"] {let p=interpret_claim_text(raw);assert_eq!(p.clauses.len(),1,"{p:?}");assert!(p.extracted_claims.iter().all(|c|c.negation_status==NegationStatus::Negated),"{p:?}");}
}
#[test] fn owner_hinglish_example_preserves_three_distinct_meanings(){
    let text="paani ki tanki bhar gayi hai mujhe boat chahiye and medical assistance nhi chahiye";
    let result=interpret_claim_text(text);
    assert!(result.extracted_claims.iter().any(|c|c.tag=="BOAT_TRANSPORT" && c.negation_status==NegationStatus::Affirmed));
    assert!(result.extracted_claims.iter().any(|c|c.tag=="MEDICAL_ASSISTANCE" && c.negation_status==NegationStatus::Negated));
    assert!(result.extracted_claims.iter().any(|c|c.tag=="WATER_STORAGE"));
    assert!(!result.extracted_claims.iter().any(|c|c.tag=="FLOOD_WATER"));
    assert_eq!(result.clauses.len(),3,"{result:?}");
    let output=std::path::Path::new(env!("CARGO_MANIFEST_DIR")).parent().unwrap().join("docs/qa/owner-clause-analysis.json");
    std::fs::write(output,serde_json::to_string_pretty(&result).unwrap()+"\n").unwrap();
}
#[test] fn hindi_and_english_negation_stay_with_their_own_clause(){
 for text in ["पानी की टंकी भर गई है। मुझे नाव चाहिए और चिकित्सा सहायता नहीं चाहिए", "The tank is full. I need a boat and medical assistance is not needed"] {
  let p=interpret_claim_text(text);
  assert!(p.extracted_claims.iter().any(|c|c.tag=="BOAT_TRANSPORT" && c.negation_status==NegationStatus::Affirmed),"{p:?}");
  assert!(p.extracted_claims.iter().any(|c|c.tag=="MEDICAL_ASSISTANCE" && c.negation_status==NegationStatus::Negated),"{p:?}");
 }
}
#[test] fn unknown_clauses_are_preserved_with_exact_unicode_spans(){
 let raw="यह नया उपकरण है। unfamiliar mechanism here and boat nahi hai";
 let p=interpret_claim_text(raw);let chars:Vec<char>=raw.chars().collect();
 assert!(p.clauses.iter().any(|c|c.text=="unfamiliar mechanism here" && c.needs_clarification));
 for c in &p.clauses {assert_eq!(c.text,chars[c.char_span[0]..c.char_span[1]].iter().collect::<String>());}
 assert!(p.requires_human_confirmation);
}
