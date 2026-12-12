"""Collect crate license metadata and included license files for the distributed binary."""
import json
import pathlib
import subprocess

metadata = json.loads(subprocess.check_output([
    'cargo', 'metadata', '--manifest-path', 'native/Cargo.toml', '--locked', '--format-version', '1'
], text=True))
out = pathlib.Path('stage/THIRD-PARTY-LICENSES.txt')
with out.open('w', encoding='utf-8') as report:
    report.write('Native Rust dependency license notices (including build dependencies):\n')
    for package in sorted(metadata['packages'], key=lambda p: (p['name'], p['version'])):
        if package['name'] == 'spacecraft_physics':
            continue
        report.write('\n' + '=' * 70 + '\n')
        report.write(f"{package['name']} {package['version']}\nSPDX: {package.get('license') or 'see license file'}\n")
        report.write(f"Source: {package.get('repository') or package.get('source') or 'unknown'}\n")
        root = pathlib.Path(package['manifest_path']).parent
        names = set(root.glob('LICENSE*')) | set(root.glob('COPYING*')) | set(root.glob('NOTICE*'))
        if package.get('license_file'):
            names.add(root / package['license_file'])
        for path in sorted(names):
            if path.is_file():
                report.write(f'\n--- {path.name} ---\n')
                report.write(path.read_text(encoding='utf-8', errors='replace'))
                report.write('\n')
