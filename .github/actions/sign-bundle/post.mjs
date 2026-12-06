// The post step of the bundle signing action (spec play-release-build T12): it only removes the upload keystore, also
// after a failure or a cancellation, and loads no code of sign-bundle.mjs.
import { rmSync } from 'node:fs';
import { join } from 'node:path';

rmSync(join(process.env.RUNNER_TEMP, 'play-upload.p12'), { force: true });
console.log('Upload keystore removed, if there was one.');
