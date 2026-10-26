"""Install and execute real Android instrumentation on an explicitly named device."""
import argparse
import json
from pathlib import Path
import re
import subprocess

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--serial', required=True)
parser.add_argument('--adb', default='adb')
parser.add_argument('--output', type=Path, required=True)
parser.add_argument('--test-class', help='Optional comma-separated Android test classes for a focused regression run')
parser.add_argument('--grant-notifications', action='store_true', help='Explicitly grant POST_NOTIFICATIONS on the selected test device (Android 13+)')
args = parser.parse_args()
base = [args.adb, '-s', args.serial]
for path in ['android/app/build/outputs/apk/debug/app-debug.apk', 'android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk']:
    subprocess.run(base + ['install', '-r', str(root / path)], check=True)
if args.grant_notifications:
    sdk = int(subprocess.check_output(base + ['shell', 'getprop', 'ro.build.version.sdk'], text=True).strip())
    if sdk >= 33:
        subprocess.run(base + ['shell', 'pm', 'grant', 'org.emergencynetwork.app.integrated', 'android.permission.POST_NOTIFICATIONS'], check=True)
command = base + ['shell', 'am', 'instrument', '-w', '-r']
if args.test_class:
    command += ['-e', 'class', args.test_class]
command += ['org.emergencynetwork.app.integrated.test/androidx.test.runner.AndroidJUnitRunner']
result = subprocess.run(command,
    capture_output=True, encoding='utf-8', errors='replace')
match = re.search(r'OK \((\d+) tests?\)', result.stdout)
passed = result.returncode == 0 and match is not None and 'FAILURES!!!' not in result.stdout and 'INSTRUMENTATION_FAILED' not in result.stdout
report = {'device':args.serial, 'status':'PASS' if passed else 'FAIL',
          'executed_tests':int(match.group(1)) if match else None,
          'test_class':args.test_class,
          'scope':'Actual Android JNI/interface/persistence checks; no BLE or physical responder verification.',
          'output':result.stdout, 'stderr':result.stderr}
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
print(result.stdout)
raise SystemExit(0 if passed else 1)
