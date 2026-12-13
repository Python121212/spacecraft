"""Launch a real Forge client under Xvfb long enough to apply the rider mixin."""
import os
import signal
import subprocess
import sys
import time
from pathlib import Path

path = Path('client-smoke.log')
with path.open('wb') as log:
    process = subprocess.Popen(['xvfb-run', '-a', './gradlew', 'runClient'], stdout=log,
                               stderr=subprocess.STDOUT, start_new_session=True)
    deadline = time.monotonic() + 180
    passed = False
    try:
        while time.monotonic() < deadline:
            log.flush()
            text = path.read_text(errors='replace')
            if 'SPACECRAFT_CLIENT_MIXIN_LOADED' in text:
                passed = True
                break
            if process.poll() is not None:
                break
            time.sleep(2)
    finally:
        if process.poll() is None:
            os.killpg(process.pid, signal.SIGTERM)
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                os.killpg(process.pid, signal.SIGKILL)
                process.wait()

if not passed:
    for line in path.read_text(errors='replace').splitlines()[-100:]:
        if any(word in line.lower() for word in ('error', 'exception', 'failed', 'crash', 'mixin')):
            print('::error::' + line.replace('%', '%25').replace('\r', '%0D'))
    print('::error::Forge client did not reach the rider mixin startup check')
    sys.exit(1)
print('Forge client loaded LocalPlayer with the rider mixin')
