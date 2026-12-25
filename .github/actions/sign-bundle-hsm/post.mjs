// The post step of the Cloud HSM signing action (spec cloud-hsm-signing T4): it only removes $RUNNER_TEMP/kmsp11/, the
// library and its configuration, also after a failure or a cancellation, and loads no code of sign-bundle-hsm.mjs.
import { rmSync } from 'node:fs';
import { join } from 'node:path';

rmSync(join(process.env.RUNNER_TEMP, 'kmsp11'), { recursive: true, force: true });
console.log('libkmsp11 and its configuration removed, if there were any.');
