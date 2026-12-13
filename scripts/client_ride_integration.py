"""Launch a real Forge client under Xvfb long enough to apply the rider mixin."""
import os
import re
import signal
import subprocess
import sys
import time
from pathlib import Path

path = Path('client-ride-integration.log')
with path.open('wb') as log:
    process = subprocess.Popen(['xvfb-run', '-a', './gradlew', 'runClient', '-PrideIntegration'], stdout=log,
                               stderr=subprocess.STDOUT, start_new_session=True)
    deadline = time.monotonic() + 420
    passed = False
    try:
        while time.monotonic() < deadline:
            log.flush()
            text = path.read_text(errors='replace')
            if 'SPACECRAFT_INTEGRATION_RESULT' in text:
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
    print('::error::Integrated-client rider diagnostic did not complete')
    sys.exit(1)
result = next(line for line in path.read_text(errors='replace').splitlines() if 'SPACECRAFT_INTEGRATION_RESULT' in line)
print('::notice::' + result.replace('%', '%25'))
rotation = float(re.search(r'rotation=([0-9.Ee+-]+)', result).group(1))
sent = int(re.search(r'sent=([0-9]+)', result).group(1))
if rotation < 0.05 or sent < 3:
    print('::error::Diagnostic did not establish both rider packets and body rotation')
    sys.exit(1)
