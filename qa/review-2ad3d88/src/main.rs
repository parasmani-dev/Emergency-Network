use emergency_network_domain::interpret_claim_text;
fn main() {
    for text in ["I have a life jacket that stays afloat.", "I have a piece of wood that stays afloat.", "I have a boat. My father needs a doctor.", "İ boat", "I have bandages; my father needs a doctor", "I own a craft that stays afloat and can ferry neighbours", "Maybe I have a boat but I need a doctor"] {
        let result = std::panic::catch_unwind(|| interpret_claim_text(text));
        match result {
            Ok(value) => println!("{}",serde_json::json!({"text":text,"panicked":false,"result":value})),
            Err(_) => println!("{}",serde_json::json!({"text":text,"panicked":true}))
        }
    }
}
