//! Emergency Network Domain Crate
//!
//! Pure domain logic, event types, structural validation, protocol invariants,
//! scarcity-aware matching, and hazard-aware routing for off-grid peer-to-peer emergency coordination.

#![no_std]

extern crate alloc;

pub mod constants;
pub mod hazards;
pub mod invariants;
pub mod matching;
pub mod types;
pub mod validation;

pub use constants::*;
pub use hazards::*;
pub use invariants::*;
pub use matching::*;
pub use types::*;
pub use validation::{validate_event_shape, ValidationError};
