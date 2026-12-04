// The post step of the signing action (spec sign-javascript-action M6): it only removes the dev keystore, also after a
// failure or a cancellation, and loads no code of sign.mjs.
import { rmSync } from 'node:fs';
import { join } from 'node:path';

rmSync(join(process.env.RUNNER_TEMP, 'keltkey-dev.jks'), { force: true });
console.log('Dev keystore removed, if there was one.');
