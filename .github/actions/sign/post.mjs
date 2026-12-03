// The post step of the signing action (spec sign-javascript-action M6): it only removes the dev keystore, also after a
// failure or a cancellation. Importing sign.mjs runs none of its phases.
import { post } from './sign.mjs';

process.exitCode = post({ env: process.env });
