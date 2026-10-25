"""Run every integrated host Rust suite and the five shared Python fixture runners."""
import argparse
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--cargo', default='cargo')
parser.add_argument('--offline', action='store_true')
args = parser.parse_args()
for crate in ['core', 'simulator', 'domain', 'transport', 'native-bridge']:
    for operation in ['check', 'test']:
        command = [args.cargo, '+1.96.0', operation, '--locked', '--manifest-path', str(root / crate / 'Cargo.toml')]
        if args.offline:
            command.append('--offline')
        subprocess.run(command, cwd=root, check=True)
for name in ['runner', 'matching_runner', 'hazard_runner', 'claims_runner', 'attack_runner']:
    subprocess.run([sys.executable, str(root / 'test-vectors' / (name + '.py'))], cwd=root, check=True)
print('All integrated host checks passed. Android/device checks are separate.')
