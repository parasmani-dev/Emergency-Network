"""Differentially execute JSON schema and Rust validation on identical review JSON.

Requires jsonschema (integration/contract-audit/requirements.txt) and cached Rust
dependencies. Reports divergences; does not modify production source or claim a
canonical signing encoding. Exit 1 means mismatches, 2 means harness/build error.
"""
import argparse
import copy
import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

import jsonschema


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source-root', required=True, type=Path)
    parser.add_argument('--expected-sha', required=True)
    parser.add_argument('--cargo', default='cargo')
    parser.add_argument('--toolchain', default='1.96.0')
    parser.add_argument('--output', required=True, type=Path)
    args = parser.parse_args()
    root = args.source_root.resolve()
    sha = subprocess.check_output(['git', '-C', str(root), 'rev-parse', 'HEAD'], text=True).strip()
    if sha != args.expected_sha:
        parser.error('HEAD differs from the requested full SHA')
    if subprocess.check_output(['git', '-C', str(root), 'status', '--porcelain', '--untracked-files=no'], text=True).strip():
        parser.error('source has tracked changes')
    schema = json.loads((root / 'schemas/events.schema.json').read_text(encoding='utf-8'))
    jsonschema.Draft7Validator.check_schema(schema)
    validator = jsonschema.Draft7Validator(schema)
    constants = (root / 'domain/src/constants.rs').read_text(encoding='utf-8')
    ceiling = int(re.search(r'MAX_ENVELOPE_BYTES: usize = (\d+)', constants).group(1))
    cases = []

    def add(name, event, expected=None):
        raw = json.dumps(event, ensure_ascii=False, separators=(',', ':'))
        errors = sorted(str(e.message) for e in validator.iter_errors(event))
        if len(raw.encode('utf-8')) > ceiling:
            errors.append('envelope byte ceiling exceeded')
        cases.append({'name': name, 'raw': raw, 'schema_accepted': not errors,
                      'schema_errors': errors, 'fixture_expected': expected})

    for category, expected in [('valid', True), ('invalid', False)]:
        for path in sorted((root / 'test-vectors' / category).glob('*.json')):
            add(f'{category}/{path.name}', json.loads(path.read_text(encoding='utf-8')), expected)
    base = json.loads((root / 'test-vectors/valid/valid_incident_report.json').read_text(encoding='utf-8'))
    mutations = [
        ('extra_envelope_field', ['extra'], True),
        ('extra_time_field', ['time_record', 'extra'], True),
        ('extra_payload_field', ['payload', 'extra'], True),
        ('version_unknown', ['protocol_version'], '9.9.9'),
        ('sequence_max', ['sequence_num'], 2**63 - 1),
        ('sequence_over_max', ['sequence_num'], 2**63),
        ('sequence_over_u64', ['sequence_num'], 2**64),
        ('sequence_float', ['sequence_num'], 1.5),
        ('sequence_integral_float', ['sequence_num'], 1.0),
        ('uppercase_pubkey', ['sender_pubkey'], 'AB' * 32),
        ('uppercase_uuid', ['event_id'], 'ABCDEFAB-AAAA-4AAA-8AAA-ABCDEFABCDEF'),
        ('negative_monotonic', ['time_record', 'monotonic_ms'], -1),
        ('unknown_clock_uncertainty', ['time_record', 'uncertainty_ms'], None),
        ('unknown_clock_epoch', ['time_record', 'approx_epoch_ms'], None),
    ]
    for name, path, value in mutations:
        event = copy.deepcopy(base)
        parent = event
        for key in path[:-1]:
            parent = parent[key]
        parent[path[-1]] = value
        add('mutation/' + name, event)
    # Missing required fields probes also exercise Rust defaults/Option handling.
    for key in list(base):
        event = copy.deepcopy(base)
        del event[key]
        add('missing/' + key, event)
    scratch = Path(__file__).resolve().parents[1] / '.local/qa-harnesses'
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='parity-', dir=scratch) as directory:
        harness = Path(directory)
        if harness.resolve().parent != scratch.resolve():
            raise RuntimeError('harness escaped scratch directory')
        (harness / 'src').mkdir()
        shutil.copyfile(Path(__file__).with_name('contract_probe.rs'), harness / 'src/main.rs')
        (harness / 'Cargo.toml').write_text(
            '[package]\nname="contract-parity-probe"\nversion="0.1.0"\nedition="2021"\n'
            '[dependencies]\nserde_json="1.0"\nemergency-network-domain={path='
            + json.dumps((root / 'domain').as_posix()) + '}\n', encoding='utf-8')
        command = [args.cargo, '+' + args.toolchain, 'run', '--quiet', '--offline', '--manifest-path', str(harness / 'Cargo.toml')]
        result = subprocess.run(command, input='\n'.join(json.dumps({'name': c['name'], 'raw': c['raw']}) for c in cases) + '\n',
                                encoding='utf-8', stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    report = {'source_commit': sha, 'review_byte_ceiling': ceiling,
              'scope': 'JSON review validation only; not signature, lifecycle, Android or radio verification.',
              'compiler_stderr': result.stderr, 'command': command}
    if result.returncode:
        report.update(status='BUILD_OR_HARNESS_ERROR', exit_code=result.returncode)
        code = 2
    else:
        outputs = [json.loads(line) for line in result.stdout.splitlines()]
        if [o['name'] for o in outputs] != [c['name'] for c in cases]:
            raise RuntimeError('Rust results do not match submitted corpus')
        for case, output in zip(cases, outputs):
            case.update(rust_accepted=output['accepted'], rust_error=output['error'])
            case['parity'] = case['schema_accepted'] == output['accepted']
            del case['raw']
        mismatches = [c['name'] for c in cases if not c['parity']]
        unexpected = [c['name'] for c in cases if c['fixture_expected'] is not None
                      and (c['schema_accepted'] != c['fixture_expected'] or c['rust_accepted'] != c['fixture_expected'])]
        report.update(status='NEEDS_FIX' if mismatches or unexpected else 'PASS', cases=cases,
                      total=len(cases), mismatch_names=mismatches, fixture_expectation_failures=unexpected)
        code = 1 if mismatches or unexpected else 0
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({k: v for k, v in report.items() if k not in ['cases', 'compiler_stderr', 'command']}, indent=2))
    return code


if __name__ == '__main__':
    raise SystemExit(main())
