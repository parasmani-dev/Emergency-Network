use emergency_network_transport::*;

fn main() {
    let message = "Synthetic incident: need assistance; human acceptance required. "
        .repeat(25)
        .into_bytes();
    let frames = fragment(&message, [7; 16]).unwrap();
    let mut receiver = Reassembler::new(Limits::default()).unwrap();
    let mut completed = None;
    for frame in frames.iter().rev() {
        if let Outcome::Complete(bytes) = receiver.ingest(1, frame, 100).unwrap() {
            completed = Some(bytes);
        }
    }
    assert_eq!(completed.as_deref(), Some(message.as_slice()));
    println!(
        "Reassembled {} bytes from {} reversed frames (max frame {} bytes); retained bytes: {}.",
        message.len(),
        frames.len(),
        MAX_FRAME_BYTES,
        receiver.buffered_bytes()
    );
    println!("Synthetic framing only: no BLE, encryption, verified location or human consent.");
}
