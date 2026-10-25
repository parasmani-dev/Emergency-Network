//! Platform-only opaque byte storage and a private simulator frame.
//!
//! No domain event schema, signatures, consent, TTL or final radio encoding.
//! The checksum detects accidental corruption; it is NOT authentication.
#![forbid(unsafe_code)]

use std::collections::BTreeMap;
use std::fmt;
use std::fs::{File, OpenOptions};
use std::io::{self, Read, Seek, SeekFrom, Write};
use std::path::Path;

const MAGIC: &[u8; 4] = b"ENST";
const VERSION: u8 = 0;
const FRAME_OVERHEAD: usize = 25;

#[derive(Clone, Copy, Debug)]
pub struct Limits {
    pub max_messages: usize,
    pub max_payload_bytes: usize,
    pub max_total_payload_bytes: usize,
}

impl Limits {
    fn validate(self) -> Result<Self, Error> {
        if self.max_messages == 0
            || self.max_payload_bytes == 0
            || self.max_total_payload_bytes == 0
            || self.max_payload_bytes > (u32::MAX as usize).saturating_sub(FRAME_OVERHEAD)
        {
            return Err(Error::InvalidLimits);
        }
        Ok(self)
    }
}

#[derive(Debug)]
pub enum Error {
    InvalidLimits,
    PayloadTooLarge,
    Capacity,
    ConflictingId(u64),
    InvalidFrame,
    UnsupportedVersion,
    CorruptChecksum,
    FaultedJournal,
    Io(io::Error),
}

impl fmt::Display for Error {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Io(e) => write!(f, "journal I/O: {e}"),
            other => write!(f, "{other:?}"),
        }
    }
}
impl std::error::Error for Error {}
impl From<io::Error> for Error {
    fn from(value: io::Error) -> Self {
        Self::Io(value)
    }
}

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub enum InsertOutcome {
    Inserted,
    Duplicate,
}

#[derive(Debug)]
pub struct MessageStore {
    limits: Limits,
    messages: BTreeMap<u64, Vec<u8>>,
    payload_bytes: usize,
}

impl MessageStore {
    pub fn new(limits: Limits) -> Result<Self, Error> {
        Ok(Self {
            limits: limits.validate()?,
            messages: BTreeMap::new(),
            payload_bytes: 0,
        })
    }

    fn check(&self, id: u64, body: &[u8]) -> Result<InsertOutcome, Error> {
        if body.len() > self.limits.max_payload_bytes {
            return Err(Error::PayloadTooLarge);
        }
        if let Some(old) = self.messages.get(&id) {
            return if old == body {
                Ok(InsertOutcome::Duplicate)
            } else {
                Err(Error::ConflictingId(id))
            };
        }
        if self.messages.len() >= self.limits.max_messages
            || body.len()
                > self
                    .limits
                    .max_total_payload_bytes
                    .saturating_sub(self.payload_bytes)
        {
            return Err(Error::Capacity);
        }
        Ok(InsertOutcome::Inserted)
    }

    pub fn insert(&mut self, id: u64, body: &[u8]) -> Result<InsertOutcome, Error> {
        let outcome = self.check(id, body)?;
        if outcome == InsertOutcome::Inserted {
            self.messages.insert(id, body.to_vec());
            self.payload_bytes += body.len();
        }
        Ok(outcome)
    }

    pub fn get(&self, id: u64) -> Option<&[u8]> {
        self.messages.get(&id).map(Vec::as_slice)
    }
    pub fn iter(&self) -> impl Iterator<Item = (u64, &[u8])> {
        self.messages
            .iter()
            .map(|(id, bytes)| (*id, bytes.as_slice()))
    }
    pub fn len(&self) -> usize {
        self.messages.len()
    }
    pub fn is_empty(&self) -> bool {
        self.messages.is_empty()
    }
    pub fn payload_bytes(&self) -> usize {
        self.payload_bytes
    }
}

// FNV-1a for detecting accidental journal/simulator corruption only.
// Never use this checksum to decide whether a peer or a claim is trustworthy.
fn checksum(bytes: &[u8]) -> u64 {
    bytes.iter().fold(0xcbf29ce484222325_u64, |h, b| {
        (h ^ u64::from(*b)).wrapping_mul(0x100000001b3)
    })
}

pub fn encode_test_frame(id: u64, body: &[u8], max_payload: usize) -> Result<Vec<u8>, Error> {
    if body.len() > max_payload || body.len() > u32::MAX as usize {
        return Err(Error::PayloadTooLarge);
    }
    let capacity = FRAME_OVERHEAD
        .checked_add(body.len())
        .ok_or(Error::PayloadTooLarge)?;
    let mut frame = Vec::with_capacity(capacity);
    frame.extend_from_slice(MAGIC);
    frame.push(VERSION);
    frame.extend_from_slice(&id.to_le_bytes());
    frame.extend_from_slice(&(body.len() as u32).to_le_bytes());
    frame.extend_from_slice(body);
    frame.extend_from_slice(&checksum(&frame).to_le_bytes());
    Ok(frame)
}

pub fn decode_test_frame(frame: &[u8], max_payload: usize) -> Result<(u64, &[u8]), Error> {
    if frame.len() < FRAME_OVERHEAD || &frame[..4] != MAGIC {
        return Err(Error::InvalidFrame);
    }
    if frame[4] != VERSION {
        return Err(Error::UnsupportedVersion);
    }
    let id = u64::from_le_bytes(frame[5..13].try_into().map_err(|_| Error::InvalidFrame)?);
    let length =
        u32::from_le_bytes(frame[13..17].try_into().map_err(|_| Error::InvalidFrame)?) as usize;
    if length > max_payload {
        return Err(Error::PayloadTooLarge);
    }
    let expected_length = FRAME_OVERHEAD
        .checked_add(length)
        .ok_or(Error::PayloadTooLarge)?;
    if frame.len() != expected_length {
        return Err(Error::InvalidFrame);
    }
    let sum_offset = frame.len() - 8;
    let stored = u64::from_le_bytes(
        frame[sum_offset..]
            .try_into()
            .map_err(|_| Error::InvalidFrame)?,
    );
    if checksum(&frame[..sum_offset]) != stored {
        return Err(Error::CorruptChecksum);
    }
    Ok((id, &frame[17..sum_offset]))
}

#[derive(Clone, Copy, Debug, Default, Eq, PartialEq)]
pub struct RecoveryReport {
    pub recovered_messages: usize,
    pub discarded_incomplete_tail_bytes: u64,
}

/// Bounded append-only journal. No deletion, compaction or expiration yet.
/// Complete corrupt records fail closed. An incomplete final append is repaired
/// to the last fully validated record. Filesystem/power-loss durability beyond
/// successful sync_data is not established by these unit tests.
pub struct DurableStore {
    file: File,
    store: MessageStore,
    faulted: bool,
    recovery: RecoveryReport,
}

impl DurableStore {
    pub fn open(path: impl AsRef<Path>, limits: Limits) -> Result<Self, Error> {
        let mut store = MessageStore::new(limits)?;
        let mut file = OpenOptions::new()
            .read(true)
            .write(true)
            .create(true)
            .truncate(false)
            .open(path)?;
        let original_len = file.metadata()?.len();
        let mut valid_len = 0_u64;
        loop {
            let mut length_bytes = [0_u8; 4];
            match file.read(&mut length_bytes[..1])? {
                0 => break,
                _ => match file.read_exact(&mut length_bytes[1..]) {
                    Ok(()) => {}
                    Err(e) if e.kind() == io::ErrorKind::UnexpectedEof => break,
                    Err(e) => return Err(e.into()),
                },
            }
            let length = u32::from_le_bytes(length_bytes) as usize;
            if length < FRAME_OVERHEAD || length > FRAME_OVERHEAD + limits.max_payload_bytes {
                return Err(Error::InvalidFrame);
            }
            let mut frame = vec![0; length];
            match file.read_exact(&mut frame) {
                Ok(()) => {}
                Err(e) if e.kind() == io::ErrorKind::UnexpectedEof => break,
                Err(e) => return Err(e.into()),
            }
            let (id, body) = decode_test_frame(&frame, limits.max_payload_bytes)?;
            store.insert(id, body)?;
            valid_len += 4 + length as u64;
        }
        let recovery = RecoveryReport {
            recovered_messages: store.len(),
            discarded_incomplete_tail_bytes: original_len - valid_len,
        };
        if valid_len != original_len {
            file.set_len(valid_len)?;
            file.sync_data()?;
        }
        file.seek(SeekFrom::End(0))?;
        Ok(Self {
            file,
            store,
            faulted: false,
            recovery,
        })
    }

    pub fn append(&mut self, id: u64, body: &[u8]) -> Result<InsertOutcome, Error> {
        if self.faulted {
            return Err(Error::FaultedJournal);
        }
        let outcome = self.store.check(id, body)?;
        if outcome == InsertOutcome::Duplicate {
            return Ok(outcome);
        }
        let frame = encode_test_frame(id, body, self.store.limits.max_payload_bytes)?;
        let result = (|| -> io::Result<()> {
            self.file.write_all(&(frame.len() as u32).to_le_bytes())?;
            self.file.write_all(&frame)?;
            self.file.sync_data()
        })();
        if let Err(e) = result {
            self.faulted = true; // Reopen/recover before attempting any subsequent append.
            return Err(e.into());
        }
        self.store.insert(id, body)
    }

    pub fn messages(&self) -> &MessageStore {
        &self.store
    }
    pub fn recovery_report(&self) -> RecoveryReport {
        self.recovery
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicU64, Ordering};

    fn limits() -> Limits {
        Limits {
            max_messages: 3,
            max_payload_bytes: 32,
            max_total_payload_bytes: 40,
        }
    }
    static NEXT_FILE: AtomicU64 = AtomicU64::new(0);
    struct TestFile(std::path::PathBuf);
    impl TestFile {
        fn new() -> Self {
            let path = std::env::temp_dir().join(format!(
                "emergency-platform-{}-{}.journal",
                std::process::id(),
                NEXT_FILE.fetch_add(1, Ordering::Relaxed)
            ));
            OpenOptions::new()
                .write(true)
                .create_new(true)
                .open(&path)
                .unwrap();
            Self(path)
        }
    }
    impl Drop for TestFile {
        fn drop(&mut self) {
            let _ = std::fs::remove_file(&self.0);
        }
    }

    #[test]
    fn invalid_limits_are_rejected() {
        assert!(matches!(
            MessageStore::new(Limits {
                max_messages: 0,
                ..limits()
            }),
            Err(Error::InvalidLimits)
        ));
    }
    #[test]
    fn duplicate_is_idempotent_and_conflict_keeps_original() {
        let mut store = MessageStore::new(limits()).unwrap();
        assert_eq!(store.insert(7, b"help").unwrap(), InsertOutcome::Inserted);
        assert_eq!(store.insert(7, b"help").unwrap(), InsertOutcome::Duplicate);
        assert!(matches!(
            store.insert(7, b"decoy"),
            Err(Error::ConflictingId(7))
        ));
        assert_eq!(store.get(7), Some(b"help".as_slice()));
        assert_eq!(store.payload_bytes(), 4);
    }
    #[test]
    fn payload_count_and_total_limits_preserve_existing_messages() {
        let mut store = MessageStore::new(limits()).unwrap();
        assert!(matches!(
            store.insert(1, &[0; 33]),
            Err(Error::PayloadTooLarge)
        ));
        store.insert(1, &[1; 25]).unwrap();
        assert!(matches!(store.insert(2, &[2; 16]), Err(Error::Capacity)));
        store.insert(2, b"x").unwrap();
        store.insert(3, b"y").unwrap();
        assert!(matches!(store.insert(4, b"z"), Err(Error::Capacity)));
        assert_eq!(store.len(), 3);
        assert_eq!(store.get(1), Some([1; 25].as_slice()));
    }
    #[test]
    fn codec_round_trip_and_corruption_rejection() {
        let mut frame = encode_test_frame(42, b"flood report", 32).unwrap();
        assert_eq!(
            decode_test_frame(&frame, 32).unwrap(),
            (42, b"flood report".as_slice())
        );
        frame[17] ^= 1;
        assert!(matches!(
            decode_test_frame(&frame, 32),
            Err(Error::CorruptChecksum)
        ));
    }
    #[test]
    fn decoder_rejects_oversize_before_body_and_rejects_trailing_bytes() {
        let mut frame = encode_test_frame(1, b"x", 32).unwrap();
        frame[13..17].copy_from_slice(&u32::MAX.to_le_bytes());
        assert!(matches!(
            decode_test_frame(&frame, 32),
            Err(Error::PayloadTooLarge)
        ));
        let mut frame = encode_test_frame(1, b"x", 32).unwrap();
        frame.push(0);
        assert!(matches!(
            decode_test_frame(&frame, 32),
            Err(Error::InvalidFrame)
        ));
    }
    #[test]
    fn restart_recovers_exact_messages_and_duplicate_does_not_grow_log() {
        let path = TestFile::new();
        {
            let mut journal = DurableStore::open(&path.0, limits()).unwrap();
            journal.append(1, b"original fragment").unwrap();
            let before = std::fs::metadata(&path.0).unwrap().len();
            assert_eq!(
                journal.append(1, b"original fragment").unwrap(),
                InsertOutcome::Duplicate
            );
            assert_eq!(std::fs::metadata(&path.0).unwrap().len(), before);
        }
        let journal = DurableStore::open(&path.0, limits()).unwrap();
        assert_eq!(
            journal.messages().get(1),
            Some(b"original fragment".as_slice())
        );
        assert_eq!(journal.recovery_report().recovered_messages, 1);
    }
    #[test]
    fn partial_last_record_is_repaired_and_future_append_recovers() {
        let path = TestFile::new();
        {
            let mut journal = DurableStore::open(&path.0, limits()).unwrap();
            journal.append(1, b"kept").unwrap();
        }
        {
            let mut file = OpenOptions::new().append(true).open(&path.0).unwrap();
            file.write_all(&[20, 0]).unwrap(); // Interrupted length prefix.
        }
        {
            let mut journal = DurableStore::open(&path.0, limits()).unwrap();
            assert_eq!(journal.recovery_report().discarded_incomplete_tail_bytes, 2);
            assert_eq!(journal.messages().get(1), Some(b"kept".as_slice()));
            journal.append(2, b"later").unwrap();
        }
        let journal = DurableStore::open(&path.0, limits()).unwrap();
        assert_eq!(journal.messages().len(), 2);
        assert_eq!(journal.messages().get(2), Some(b"later".as_slice()));
    }
    #[test]
    fn partial_frame_tail_preserves_prior_records() {
        let path = TestFile::new();
        let first_size;
        {
            let mut journal = DurableStore::open(&path.0, limits()).unwrap();
            journal.append(1, b"kept").unwrap();
            first_size = std::fs::metadata(&path.0).unwrap().len();
            journal.append(2, b"not committed fully").unwrap();
        }
        let file = OpenOptions::new().write(true).open(&path.0).unwrap();
        file.set_len(std::fs::metadata(&path.0).unwrap().len() - 2)
            .unwrap();
        drop(file);
        let journal = DurableStore::open(&path.0, limits()).unwrap();
        assert_eq!(journal.messages().len(), 1);
        assert_eq!(std::fs::metadata(&path.0).unwrap().len(), first_size);
    }
    #[test]
    fn fully_written_corrupt_record_fails_closed_without_truncating() {
        let path = TestFile::new();
        {
            let mut journal = DurableStore::open(&path.0, limits()).unwrap();
            journal.append(1, b"kept").unwrap();
        }
        let before = std::fs::read(&path.0).unwrap();
        let mut corrupted = before.clone();
        corrupted[4 + 17] ^= 1;
        std::fs::write(&path.0, &corrupted).unwrap();
        assert!(matches!(
            DurableStore::open(&path.0, limits()),
            Err(Error::CorruptChecksum)
        ));
        assert_eq!(std::fs::read(&path.0).unwrap(), corrupted);
    }
    #[test]
    fn oversized_journal_length_is_rejected_without_allocating_payload() {
        let path = TestFile::new();
        std::fs::write(&path.0, u32::MAX.to_le_bytes()).unwrap();
        assert!(matches!(
            DurableStore::open(&path.0, limits()),
            Err(Error::InvalidFrame)
        ));
    }
}
