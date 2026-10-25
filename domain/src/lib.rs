//! Emergency Network Domain Crate
//!
//! Pure domain logic, event types, structural validation, and protocol invariants
//! for off-grid peer-to-peer emergency coordination.

#![no_std]

extern crate alloc;

pub mod constants;
pub mod invariants;
pub mod types;
pub mod validation;

pub use constants::*;
pub use invariants::*;
pub use types::*;
pub use validation::{validate_event_shape, ValidationError};
