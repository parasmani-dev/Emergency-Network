"""Compile independent Rust checks against a fixed, clean domain checkout.

Writes only to a temporary harness and --output, never to the domain checkout.
Exit 0 means checks passed; 1 means compilation/tests failed; 2 means invalid setup.
"""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source-root', type=Path, required=True)
    parser.add_argument('--expected-sha', required=True)
    parser.add_argument('--cargo', default='cargo')
    parser.add_argument('--toolchain', default='1.96.0')
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--suite', choices=['adversarial', 'triage'], default='adversarial')
    args = parser.parse_args()
    root = args.source_root.resolve()
    sha = subprocess.check_output(['git', '-C', str(root), 'rev-parse', 'HEAD'], text=True).strip()
    if sha != args.expected_sha:
        parser.error('HEAD differs from the requested full commit SHA')
    if subprocess.check_output(['git', '-C', str(root), 'status', '--porcelain', '--untracked-files=no'], text=True).strip():
        parser.error('tracked source changes would invalidate fixed-commit review')
    scratch = Path(__file__).resolve().parents[1] / '.local' / 'qa-harnesses'
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='domain-', dir=scratch) as directory:
        harness = Path(directory)
        if harness.resolve().parent != scratch.resolve():
            raise RuntimeError('Harness escaped the intended scratch directory')
        (harness / 'tests').mkdir()
        suite_file = 'domain_adversarial.rs' if args.suite == 'adversarial' else 'triage_adversarial.rs'
        shutil.copyfile(Path(__file__).with_name(suite_file), harness / 'tests/adversarial.rs')
        dependency = json.dumps((root / 'domain').as_posix())
        (harness / 'Cargo.toml').write_text(
            '[package]\nname="independent-domain-qa"\nversion="0.1.0"\nedition="2021"\n'
            '[dependencies]\nemergency-network-domain={path=' + dependency + '}\n', encoding='utf-8')
        command = [args.cargo, '+' + args.toolchain, 'test', '--offline', '--manifest-path', str(harness / 'Cargo.toml')]
        result = subprocess.run(command, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    report = {'source_commit': sha, 'suite': args.suite, 'command': command, 'exit_code': result.returncode,
              'status': 'PASS' if result.returncode == 0 else 'NEEDS_FIX',
              'scope': 'Independent Rust domain checks only. Failed compilation means no tests ran. No radio, Android, energy or end-to-end verification.',
              'output': result.stdout}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    print(result.stdout)
    print('Result:', report['status'], 'Source:', sha)
    return 0 if result.returncode == 0 else 1


if __name__ == '__main__':
    raise SystemExit(main())
