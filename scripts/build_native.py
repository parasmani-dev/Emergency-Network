"""Build the pinned Rust JNI library for Android ARM64 phones and x86_64 emulators."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys


def main():
    root = Path(__file__).resolve().parents[1]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--ndk', type=Path, default=os.environ.get('ANDROID_NDK_HOME'))
    parser.add_argument('--cargo', default='cargo')
    parser.add_argument('--offline', action='store_true')
    args = parser.parse_args()
    ndk = args.ndk or root / '.local/native-toolchain/android-ndk-r28c'
    properties = (ndk / 'source.properties').read_text(encoding='utf-8')
    if '28.2.13676358' not in properties:
        parser.error('Expected NDK 28.2.13676358 (r28c)')
    host = 'windows-x86_64' if sys.platform == 'win32' else 'linux-x86_64'
    executable = '.exe' if sys.platform == 'win32' else ''
    compiler = ndk / 'toolchains/llvm/prebuilt' / host / 'bin' / ('clang' + executable)
    archiver = compiler.with_name('llvm-ar' + executable)
    if not compiler.is_file() or not archiver.is_file():
        parser.error('NDK compiler/archiver missing')
    for target, abi in [('aarch64-linux-android', 'arm64-v8a'), ('x86_64-linux-android', 'x86_64')]:
        environment = os.environ.copy()
        prefix = 'CARGO_TARGET_' + target.upper().replace('-', '_')
        environment[prefix + '_LINKER'] = str(compiler)
        environment[prefix + '_RUSTFLAGS'] = '-C link-arg=--target=' + target + '26 -C link-arg=-Wl,-z,max-page-size=16384'
        environment['AR_' + target.replace('-', '_')] = str(archiver)
        command = [args.cargo, '+1.96.0', 'build', '--locked', '--release', '--manifest-path', str(root / 'native-bridge/Cargo.toml'), '--target', target]
        if args.offline:
            command.append('--offline')
        subprocess.run(command, env=environment, check=True)
        source = root / 'native-bridge/target' / target / 'release/libemergency_native.so'
        if source.read_bytes()[:4] != b'\x7fELF':
            raise RuntimeError('Native output is not ELF')
        destination = root / 'android/app/build/rustJniLibs' / abi
        destination.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, destination / source.name)
        print('Packaged native library:', abi, flush=True)


if __name__ == '__main__':
    main()
