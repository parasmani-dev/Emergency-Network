use emergency_network_domain::*;

fn create_sample_graph() -> SyntheticGraph {
    SyntheticGraph {
        nodes: vec![
            GraphNode {
                id: "node_A".into(),
                location: LocationEstimate {
                    latitude: 28.6139,
                    longitude: 77.2090,
                    uncertainty_radius_m: 5.0,
                    elevation_m: None,
                    source: LocationSource::GpsRaw,
                },
            },
            GraphNode {
                id: "node_B".into(),
                location: LocationEstimate {
                    latitude: 28.6180,
                    longitude: 77.2090,
                    uncertainty_radius_m: 5.0,
                    elevation_m: None,
                    source: LocationSource::GpsRaw,
                },
            },
            GraphNode {
                id: "node_C".into(),
                location: LocationEstimate {
                    latitude: 28.6160,
                    longitude: 77.2150,
                    uncertainty_radius_m: 5.0,
                    elevation_m: None,
                    source: LocationSource::GpsRaw,
                },
            },
        ],
        edges: vec![
            // Direct edge A -> B
            GraphEdge {
                id: "edge_A_B".into(),
                from_node: "node_A".into(),
                to_node: "node_B".into(),
                distance_m: 450.0,
            },
            // Detour A -> C -> B
            GraphEdge {
                id: "edge_A_C".into(),
                from_node: "node_A".into(),
                to_node: "node_C".into(),
                distance_m: 650.0,
            },
            GraphEdge {
                id: "edge_C_B".into(),
                from_node: "node_C".into(),
                to_node: "node_B".into(),
                distance_m: 650.0,
            },
        ],
    }
}

#[test]
fn test_worsening_flood_blocks_foot_responder() {
    let graph = create_sample_graph();
    let flood_hazard = HazardObservation {
        hazard_id: "11111111-9999-4111-8111-111111111111".into(),
        hazard_type: HazardType::FloodWater,
        severity: HazardSeverity::ImpassableOnFoot,
        center_location: LocationEstimate {
            latitude: 28.6160,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        radius_meters: 100.0,
        reported_monotonic_ms: 50000,
        reporter_pubkey: "1111111111111111111111111111111111111111111111111111111111111111".into(),
        corroborations: vec![],
        is_all_clear: false,
    };

    // Foot responder without boat
    let capabilities_foot = vec!["FIRST_AID".into()];

    // Direct edge A_B is blocked by flood; Detour A_C_B is clear!
    let result = evaluate_route(
        "99999999-aaaa-4999-8999-999999999999",
        "node_A",
        "node_B",
        &graph,
        &[flood_hazard],
        &capabilities_foot,
    );

    assert_eq!(result.decision.decision_type, RouteDecisionType::SafeToProceed);
    // Should choose detour path A_C and C_B
    assert_eq!(result.decision.edge_path, Some(vec!["edge_A_C".into(), "edge_C_B".into()]));
}

#[test]
fn test_all_routes_blocked_returns_hold() {
    let graph = create_sample_graph();
    // Flood blocking A_B
    let flood_ab = HazardObservation {
        hazard_id: "11111111-9999-4111-8111-111111111111".into(),
        hazard_type: HazardType::FloodWater,
        severity: HazardSeverity::ImpassableOnFoot,
        center_location: LocationEstimate {
            latitude: 28.6160,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        radius_meters: 100.0,
        reported_monotonic_ms: 50000,
        reporter_pubkey: "1111111111111111111111111111111111111111111111111111111111111111".into(),
        corroborations: vec![],
        is_all_clear: false,
    };
    // Downed power line blocking detour A_C
    let power_line_ac = HazardObservation {
        hazard_id: "22222222-9999-4222-8222-222222222222".into(),
        hazard_type: HazardType::DownedPowerLine,
        severity: HazardSeverity::TotalDestruction,
        center_location: LocationEstimate {
            latitude: 28.6150,
            longitude: 77.2120,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        radius_meters: 150.0,
        reported_monotonic_ms: 51000,
        reporter_pubkey: "2222222222222222222222222222222222222222222222222222222222222222".into(),
        corroborations: vec![],
        is_all_clear: false,
    };

    let capabilities_foot = vec!["FIRST_AID".into()];

    let result = evaluate_route(
        "88888888-aaaa-4888-8888-888888888888",
        "node_A",
        "node_B",
        &graph,
        &[flood_ab, power_line_ac],
        &capabilities_foot,
    );

    assert_eq!(result.decision.decision_type, RouteDecisionType::HoldHazardBlocked);
}

#[test]
fn test_uncorroborated_all_clear_triggers_uncertainty() {
    let graph = create_sample_graph();
    let uncorroborated_clear = HazardObservation {
        hazard_id: "11111111-9999-4111-8111-111111111111".into(),
        hazard_type: HazardType::FloodWater,
        severity: HazardSeverity::ImpassableOnFoot,
        center_location: LocationEstimate {
            latitude: 28.6160,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        radius_meters: 100.0,
        reported_monotonic_ms: 60000,
        reporter_pubkey: "9999999999999999999999999999999999999999999999999999999999999999".into(), // Stranger key!
        corroborations: vec![], // 0 corroborations
        is_all_clear: true,
    };

    // Detour also blocked
    let power_line_ac = HazardObservation {
        hazard_id: "22222222-9999-4222-8222-222222222222".into(),
        hazard_type: HazardType::DownedPowerLine,
        severity: HazardSeverity::TotalDestruction,
        center_location: LocationEstimate {
            latitude: 28.6150,
            longitude: 77.2120,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        radius_meters: 150.0,
        reported_monotonic_ms: 51000,
        reporter_pubkey: "2222222222222222222222222222222222222222222222222222222222222222".into(),
        corroborations: vec![],
        is_all_clear: false,
    };

    let result = evaluate_route(
        "77777777-aaaa-4777-8777-777777777777",
        "node_A",
        "node_B",
        &graph,
        &[uncorroborated_clear, power_line_ac],
        &["FIRST_AID".into()],
    );

    assert_eq!(result.decision.decision_type, RouteDecisionType::UncertainPassability);
}

#[test]
fn test_boat_capability_traverses_flooded_path() {
    let graph = create_sample_graph();
    let flood_ab = HazardObservation {
        hazard_id: "11111111-9999-4111-8111-111111111111".into(),
        hazard_type: HazardType::FloodWater,
        severity: HazardSeverity::ImpassableOnFoot,
        center_location: LocationEstimate {
            latitude: 28.6160,
            longitude: 77.2090,
            uncertainty_radius_m: 10.0,
            elevation_m: None,
            source: LocationSource::GpsRaw,
        },
        radius_meters: 100.0,
        reported_monotonic_ms: 50000,
        reporter_pubkey: "1111111111111111111111111111111111111111111111111111111111111111".into(),
        corroborations: vec![],
        is_all_clear: false,
    };

    let boat_caps = vec!["FIRST_AID".into(), "BOAT_TRANSPORT".into()];

    let result = evaluate_route(
        "66666666-aaaa-4666-8666-666666666666",
        "node_A",
        "node_B",
        &graph,
        &[flood_ab],
        &boat_caps,
    );

    assert_eq!(result.decision.decision_type, RouteDecisionType::SafeToProceed);
    assert_eq!(result.decision.edge_path, Some(vec!["edge_A_B".into()]));
    assert!(result.decision.warnings.iter().any(|w| w.contains("BOAT_TRANSPORT")));
}
