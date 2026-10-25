//! Deterministic byte-link test harness. Not BLE or a dispatcher.
//!
//! Nodes only inspect their own message stores. The environment controls links,
//! delivery faults and time. No domain types are imported or invented here.
#![forbid(unsafe_code)]

use emergency_platform_core::{
    Error, InsertOutcome, Limits, MessageStore, decode_test_frame, encode_test_frame,
};
use std::collections::{BTreeMap, BTreeSet};

#[derive(Clone, Copy, Debug)]
pub struct Config {
    pub limits: Limits,
    pub max_pending: usize,
    pub max_transmissions_per_round: usize,
    pub drop_every: Option<u64>,
    pub duplicate_every: Option<u64>,
    pub max_delay_rounds: u64,
    pub seed: u64,
}

#[derive(Clone, Debug, Default, Eq, PartialEq)]
pub struct Metrics {
    pub transmissions: u64,
    pub link_drops: u64,
    pub queue_drops: u64,
    pub delivered_new: u64,
    pub duplicate_receipts: u64,
    pub rejected_receipts: u64,
    pub disconnected_drops: u64,
    pub pending_peak: usize,
    pub wire_bytes: u64,
}

struct Delivery {
    from: u64,
    to: u64,
    due: u64,
    frame: Vec<u8>,
}

pub struct Network {
    config: Config,
    nodes: BTreeMap<u64, MessageStore>,
    links: BTreeSet<(u64, u64)>,
    pending: Vec<Delivery>,
    round: u64,
    random: u64,
    schedule_cursor: usize,
    metrics: Metrics,
}

impl Network {
    pub fn new(config: Config) -> Result<Self, Error> {
        MessageStore::new(config.limits)?;
        if config.max_pending == 0
            || config.max_transmissions_per_round == 0
            || config.drop_every == Some(0)
            || config.duplicate_every == Some(0)
            || config.max_delay_rounds == u64::MAX
        {
            return Err(Error::InvalidLimits);
        }
        Ok(Self {
            config,
            nodes: BTreeMap::new(),
            links: BTreeSet::new(),
            pending: Vec::new(),
            round: 0,
            random: config.seed,
            schedule_cursor: 0,
            metrics: Metrics::default(),
        })
    }

    pub fn add_node(&mut self, id: u64) -> Result<(), Error> {
        if self.nodes.contains_key(&id) {
            return Err(Error::ConflictingId(id));
        }
        self.nodes
            .insert(id, MessageStore::new(self.config.limits)?);
        Ok(())
    }
    pub fn connect(&mut self, a: u64, b: u64) -> Result<(), Error> {
        if a == b || !self.nodes.contains_key(&a) || !self.nodes.contains_key(&b) {
            return Err(Error::InvalidFrame);
        }
        self.links.insert((a, b));
        self.links.insert((b, a));
        Ok(())
    }
    pub fn disconnect(&mut self, a: u64, b: u64) {
        self.links.remove(&(a, b));
        self.links.remove(&(b, a));
        let before = self.pending.len();
        self.pending
            .retain(|d| !((d.from == a && d.to == b) || (d.from == b && d.to == a)));
        self.metrics.disconnected_drops += (before - self.pending.len()) as u64;
    }
    pub fn inject(&mut self, node: u64, id: u64, body: &[u8]) -> Result<InsertOutcome, Error> {
        self.nodes
            .get_mut(&node)
            .ok_or(Error::InvalidFrame)?
            .insert(id, body)
    }
    pub fn message(&self, node: u64, id: u64) -> Option<&[u8]> {
        self.nodes.get(&node)?.get(id)
    }
    pub fn metrics(&self) -> &Metrics {
        &self.metrics
    }
    pub fn pending_len(&self) -> usize {
        self.pending.len()
    }

    fn next_random(&mut self) -> u64 {
        self.random = self
            .random
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        self.random
    }
    fn queue(&mut self, from: u64, to: u64, frame: Vec<u8>) {
        if self.pending.len() >= self.config.max_pending {
            self.metrics.queue_drops += 1;
            return;
        }
        let delay = self.next_random() % (self.config.max_delay_rounds + 1);
        self.pending.push(Delivery {
            from,
            to,
            due: self.round.saturating_add(delay),
            frame,
        });
        self.metrics.pending_peak = self.metrics.pending_peak.max(self.pending.len());
    }

    pub fn step(&mut self) -> Result<(), Error> {
        // Gather bounded outbound frames from each source's OWN local snapshot.
        // Do not inspect destination stores to infer delivery or suppress traffic.
        let total = self.links.iter().try_fold(0_usize, |sum, (from, _)| {
            sum.checked_add(self.nodes[from].len())
                .ok_or(Error::Capacity)
        })?;
        let mut outbound = Vec::new();
        if total > 0 {
            let start = self.schedule_cursor % total;
            let budget = self.config.max_transmissions_per_round.min(total);
            // Rotate through source/link pairs rather than starving later links
            // whenever a low budget is filled by the first source repeatedly.
            for pass in 0..2 {
                let mut index = 0;
                for &(from, to) in &self.links {
                    for (id, body) in self.nodes[&from].iter() {
                        let selected = if pass == 0 {
                            index >= start
                        } else {
                            index < start
                        };
                        if selected && outbound.len() < budget {
                            outbound.push((
                                from,
                                to,
                                encode_test_frame(id, body, self.config.limits.max_payload_bytes)?,
                            ));
                        }
                        index += 1;
                    }
                }
            }
            self.schedule_cursor = if budget >= total - start {
                budget - (total - start)
            } else {
                start + budget
            };
        }
        for (from, to, frame) in outbound {
            self.metrics.transmissions += 1;
            self.metrics.wire_bytes += frame.len() as u64;
            let attempt = self.metrics.transmissions;
            if self
                .config
                .drop_every
                .is_some_and(|n| attempt.is_multiple_of(n))
            {
                self.metrics.link_drops += 1;
                continue;
            }
            if self
                .config
                .duplicate_every
                .is_some_and(|n| attempt.is_multiple_of(n))
            {
                self.queue(from, to, frame.clone());
            }
            self.queue(from, to, frame);
        }
        let mut waiting = Vec::new();
        // Reverse iteration models out-of-order delivery when deadlines tie.
        let pending = std::mem::take(&mut self.pending);
        for delivery in pending.into_iter().rev() {
            if delivery.due > self.round {
                waiting.push(delivery);
                continue;
            }
            if !self.links.contains(&(delivery.from, delivery.to)) {
                self.metrics.disconnected_drops += 1;
                continue;
            }
            match decode_test_frame(&delivery.frame, self.config.limits.max_payload_bytes).and_then(
                |(id, body)| {
                    self.nodes
                        .get_mut(&delivery.to)
                        .ok_or(Error::InvalidFrame)?
                        .insert(id, body)
                },
            ) {
                Ok(InsertOutcome::Inserted) => self.metrics.delivered_new += 1,
                Ok(InsertOutcome::Duplicate) => self.metrics.duplicate_receipts += 1,
                Err(_) => self.metrics.rejected_receipts += 1,
            }
        }
        self.pending = waiting;
        self.round = self.round.saturating_add(1);
        Ok(())
    }

    pub fn run(&mut self, rounds: usize) -> Result<(), Error> {
        for _ in 0..rounds {
            self.step()?;
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn config() -> Config {
        Config {
            limits: Limits {
                max_messages: 8,
                max_payload_bytes: 128,
                max_total_payload_bytes: 512,
            },
            max_pending: 64,
            max_transmissions_per_round: 32,
            drop_every: None,
            duplicate_every: None,
            max_delay_rounds: 0,
            seed: 12345,
        }
    }
    fn chain(c: Config) -> Network {
        let mut net = Network::new(c).unwrap();
        for id in [1, 2, 3] {
            net.add_node(id).unwrap();
        }
        net.connect(1, 2).unwrap();
        net.connect(2, 3).unwrap();
        net
    }
    #[test]
    fn two_hop_delivery_requires_separate_local_receive_and_forward_rounds() {
        let mut net = chain(config());
        net.inject(1, 9, b"raw untrusted fragment").unwrap();
        net.step().unwrap();
        assert!(net.message(2, 9).is_some());
        assert!(net.message(3, 9).is_none()); // No shared central store or instantaneous two-hop read.
        net.step().unwrap();
        assert_eq!(
            net.message(3, 9),
            Some(b"raw untrusted fragment".as_slice())
        );
    }
    #[test]
    fn isolated_island_receives_nothing_until_reconnection() {
        let mut net = chain(config());
        net.disconnect(2, 3);
        net.inject(1, 9, b"help").unwrap();
        net.run(4).unwrap();
        assert!(net.message(3, 9).is_none());
        net.connect(2, 3).unwrap();
        net.run(2).unwrap();
        assert_eq!(net.message(3, 9), Some(b"help".as_slice()));
    }
    #[test]
    fn two_islands_preserve_both_independent_messages_after_rejoin() {
        let mut net = chain(config());
        net.disconnect(2, 3);
        net.inject(1, 10, b"assignment A - opaque test data")
            .unwrap();
        net.inject(3, 11, b"assignment B - opaque test data")
            .unwrap();
        net.run(2).unwrap();
        net.connect(2, 3).unwrap();
        net.run(4).unwrap();
        for node in [1, 2, 3] {
            assert!(net.message(node, 10).is_some());
            assert!(net.message(node, 11).is_some());
        }
        // Preserving bytes is NOT dispatch conflict reconciliation.
    }
    #[test]
    fn loss_duplicates_and_delay_are_reproducible_for_same_seed() {
        let c = Config {
            drop_every: Some(5),
            duplicate_every: Some(3),
            max_delay_rounds: 3,
            ..config()
        };
        let mut a = chain(c);
        let mut b = chain(c);
        for net in [&mut a, &mut b] {
            net.inject(1, 9, b"help").unwrap();
            net.run(30).unwrap();
        }
        assert_eq!(a.metrics(), b.metrics());
        assert_eq!(a.message(3, 9), Some(b"help".as_slice()));
        assert!(a.metrics().link_drops > 0 && a.metrics().duplicate_receipts > 0);
    }
    #[test]
    fn total_link_loss_never_fabricates_delivery() {
        let mut net = chain(Config {
            drop_every: Some(1),
            ..config()
        });
        net.inject(1, 9, b"help").unwrap();
        net.run(10).unwrap();
        assert!(net.message(2, 9).is_none() && net.message(3, 9).is_none());
        assert_eq!(net.metrics().delivered_new, 0);
    }
    #[test]
    fn delayed_frames_are_dropped_when_link_breaks() {
        let mut net = chain(Config {
            max_delay_rounds: 20,
            ..config()
        });
        net.inject(1, 9, b"help").unwrap();
        net.step().unwrap();
        net.disconnect(1, 2);
        net.run(30).unwrap();
        assert!(net.message(3, 9).is_none());
        assert!(net.metrics().disconnected_drops > 0);
    }
    #[test]
    fn pending_queue_is_bounded_under_duplicate_flood() {
        let mut net = chain(Config {
            max_pending: 2,
            duplicate_every: Some(1),
            max_delay_rounds: 20,
            ..config()
        });
        for id in 1..=8 {
            net.inject(1, id, b"x").unwrap();
        }
        net.run(30).unwrap();
        assert!(net.pending_len() <= 2 && net.metrics().pending_peak <= 2);
        assert!(net.metrics().queue_drops > 0);
    }
    #[test]
    fn destination_conflict_does_not_replace_original_bytes() {
        let mut net = chain(config());
        net.inject(1, 7, b"first").unwrap();
        net.inject(2, 7, b"conflicting").unwrap();
        net.run(2).unwrap();
        assert_eq!(net.message(1, 7), Some(b"first".as_slice()));
        assert_eq!(net.message(2, 7), Some(b"conflicting".as_slice()));
        assert!(net.metrics().rejected_receipts > 0);
    }
    #[test]
    fn one_frame_budget_does_not_starve_later_links_forever() {
        let mut net = chain(Config {
            max_transmissions_per_round: 1,
            ..config()
        });
        net.inject(1, 9, b"help").unwrap();
        net.run(12).unwrap();
        assert_eq!(net.message(3, 9), Some(b"help".as_slice()));
    }
}
