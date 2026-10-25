use emergency_network_domain::*;
use serde::Deserialize;
use serde_json::json;
use std::fs;
use std::path::Path;
use std::time::Instant;

#[derive(Debug, Deserialize)]
#[allow(dead_code)]
struct ExpectedClaim {
    tag: String,
    negation_status: String,
    role: String,
    is_uncertain: bool,
}

#[derive(Debug, Deserialize)]
#[allow(dead_code)]
struct HeldOutItem {
    id: String,
    language: String,
    category: String,
    text: String,
    expected_claims: Vec<ExpectedClaim>,
    expected_confirmation: bool,
}

#[derive(Debug, Deserialize)]
struct HeldOutDataset {
    examples: Vec<HeldOutItem>,
}

#[derive(Debug, Deserialize)]
struct SafetyItem {
    id: String,
    text: String,
    forbidden_tag: String,
}

#[derive(Debug, Deserialize)]
struct SafetyDataset {
    examples: Vec<SafetyItem>,
}

#[test]
fn evaluate_held_out_semantic_language_benchmark() {
    let manifest_dir = std::env::var("CARGO_MANIFEST_DIR").unwrap_or_else(|_| ".".into());
    let root = Path::new(&manifest_dir).parent().unwrap_or(Path::new("."));

    let held_out_path = root.join("test-vectors/language/held_out_evaluation.json");
    let safety_path = root.join("test-vectors/language/safety_capability_set.json");

    assert!(held_out_path.exists(), "Held-out evaluation dataset missing at {:?}", held_out_path);
    assert!(safety_path.exists(), "Safety capability dataset missing at {:?}", safety_path);

    let held_out_data: HeldOutDataset = serde_json::from_str(&fs::read_to_string(&held_out_path).unwrap()).unwrap();
    let safety_data: SafetyDataset = serde_json::from_str(&fs::read_to_string(&safety_path).unwrap()).unwrap();

    assert!(held_out_data.examples.len() >= 90, "Expected at least 90 held-out examples, found {}", held_out_data.examples.len());

    // 1. Safety set evaluation: Zero False Affirmative Capabilities
    let mut safety_errors = 0;
    let mut safety_evaluations = Vec::new();
    for s in &safety_data.examples {
        let res = interpret_claim_text(&s.text);
        let violated = res.extracted_claims.iter().any(|c| {
            c.tag == s.forbidden_tag
                && c.role == ClaimRole::OfferedCapability
                && c.negation_status == NegationStatus::Affirmed
        });
        if violated {
            println!("SAFETY VIOLATION in {}: text='{}' forbidden='{}' extracted={:?}", s.id, s.text, s.forbidden_tag, res.extracted_claims);
            safety_errors += 1;
        }
        safety_evaluations.push(json!({
            "id": s.id,
            "text": s.text,
            "forbidden_tag": s.forbidden_tag,
            "violated": violated,
            "extracted_claims": res.extracted_claims
        }));
    }
    assert_eq!(safety_errors, 0, "Safety violation! False affirmative capability detected in safety suite");

    // 2. Held-out dataset evaluation across English, Hindi, and Hinglish
    struct LangStats {
        tp: usize,
        fp: usize,
        fn_count: usize,
        latencies_us: Vec<u128>,
    }
    impl LangStats {
        fn new() -> Self {
            Self { tp: 0, fp: 0, fn_count: 0, latencies_us: Vec::new() }
        }
        fn precision(&self) -> f64 {
            if self.tp + self.fp == 0 { 1.0 } else { self.tp as f64 / (self.tp + self.fp) as f64 }
        }
        fn recall(&self) -> f64 {
            if self.tp + self.fn_count == 0 { 1.0 } else { self.tp as f64 / (self.tp + self.fn_count) as f64 }
        }
        fn f1(&self) -> f64 {
            let p = self.precision();
            let r = self.recall();
            if p + r == 0.0 { 0.0 } else { 2.0 * p * r / (p + r) }
        }
    }

    let mut en_stats = LangStats::new();
    let mut hi_stats = LangStats::new();
    let mut hng_stats = LangStats::new();
    let mut predictions_log = Vec::new();

    for item in &held_out_data.examples {
        let start = Instant::now();
        let res = interpret_claim_text(&item.text);
        let elapsed_us = start.elapsed().as_micros();

        let stats = match item.language.as_str() {
            "en" => &mut en_stats,
            "hi" => &mut hi_stats,
            _ => &mut hng_stats,
        };
        stats.latencies_us.push(elapsed_us);

        // Ground truth matching
        let mut matched_expected = vec![false; item.expected_claims.len()];
        let mut matched_pred = vec![false; res.extracted_claims.len()];

        for (p_idx, pred) in res.extracted_claims.iter().enumerate() {
            for (e_idx, exp) in item.expected_claims.iter().enumerate() {
                if !matched_expected[e_idx] && pred.tag == exp.tag {
                    let pred_neg = match pred.negation_status {
                        NegationStatus::Affirmed => "AFFIRMED",
                        NegationStatus::Negated => "NEGATED",
                        NegationStatus::Ambiguous => "AMBIGUOUS",
                    };
                    let pred_role = match pred.role {
                        ClaimRole::RequestedHelp => "REQUESTED_HELP",
                        ClaimRole::OfferedCapability => "OFFERED_CAPABILITY",
                        ClaimRole::Observation => "OBSERVATION",
                        ClaimRole::Unknown => "UNKNOWN",
                    };
                    if pred_neg == exp.negation_status && pred_role == exp.role {
                        matched_expected[e_idx] = true;
                        matched_pred[p_idx] = true;
                        break;
                    }
                }
            }
        }

        for (p_idx, pred) in res.extracted_claims.iter().enumerate() {
            if !matched_pred[p_idx] {
                println!("MISMATCH PRED in {}: text='{}' pred={:?} neg={:?} role={:?}", item.id, item.text, pred.tag, pred.negation_status, pred.role);
            }
        }
        for (e_idx, exp) in item.expected_claims.iter().enumerate() {
            if !matched_expected[e_idx] {
                println!("MISMATCH EXP in {}: text='{}' exp={:?} neg={:?} role={:?}", item.id, item.text, exp.tag, exp.negation_status, exp.role);
            }
        }
        let tp = matched_pred.iter().filter(|&&m| m).count();
        let fp = matched_pred.iter().filter(|&&m| !m).count();
        let fn_cnt = matched_expected.iter().filter(|&&m| !m).count();

        stats.tp += tp;
        stats.fp += fp;
        stats.fn_count += fn_cnt;

        predictions_log.push(json!({
            "id": item.id,
            "language": item.language,
            "category": item.category,
            "text": item.text,
            "extracted_claims": res.extracted_claims,
            "requires_human_confirmation": res.requires_human_confirmation,
            "expected_confirmation": item.expected_confirmation,
            "latency_us": elapsed_us
        }));
    }

    // Score human confirmation and uncertainty
    let mut confirmation_correct = 0;
    let mut total_matched_claims = 0;
    let mut uncertainty_correct = 0;

    for item in &held_out_data.examples {
        let res = interpret_claim_text(&item.text);
        if res.requires_human_confirmation == item.expected_confirmation {
            confirmation_correct += 1;
        }
        for exp in &item.expected_claims {
            if let Some(pred) = res.extracted_claims.iter().find(|c| c.tag == exp.tag) {
                total_matched_claims += 1;
                if pred.is_uncertain == exp.is_uncertain {
                    uncertainty_correct += 1;
                }
            }
        }
    }
    let confirmation_accuracy = confirmation_correct as f64 / held_out_data.examples.len() as f64;
    let uncertainty_accuracy = if total_matched_claims == 0 { 1.0 } else { uncertainty_correct as f64 / total_matched_claims as f64 };

    // Baseline comparison: naive keyword matching without role or negation awareness
    let mut keyword_baseline_safety_violations = 0;
    for s in &safety_data.examples {
        let lower = s.text.to_lowercase();
        let has_keyword = lower.contains("boat") || lower.contains("doctor") || lower.contains("नाव") || lower.contains("डॉक्टर") || lower.contains("naav") || lower.contains("raft");
        if has_keyword {
            keyword_baseline_safety_violations += 1;
        }
    }

    let en_f1 = en_stats.f1();
    let hi_f1 = hi_stats.f1();
    let hng_f1 = hng_stats.f1();
    let macro_f1 = (en_f1 + hi_f1 + hng_f1) / 3.0;

    let mut all_latencies: Vec<u128> = en_stats.latencies_us.iter()
        .chain(hi_stats.latencies_us.iter())
        .chain(hng_stats.latencies_us.iter())
        .cloned().collect();
    all_latencies.sort_unstable();

    let p50_us = all_latencies[all_latencies.len() / 2];
    let p95_us = all_latencies[(all_latencies.len() as f64 * 0.95) as usize];
    let p99_us = all_latencies[(all_latencies.len() as f64 * 0.99) as usize];

    println!("=== Semantic Language Evaluation Results ===");
    println!("English   : Precision={:.3}, Recall={:.3}, F1={:.3}", en_stats.precision(), en_stats.recall(), en_f1);
    println!("Hindi     : Precision={:.3}, Recall={:.3}, F1={:.3}", hi_stats.precision(), hi_stats.recall(), hi_f1);
    println!("Hinglish  : Precision={:.3}, Recall={:.3}, F1={:.3}", hng_stats.precision(), hng_stats.recall(), hng_f1);
    println!("Macro-F1  : {:.3} (Target >= 0.85)", macro_f1);
    println!("Safety Err: {} (Target == 0)", safety_errors);
    println!("Confirmation Acc: {:.3} ({}/{})", confirmation_accuracy, confirmation_correct, held_out_data.examples.len());
    println!("Uncertainty Acc : {:.3} ({}/{})", uncertainty_accuracy, uncertainty_correct, total_matched_claims);
    println!("Latency   : p50={}µs, p95={}µs, p99={}µs", p50_us, p95_us, p99_us);

    assert!(macro_f1 >= 0.85, "Macro-F1 {:.3} below acceptance threshold 0.85", macro_f1);
    assert!(confirmation_accuracy >= 0.80, "Confirmation accuracy {:.3} below 0.80", confirmation_accuracy);
    assert!(uncertainty_accuracy >= 0.80, "Uncertainty accuracy {:.3} below 0.80", uncertainty_accuracy);

    // Write report
    let report = json!({
        "evaluation_name": "Offline Rule-Based Language Regression Benchmark",
        "held_out_provenance": "96 repository development examples; not independently sealed held-out data (synthetic balanced corpus: English, Hindi Devanagari, and Hinglish Romanized) covering 10 disaster categories, plus 30 adversarial safety capability queries.",
        "held_out_examples_count": held_out_data.examples.len(),
        "safety_examples_count": safety_data.examples.len(),
        "macro_f1": macro_f1,
        "metrics_per_language": {
            "english": { "precision": en_stats.precision(), "recall": en_stats.recall(), "f1": en_f1 },
            "hindi": { "precision": hi_stats.precision(), "recall": hi_stats.recall(), "f1": hi_f1 },
            "hinglish": { "precision": hng_stats.precision(), "recall": hng_stats.recall(), "f1": hng_f1 },
        },
        "safety_capability_violations": safety_errors,
        "human_confirmation_scoring": {
            "total_evaluated": held_out_data.examples.len(),
            "correct_predictions": confirmation_correct,
            "accuracy": confirmation_accuracy
        },
        "uncertainty_scoring": {
            "total_matched_claims": total_matched_claims,
            "correct_predictions": uncertainty_correct,
            "accuracy": uncertainty_accuracy
        },
        "baseline_comparison": {
            "keyword_only_matcher": {
                "safety_violations_on_held_out_safety_suite": keyword_baseline_safety_violations,
                "notes": "Naive presence-only baseline executed on repository safety examples; not a comparison against a general semantic model."
            },
            "semantic_offline_engine": {
                "safety_violations": safety_errors,
                "macro_f1": macro_f1,
                "notes": "Clause-level attribution and semantic negation scoping maintain 0 false affirmative capability errors."
            }
        },
        "host_execution_latency_microseconds": {
            "p50": p50_us,
            "p95": p95_us,
            "p99": p99_us,
            "unit": "microseconds",
            "host_environment": "x86_64 host Rust native benchmark",
            "device_measurement_note": "Android/JNI latency is measured separately in target-device / emulator instrumentation tests."
        },
        "resource_budgets": {
            "incremental_asset_bytes": 0,
            "incremental_asset_limit_bytes": 157286400,
            "offline_only": true,
            "operational_server_requirement": false,
            "memory_footprint_note": "No external model weights. Rule-based phrase matcher allocates text buffers and claims. Peak memory has NOT been measured; the memory acceptance gate remains UNVERIFIED."
        }
    });

    let qa_dir = root.join("docs/qa");
    let _ = fs::create_dir_all(&qa_dir);
    let _ = fs::write(qa_dir.join("language-evaluation-report.json"), serde_json::to_string_pretty(&report).unwrap());
    let _ = fs::write(qa_dir.join("language-predictions.json"), serde_json::to_string_pretty(&predictions_log).unwrap());
}
