"""Inspect a frozen domain checkout without changing contributor-owned files."""
from __future__ import annotations
import argparse
import copy
import json
from pathlib import Path
import re
import subprocess

import jsonschema

def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-root", type=Path, required=True)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    root = args.source_root.resolve()
    schema = json.loads((root / "schemas/events.schema.json").read_text(encoding="utf-8"))
    jsonschema.Draft7Validator.check_schema(schema)
    validator = jsonschema.Draft7Validator(schema)
    constants = (root / "domain/src/constants.rs").read_text(encoding="utf-8")
    limit = int(re.search(r"MAX_ENVELOPE_BYTES: usize = (\d+)", constants).group(1))
    sizes = []
    for path in sorted((root / "test-vectors/valid").glob("*.json")):
        value = json.loads(path.read_text(encoding="utf-8"))
        size = len(json.dumps(value, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
        sizes.append({"file": path.name, "compact_utf8_json_bytes": size,
                      "schema_valid": validator.is_valid(value), "within_declared_envelope_bytes": size <= limit})
    sample = json.loads((root / "test-vectors/valid/valid_accept.json").read_text(encoding="utf-8"))
    version_probe = copy.deepcopy(sample)
    version_probe["protocol_version"] = "9.9.9"
    sequence_probe = copy.deepcopy(sample)
    sequence_probe["sequence_num"] = 2**64
    docs = (root / "docs/protocol.md").read_text(encoding="utf-8")
    examples = []
    for block in re.findall(r"```json\s*\n(.*?)```", docs, re.S):
        value = json.loads(block)
        if isinstance(value, dict) and "event_type" in value:
            examples.append({"event_type": value["event_type"], "schema_valid": validator.is_valid(value)})
    result = {
        "source_commit": subprocess.check_output(["git", "-C", str(root), "rev-parse", "HEAD"], text=True).strip(),
        "schema_dialect": schema.get("$schema"),
        "declared_max_review_envelope_bytes": limit,
        "valid_vector_sizes": sizes,
        "documented_full_event_examples": examples,
        "schema_accepts_unknown_protocol_version_9_9_9": validator.is_valid(version_probe),
        "schema_accepts_sequence_2_to_64": validator.is_valid(sequence_probe),
        "scope": "Shape/size probes only. JSON compaction here is not a signing canonicalization standard. No runtime lifecycle, signatures or Android compatibility is verified.",
    }
    output = json.dumps(result, ensure_ascii=True, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(output, encoding="utf-8")
    print(output)

if __name__ == "__main__":
    main()
