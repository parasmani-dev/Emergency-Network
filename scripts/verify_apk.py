"""Check expected JNI architectures and ELF load alignment in a built debug APK."""
import argparse
import hashlib
from pathlib import Path
import struct
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('apk', type=Path)
args = parser.parse_args()
with zipfile.ZipFile(args.apk) as archive:
    for abi, machine in [('arm64-v8a', 183), ('x86_64', 62)]:
        name = f'lib/{abi}/libemergency_native.so'
        data = archive.read(name)
        assert data[:6] == b'\x7fELF\x02\x01', name
        assert struct.unpack_from('<H', data, 18)[0] == machine, name
        offset = struct.unpack_from('<Q', data, 32)[0]
        size, count = struct.unpack_from('<HH', data, 54)
        for index in range(count):
            entry = offset + index * size
            if struct.unpack_from('<I', data, entry)[0] == 1:
                file_offset, address = struct.unpack_from('<QQ', data, entry + 8)
                alignment = struct.unpack_from('<Q', data, entry + 48)[0]
                assert alignment >= 16384 and file_offset % 16384 == address % 16384, name
        print(abi, 'ELF architecture and 16-KiB load alignment PASS', len(data), 'bytes')
with args.apk.open('rb') as file:
    digest = hashlib.file_digest(file, 'sha256').hexdigest()
print('APK:', args.apk, 'bytes:', args.apk.stat().st_size, 'SHA256:', digest)
