const { execFileSync } = require('node:child_process');

try {
  const devices = execFileSync('adb', ['devices'], { encoding: 'utf8' });
  for (const line of devices.split(/\r?\n/)) {
    const match = /^(\S+)\s+device\s*$/.exec(line);
    if (!match || match[1].startsWith('emulator-') || match[1].includes(':')) continue;
    const serial = match[1];
    for (const [devicePort, hostPort] of [[8080, 80], [8081, 8081]]) {
      execFileSync('adb', ['-s', serial, 'reverse', `tcp:${devicePort}`, `tcp:${hostPort}`], { stdio: 'inherit' });
    }
  }
} catch (error) {
  console.warn('CashRoute USB forwarding could not start. Wi-Fi development can still use the Metro host.', error.message);
}
