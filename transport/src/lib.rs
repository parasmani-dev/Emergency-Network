//! Experimental framing primitive. No authentication, encryption, consent or BLE adapter.
use std::collections::BTreeMap;

pub const MAX_FRAME_BYTES: usize = 250;
pub const HEADER_BYTES: usize = 26;
pub const CHUNK_BYTES: usize = MAX_FRAME_BYTES - HEADER_BYTES;
pub const MAX_MESSAGE_BYTES: usize = 2048;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Error {
    InvalidLimits,
    InvalidFrame,
    InvalidMessageSize,
    TransferConflict,
    GlobalLimit,
    PeerLimit,
    ByteLimit,
}

#[derive(Debug, Clone, Copy)]
pub struct Limits {
    pub max_transfers: usize,
    pub max_per_peer: usize,
    pub max_buffered_bytes: usize,
    pub ttl_ms: u64,
}

impl Default for Limits {
    fn default() -> Self {
        Self {
            max_transfers: 16,
            max_per_peer: 2,
            max_buffered_bytes: 16_384,
            ttl_ms: 30_000,
        }
    }
}

#[derive(Debug, PartialEq, Eq)]
pub enum Outcome {
    Pending,
    Duplicate,
    Complete(Vec<u8>),
}

type Key = (u64, [u8; 16]);

struct Transfer {
    bytes: Vec<u8>,
    received: u16,
    created_ms: u64,
}

pub struct Reassembler {
    limits: Limits,
    transfers: BTreeMap<Key, Transfer>,
    buffered: usize,
    latest_ms: u64,
}

/// Encode at most ten frames. IDs must be unique per source/transfer session.
pub fn fragment(message: &[u8], id: [u8; 16]) -> Result<Vec<Vec<u8>>, Error> {
    if message.is_empty() || message.len() > MAX_MESSAGE_BYTES {
        return Err(Error::InvalidMessageSize);
    }
    Ok(message
        .chunks(CHUNK_BYTES)
        .enumerate()
        .map(|(index, chunk)| {
            let mut frame = Vec::with_capacity(HEADER_BYTES + chunk.len());
            frame.extend_from_slice(b"EN");
            frame.extend_from_slice(&[1, 0]); // experimental version and reserved flags
            frame.extend_from_slice(&id);
            frame.extend_from_slice(&(message.len() as u32).to_be_bytes());
            frame.extend_from_slice(&(index as u16).to_be_bytes());
            frame.extend_from_slice(chunk);
            frame
        })
        .collect())
}

impl Reassembler {
    pub fn new(limits: Limits) -> Result<Self, Error> {
        if limits.max_transfers == 0
            || limits.max_transfers > 64
            || limits.max_per_peer == 0
            || limits.max_per_peer > limits.max_transfers
            || limits.max_buffered_bytes == 0
            || limits.max_buffered_bytes > 131_072
            || limits.ttl_ms == 0
        {
            return Err(Error::InvalidLimits);
        }
        Ok(Self {
            limits,
            transfers: BTreeMap::new(),
            buffered: 0,
            latest_ms: 0,
        })
    }

    pub fn active_transfers(&self) -> usize {
        self.transfers.len()
    }
    pub fn buffered_bytes(&self) -> usize {
        self.buffered
    }

    /// Release incomplete transfers on a local monotonic timer. Duplicates never
    /// extend a deadline; backward input cannot roll the receiver clock backwards.
    pub fn expire(&mut self, local_ms: u64) -> usize {
        self.latest_ms = self.latest_ms.max(local_ms);
        let before = self.transfers.len();
        let now = self.latest_ms;
        let ttl = self.limits.ttl_ms;
        let buffered = &mut self.buffered;
        self.transfers.retain(|_, transfer| {
            let keep = now.saturating_sub(transfer.created_ms) < ttl;
            if !keep {
                *buffered -= transfer.bytes.len();
            }
            keep
        });
        before - self.transfers.len()
    }

    fn discard(&mut self, key: &Key) {
        if let Some(transfer) = self.transfers.remove(key) {
            self.buffered -= transfer.bytes.len();
        }
    }

    /// peer is a receiver-owned link/source label, never a trusted nurse identity.
    /// A Complete result means bytes assembled only; it cannot authorize dispatch.
    pub fn ingest(&mut self, peer: u64, frame: &[u8], local_ms: u64) -> Result<Outcome, Error> {
        self.expire(local_ms);
        if frame.len() <= HEADER_BYTES
            || frame.len() > MAX_FRAME_BYTES
            || &frame[..2] != b"EN"
            || frame[2] != 1
            || frame[3] != 0
        {
            return Err(Error::InvalidFrame);
        }
        let id: [u8; 16] = frame[4..20].try_into().map_err(|_| Error::InvalidFrame)?;
        let total =
            u32::from_be_bytes(frame[20..24].try_into().map_err(|_| Error::InvalidFrame)?) as usize;
        let index =
            u16::from_be_bytes(frame[24..26].try_into().map_err(|_| Error::InvalidFrame)?) as usize;
        if total == 0 || total > MAX_MESSAGE_BYTES {
            return Err(Error::InvalidMessageSize);
        }
        let chunks = total.div_ceil(CHUNK_BYTES);
        if index >= chunks {
            return Err(Error::InvalidFrame);
        }
        let offset = index * CHUNK_BYTES;
        let expected = (total - offset).min(CHUNK_BYTES);
        if frame.len() != HEADER_BYTES + expected {
            return Err(Error::InvalidFrame);
        }
        let key = (peer, id);
        if let Some(existing) = self.transfers.get(&key) {
            if existing.bytes.len() != total {
                self.discard(&key);
                return Err(Error::TransferConflict);
            }
        } else {
            if self.transfers.len() >= self.limits.max_transfers {
                return Err(Error::GlobalLimit);
            }
            if self
                .transfers
                .keys()
                .filter(|(source, _)| *source == peer)
                .count()
                >= self.limits.max_per_peer
            {
                return Err(Error::PeerLimit);
            }
            if total > self.limits.max_buffered_bytes - self.buffered {
                return Err(Error::ByteLimit);
            }
            self.transfers.insert(
                key,
                Transfer {
                    bytes: vec![0; total],
                    received: 0,
                    created_ms: self.latest_ms,
                },
            );
            self.buffered += total;
        }
        let transfer = self
            .transfers
            .get_mut(&key)
            .expect("admitted transfer exists");
        let mask = 1u16 << index;
        if transfer.received & mask != 0 {
            if transfer.bytes[offset..offset + expected] != frame[HEADER_BYTES..] {
                self.discard(&key);
                return Err(Error::TransferConflict);
            }
            return Ok(Outcome::Duplicate);
        }
        transfer.bytes[offset..offset + expected].copy_from_slice(&frame[HEADER_BYTES..]);
        transfer.received |= mask;
        if transfer.received == (1u16 << chunks) - 1 {
            let complete = self
                .transfers
                .remove(&key)
                .expect("completed transfer exists");
            self.buffered -= complete.bytes.len();
            return Ok(Outcome::Complete(complete.bytes));
        }
        Ok(Outcome::Pending)
    }
}
