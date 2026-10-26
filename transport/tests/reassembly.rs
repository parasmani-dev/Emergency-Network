use emergency_network_transport::*;

fn receiver() -> Reassembler {
    Reassembler::new(Limits::default()).unwrap()
}
fn partial(id: u8) -> Vec<u8> {
    fragment(&vec![42; 500], [id; 16]).unwrap().remove(0)
}

#[test]
fn boundary_sizes_reassemble_exactly_out_of_order() {
    for size in [1, CHUNK_BYTES, CHUNK_BYTES + 1, 1024, MAX_MESSAGE_BYTES] {
        let message: Vec<_> = (0..size).map(|i| (i % 251) as u8).collect();
        let frames = fragment(&message, [1; 16]).unwrap();
        assert!(frames.iter().all(|f| f.len() <= MAX_FRAME_BYTES));
        let mut receiver = receiver();
        let mut output = None;
        for frame in frames.iter().rev() {
            if let Outcome::Complete(bytes) = receiver.ingest(1, frame, 10).unwrap() {
                output = Some(bytes);
            }
        }
        assert_eq!(output, Some(message));
        assert_eq!(receiver.buffered_bytes(), 0);
        assert_eq!(receiver.active_transfers(), 0);
    }
}

#[test]
fn duplicate_fragment_is_idempotent() {
    let frame = partial(1);
    let mut receiver = receiver();
    assert_eq!(receiver.ingest(1, &frame, 100), Ok(Outcome::Pending));
    let bytes = receiver.buffered_bytes();
    assert_eq!(receiver.ingest(1, &frame, 200), Ok(Outcome::Duplicate));
    assert_eq!(receiver.buffered_bytes(), bytes);
}

#[test]
fn conflicting_duplicate_discards_transfer() {
    let mut frame = partial(1);
    let mut receiver = receiver();
    receiver.ingest(1, &frame, 0).unwrap();
    frame[HEADER_BYTES] ^= 1;
    assert_eq!(receiver.ingest(1, &frame, 1), Err(Error::TransferConflict));
    assert_eq!(receiver.active_transfers(), 0);
    assert_eq!(receiver.buffered_bytes(), 0);
}

#[test]
fn changed_total_discards_transfer() {
    let mut frame = partial(1);
    let mut receiver = receiver();
    receiver.ingest(1, &frame, 0).unwrap();
    frame[20..24].copy_from_slice(&600u32.to_be_bytes());
    assert_eq!(receiver.ingest(1, &frame, 1), Err(Error::TransferConflict));
    assert_eq!(receiver.buffered_bytes(), 0);
}

#[test]
fn per_peer_limit_does_not_block_another_peer() {
    let mut receiver = receiver();
    receiver.ingest(1, &partial(1), 0).unwrap();
    receiver.ingest(1, &partial(2), 0).unwrap();
    assert_eq!(receiver.ingest(1, &partial(3), 0), Err(Error::PeerLimit));
    assert_eq!(receiver.ingest(2, &partial(3), 0), Ok(Outcome::Pending));
}

#[test]
fn fresh_peer_identities_cannot_bypass_global_limit() {
    let mut receiver = Reassembler::new(Limits {
        max_transfers: 3,
        ..Limits::default()
    })
    .unwrap();
    for peer in 0..3 {
        receiver.ingest(peer, &partial(1), 0).unwrap();
    }
    for peer in 3..1000 {
        assert_eq!(
            receiver.ingest(peer, &partial(1), 0),
            Err(Error::GlobalLimit)
        );
    }
    assert_eq!(receiver.active_transfers(), 3);
    assert_eq!(receiver.buffered_bytes(), 1500);
}

#[test]
fn byte_budget_is_reserved_before_allocating_full_messages() {
    let mut receiver = Reassembler::new(Limits {
        max_buffered_bytes: 700,
        ..Limits::default()
    })
    .unwrap();
    receiver.ingest(1, &partial(1), 0).unwrap();
    assert_eq!(receiver.ingest(2, &partial(2), 0), Err(Error::ByteLimit));
    assert_eq!(receiver.buffered_bytes(), 500);
}

#[test]
fn duplicate_traffic_cannot_extend_expiry() {
    let mut receiver = receiver();
    let frame = partial(1);
    receiver.ingest(1, &frame, 100).unwrap();
    assert_eq!(receiver.ingest(1, &frame, 30_099), Ok(Outcome::Duplicate));
    assert_eq!(receiver.expire(30_100), 1);
    assert_eq!(receiver.buffered_bytes(), 0);
}

#[test]
fn clock_rollback_does_not_roll_deadline_back() {
    let mut receiver = receiver();
    receiver.ingest(1, &partial(1), 10_000).unwrap();
    assert_eq!(receiver.expire(1), 0);
    assert_eq!(receiver.expire(39_999), 0);
    assert_eq!(receiver.expire(40_000), 1);
}

#[test]
fn same_transfer_id_is_isolated_between_peers() {
    let one = fragment(&vec![1; 500], [1; 16]).unwrap();
    let two = fragment(&vec![2; 500], [1; 16]).unwrap();
    let mut receiver = receiver();
    for (a, b) in one.iter().zip(&two) {
        let a = receiver.ingest(1, a, 0).unwrap();
        let b = receiver.ingest(2, b, 0).unwrap();
        if let Outcome::Complete(bytes) = a {
            assert_eq!(bytes, vec![1; 500]);
        }
        if let Outcome::Complete(bytes) = b {
            assert_eq!(bytes, vec![2; 500]);
        }
    }
    assert_eq!(receiver.active_transfers(), 0);
}

#[test]
fn incomplete_transfer_is_not_reported_complete() {
    let frames = fragment(&vec![1; 500], [1; 16]).unwrap();
    let mut receiver = receiver();
    assert_eq!(receiver.ingest(1, &frames[0], 0), Ok(Outcome::Pending));
    assert_eq!(receiver.ingest(1, &frames[2], 0), Ok(Outcome::Pending));
}

#[test]
fn malformed_frames_allocate_no_state() {
    let original = partial(1);
    let mut bad = Vec::new();
    for len in 0..=HEADER_BYTES {
        bad.push(original[..len].to_vec());
    }
    let mut oversized = original.clone();
    oversized.push(0);
    bad.push(oversized);
    for offset in [0, 2, 3] {
        let mut frame = original.clone();
        frame[offset] = 255;
        bad.push(frame);
    }
    let mut frame = original.clone();
    frame[20..24].copy_from_slice(&u32::MAX.to_be_bytes());
    bad.push(frame);
    let mut frame = original.clone();
    frame[24..26].copy_from_slice(&u16::MAX.to_be_bytes());
    bad.push(frame);
    let mut frame = original;
    frame.pop();
    bad.push(frame);
    let mut receiver = receiver();
    for frame in bad {
        assert!(receiver.ingest(1, &frame, 0).is_err());
    }
    assert_eq!(receiver.active_transfers(), 0);
    assert_eq!(receiver.buffered_bytes(), 0);
}

#[test]
fn invalid_message_and_receiver_limits_are_rejected() {
    assert_eq!(fragment(&[], [0; 16]), Err(Error::InvalidMessageSize));
    assert_eq!(
        fragment(&vec![0; MAX_MESSAGE_BYTES + 1], [0; 16]),
        Err(Error::InvalidMessageSize)
    );
    for limits in [
        Limits {
            max_transfers: 0,
            ..Limits::default()
        },
        Limits {
            max_per_peer: 0,
            ..Limits::default()
        },
        Limits {
            max_buffered_bytes: usize::MAX,
            ..Limits::default()
        },
        Limits {
            ttl_ms: 0,
            ..Limits::default()
        },
    ] {
        assert!(matches!(
            Reassembler::new(limits),
            Err(Error::InvalidLimits)
        ));
    }
}

#[test]
fn expired_budget_is_available_for_new_transfer() {
    let mut receiver = Reassembler::new(Limits {
        max_buffered_bytes: 500,
        ..Limits::default()
    })
    .unwrap();
    receiver.ingest(1, &partial(1), 0).unwrap();
    assert_eq!(
        receiver.ingest(2, &partial(2), 30_000),
        Ok(Outcome::Pending)
    );
    assert_eq!(receiver.buffered_bytes(), 500);
}
