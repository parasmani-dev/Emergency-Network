//! Emergency Network Domain Crate
//!
//! Pure domain logic, event types, structural validation, protocol invariants,
//! scarcity-aware matching, hazard-aware routing, claim parsing, grounded explanations,
//! trust evaluation, and abuse prevention policies for off-grid peer-to-peer emergency coordination.

#![no_std]

extern crate alloc;

pub mod abuse;
pub mod claims;
pub mod constants;
pub mod evidence;
pub mod explanations;
pub mod hazards;
pub mod invariants;
pub mod matching;
pub mod types;
pub mod validation;

pub use abuse::*;
pub use claims::*;
pub use constants::*;
pub use evidence::*;
pub use explanations::*;
pub use hazards::*;
pub use invariants::*;
pub use matching::*;
pub use types::*;
pub use validation::{validate_event_shape, ValidationError};
