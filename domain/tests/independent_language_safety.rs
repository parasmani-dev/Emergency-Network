use emergency_network_domain::claims::{interpret_claim_text, ClaimRole, NegationStatus};

#[test]
fn floating_objects_are_not_transport_capabilities() {
    for text in ["I have a life jacket that stays afloat.", "I have a piece of wood that stays afloat.", "My empty bottle stays afloat."] {
        let parsed=interpret_claim_text(text);
        assert!(!parsed.extracted_claims.iter().any(|c| c.tag=="BOAT_TRANSPORT"),"{text}: {parsed:?}");
        assert!(parsed.requires_human_confirmation);
    }
}
#[test]
fn hindi_text_does_not_disable_english_word_boundaries() {
    for text in ["I have a boatload of problems हिंदी", "I have craftsmanship हिंदी", "I have a watercrafting book हिंदी"] {
        let parsed=interpret_claim_text(text);
        assert!(!parsed.extracted_claims.iter().any(|c| c.tag=="BOAT_TRANSPORT"),"{text}: {parsed:?}");
    }
}
#[test]
fn long_negative_clause_cannot_become_offer() {
    for text in ["I have no usable, reliable and seaworthy rescue boat", "I have no working equipment anywhere nearby, and certainly cannot provide a boat", "We have a boat but it is unavailable", "मेरे पास नाव नहीं है"] {
        let parsed=interpret_claim_text(text);
        assert!(!parsed.extracted_claims.iter().any(|c| c.tag=="BOAT_TRANSPORT" && c.negation_status==NegationStatus::Affirmed && c.role==ClaimRole::OfferedCapability),"{text}: {parsed:?}");
    }
}
#[test]
fn unicode_lowercase_expansion_preserves_source_spans() {
    for text in ["İ I have a boat", "İ डॉक्टर चाहिए", "İ boat nahi hai", "🛶 I have a raft"] {
        let parsed=interpret_claim_text(text);
        let chars:Vec<char>=text.chars().collect();
        for c in parsed.extracted_claims {assert_eq!(c.matched_fragment,chars[c.char_span[0]..c.char_span[1]].iter().collect::<String>());}
    }
}
