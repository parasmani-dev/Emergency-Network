use emergency_platform_core::Limits;
use emergency_platform_simulator::{Config, Network};

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let mut net = Network::new(Config {
        limits: Limits {
            max_messages: 16,
            max_payload_bytes: 1024,
            max_total_payload_bytes: 8192,
        },
        max_pending: 128,
        max_transmissions_per_round: 64,
        drop_every: Some(5),
        duplicate_every: Some(3),
        max_delay_rounds: 2,
        seed: 20261025,
    })?;
    for id in [1, 2, 3] {
        net.add_node(id)?;
    }
    net.connect(1, 2)?;
    net.inject(1, 100, b"Need medicine help; location unverified")?;
    net.run(8)?;
    println!(
        "BEFORE_REJOIN node_3_has_message={}",
        net.message(3, 100).is_some()
    );
    net.connect(2, 3)?;
    net.run(20)?;
    let delivered = net.message(3, 100).is_some();
    println!("AFTER_REJOIN node_3_has_message={delivered}");
    println!("METRICS {:?}", net.metrics());
    println!(
        "SCOPE opaque-byte simulation only; no BLE, encryption, credentials or dispatch confirmation"
    );
    if !delivered {
        return Err("demo delivery did not occur".into());
    }
    Ok(())
}
