// Tests of the Cloud HSM signing action (spec cloud-hsm-signing T13, design §12.3, variant A; certificate-by-state
// design §10.1): the pure functions, and
// run() and both entry files with stub tools and a fake fetch, so no test needs Google Cloud or the network.
// Run with: node --test .github/actions/sign-bundle-hsm/sign-bundle-hsm.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { X509Certificate, constants, createHash, generateKeyPairSync, privateEncrypt, sign } from 'node:crypto';
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, statSync,
  writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  LIBKMSP11_SHA256, LIBKMSP11_URL, certificateAnnotation, certificateDer, certificateState, childEnv, cnCell, codeCell, command, der, derInteger, derLength,
  derOid, derTime, escapeData, isAppId, isBlank, isKey, isKeyRing, isVersionCode, isVersionName, jarVerified,
  listEntries, pemBlocks, renderCertificateSummary, renderSummary, run, serialNumber, subjectCn, tbsCertificate,
  uploadCertificate, validity,
} from './sign-bundle-hsm.mjs';

const MODULE = fileURLToPath(new URL('./sign-bundle-hsm.mjs', import.meta.url));
const POST = fileURLToPath(new URL('./post.mjs', import.meta.url));

// The HSM key and another key, RSA 4096 as in Cloud HSM; their certificates are made with the module's own DER code
// and checked with X509Certificate.
const HSM_KEY = generateKeyPairSync('rsa', { modulusLength: 4096 });
const OTHER_KEY = generateKeyPairSync('rsa', { modulusLength: 4096 });

function makeCertificate({ publicKey, privateKey }, cn) {
  const { notBefore, notAfter } = validity(new Date('2026-12-25T10:00:00Z'));
  const tbs = tbsCertificate({ serial: serialNumber(), cn, notBefore, notAfter, publicKey });
  return new X509Certificate(certificateDer(tbs, sign('sha256', tbs, privateKey))).toString().trimEnd();
}

const CERT_HSM = makeCertificate(HSM_KEY, 'upload.test');
const CERT_OTHER = makeCertificate(OTHER_KEY, 'other.test');
const FP = new X509Certificate(CERT_HSM).fingerprint256;
const FP_OTHER = new X509Certificate(CERT_OTHER).fingerprint256;

// Public certificates of throwaway keys: RSA 2048, CN=upload.test, and EC, CN=other.test.
const CERT_RSA2048 = `-----BEGIN CERTIFICATE-----
MIIC8DCCAdigAwIBAgIJAJWe2oDtrUc1MA0GCSqGSIb3DQEBDAUAMCUxDTALBgNV
BAoTBFRlc3QxFDASBgNVBAMTC3VwbG9hZC50ZXN0MCAXDTI2MTIwNjExNTczM1oY
DzIxMjYxMTEyMTE1NzMzWjAlMQ0wCwYDVQQKEwRUZXN0MRQwEgYDVQQDEwt1cGxv
YWQudGVzdDCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAOrzj3EJvLzr
Kn8yscYOQDJ0BVq/YdmbHoalDEFAKp6j924HeW25EYLDx2o8sDhL4E+tsDf8sHOA
+aPFqsl7UUy2MH2/magNOt2CbDfuzVJb5Rt1v/xJ1NUsrIezrqn0SkeM0PV58pL8
Lj1ek/kdbUjWN5rtLhcx5lNRtq6TSqwkj1fnAy2gRPqj2yBZvjSy2Xtb9PpFO7Tl
MrYdFNx+IPtpUpvNq9zPNQkMG7VIZ40+CHcLAaJGWpeIxocGwkODBGhQs4VIHwg+
GcN8KMYtIuNEWcgKJC5g6XrAenFtMvU7v4W5oIXwYpqzGBQ3RCjuBXYOYtqfNUMh
MB/y2FjBij8CAwEAAaMhMB8wHQYDVR0OBBYEFHyJRmMlk/Hahdl7alLxmZkgqnrC
MA0GCSqGSIb3DQEBDAUAA4IBAQAPI/xwYqGjMmFhkpw+uuT6o/s5qLmT2GdmUcxo
acmn/+bWgfpoeRwhB9cobWIdThLujhVBorZijOot/5QAVnEvOJSvqBHao4FSuj39
+XaMasFxwzolZbNammxe0QDKab4SkPbzxlAcXXO7AAYarZ0AJTiva9ApI47ZRgqs
tacc3J4hx6UcYRpMImpnY7GEnqLmz8ugiyk0/Va3YtTIPFPLSI6xt6jhNx0mgDgQ
1kJL+yBaVg9FYNwJqsHTnGIZGWFK7t0OxpDzXixzGKDmQlG5u8BS/Wr3EhYJsnEb
jaT4zJvtVqhL6PxlB8eTmrxGKmZe7buPoEtW9lractjScVRG
-----END CERTIFICATE-----`;
const CERT_EC = `-----BEGIN CERTIFICATE-----
MIIBQjCB6aADAgECAgh35ZH07pl4HDAKBggqhkjOPQQDAzAVMRMwEQYDVQQDEwpv
dGhlci50ZXN0MCAXDTI2MTIwNjExNTczM1oYDzIxMjYxMTEyMTE1NzMzWjAVMRMw
EQYDVQQDEwpvdGhlci50ZXN0MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEjolg
BqxuSUI2o9BRsjE3dHZvLNHYpc6BQ6aVHRouq0uCu12yXhS/wxcOLDMSHnCV/ysB
2GjyVJIW6Z2/BfpyxKMhMB8wHQYDVR0OBBYEFF2/ZFYELOVtz3UiX3T98nYXKfZH
MAoGCCqGSM49BAMDA0gAMEUCIQCmq95aYAROxZXGO1hfRo1lylwYxiiG6MeKYgRT
zqONlwIgNF3WTLtosm3jLiHDkDAJ1/ikofLk/BrFS6iN+hNSE6s=
-----END CERTIFICATE-----`;

const KEY_RING = 'projects/keltkey-play/locations/europe/keyRings/play-signing';
const KEY = 'upload';
const HSM_KEY_NAME = `${KEY_RING}/cryptoKeys/${KEY}`;
const VERSION = `${HSM_KEY_NAME}/cryptoKeyVersions/1`;
const KMS = 'https://cloudkms.googleapis.com/v1/';
const LIST_URL = `${KMS}${HSM_KEY_NAME}/cryptoKeyVersions?filter=state%3DENABLED`;
const PUBLIC_KEY_URL = `${KMS}${VERSION}/publicKey`;
const SIGN_URL = `${KMS}${VERSION}:asymmetricSign`;
const ALGORITHM = 'RSA_SIGN_PKCS1_4096_SHA256';
const TOKEN = 'ya29.secret-access-token';
const ARCHIVE_BYTES = Buffer.from('a fake libkmsp11 archive\n');
const ARCHIVE_SHA = createHash('sha256').update(ARCHIVE_BYTES).digest('hex');
const INPUT = 'app-release.aab';
const FILE = 'x.y-1.2.3.aab';
const OUTPUT = `signed/${FILE}`;
const SHA = '0123456789abcdef0123456789abcdef01234567';
const SEE = 'See TECHNICAL.md, Signing with the Cloud HSM key.';
const KEY_RING_RULE = `The repository variable PLAY_UPLOAD_HSM_KEY_RING is not a Cloud KMS key ring name. ${SEE}`;
const KEY_RULE = `The repository variable PLAY_UPLOAD_HSM_KEY is not a Cloud KMS key id. ${SEE}`;
const NO_CREDENTIALS = 'No Google credentials: the step google-github-actions/auth did not run.';
const NO_TOKEN = 'No Google access token: the step google-github-actions/auth did not run.';
const MISMATCH = `The HSM key ${KEY} in ${KEY_RING} does not match PLAY_UPLOAD_HSM_CERTIFICATE.`;
const EMPTY_ANNOTATION = 'The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is empty, so no upload certificate is set: '
  + 'this run built no bundle and created the upload certificate of the HSM key. Set the variable, then start the '
  + 'workflow again. (1) If a certificate of this key is already registered in Play Console, set the variable to exactly '
  + 'that certificate, not to the one this run offers: a new certificate needs an upload key reset. (2) If nothing is '
  + 'registered in Play yet, set it to the offered certificate, start the workflow again and upload that bundle: the '
  + 'first upload registers it. The summary of sign shows the certificate. See TECHNICAL.md, Signing with the Cloud HSM '
  + 'key.';
const wrongAnnotation = (detail) => `PLAY_UPLOAD_HSM_CERTIFICATE has the wrong content: ${detail}. Nothing was signed. `
  + 'Replace the variable, then start the workflow again. (1) If a certificate of this key is already registered in '
  + 'Play Console, replace the variable with exactly that certificate, not with the one this run offers: a new '
  + 'certificate needs an upload key reset. (2) If nothing is registered in Play yet, replace it with the offered '
  + 'certificate and register that in Play: start the workflow again and upload that bundle, and the first upload '
  + 'registers it. The summary of sign offers the certificate. See TECHNICAL.md, Signing with the Cloud HSM key.';
const OTHER_DETAIL = (fp) => `the certificate in it (SHA-256 ${fp}) does not belong to the HSM key`;
const MALFORMED_DETAIL = 'it is not one PEM certificate of an RSA 4096 key, so it holds no certificate of the HSM key';
const CREATED_LOG = (fp) => 'Upload certificate created; its PEM is in the job summary.\n'
  + `Upload certificate SHA-256 (Play Console format): ${fp}\n`;

// ---- Pure functions ----

test('the constants of the library release', () => {
  assert.equal(LIBKMSP11_URL, 'https://github.com/GoogleCloudPlatform/kms-integrations/releases/download/pkcs11-v1.9/'
    + 'libkmsp11-1.9-linux-amd64.tar.gz');
  assert.equal(LIBKMSP11_SHA256, '5397f965073cd5d1e2c43e5148f102f31a7c835902f97eb41c7c9c0f1b876a40');
});

test('escapeData and command escape %, CR and LF', () => {
  assert.equal(escapeData('a%b\rc\nd'), 'a%25b%0Dc%0Ad');
  assert.equal(command('error', 'x\ny'), '::error::x%0Ay\n');
});

test('isBlank uses the whitespace of trim()', () => {
  for (const value of [undefined, '', ' \t\n\r\v\f', '\u00a0']) assert.equal(isBlank(value), true);
  for (const value of ['a', ' a ']) assert.equal(isBlank(value), false);
});

test('isAppId, isVersionCode and isVersionName', () => {
  assert.equal(isAppId('app.keltkey'), true);
  for (const value of ['app', 'a.b\n', '']) assert.equal(isAppId(value), false, value);
  assert.equal(isVersionCode('2100000000'), true);
  for (const value of ['0', '2100000001', '1 ', '']) assert.equal(isVersionCode(value), false, value);
  assert.equal(isVersionName('diagnostic-3'), true);
  for (const value of ['../x', 'a'.repeat(51), '']) assert.equal(isVersionName(value), false, value);
});

test('isKeyRing', () => {
  for (const value of [KEY_RING, 'projects/a23456/locations/europe-west3/keyRings/A_b-1',
    `projects/a${'b'.repeat(28)}c/locations/europe/keyRings/${'r'.repeat(63)}`]) {
    assert.equal(isKeyRing(value), true, value);
  }
  for (const value of ['', 'projects/abcd/locations/europe/keyRings/r', 'projects/Keltkey-play/locations/europe/keyRings/r',
    'projects/1eltkey-play/locations/europe/keyRings/r', 'projects/keltkey-play-/locations/europe/keyRings/r',
    `projects/a${'b'.repeat(29)}c/locations/europe/keyRings/r`, 'projects/keltkey-play/locations//keyRings/r',
    'projects/keltkey-play/locations/Europe/keyRings/r', 'projects/keltkey-play/locations/europe/keyRings/',
    `projects/keltkey-play/locations/europe/keyRings/${'r'.repeat(64)}`, 'projects/keltkey-play/locations/europe/keyRings/a/b',
    `${KEY_RING}\n`, ` ${KEY_RING}`, `${KEY_RING}/cryptoKeys/upload`, 'projects/keltkey-play/locations/europe']) {
    assert.equal(isKeyRing(value), false, value);
  }
});

test('isKey', () => {
  for (const value of ['upload', 'A_b-1', 'k'.repeat(63)]) assert.equal(isKey(value), true, value);
  for (const value of ['', 'k'.repeat(64), 'a/b', 'a.b', 'upload\n', ' upload', 'ä']) {
    assert.equal(isKey(value), false, value);
  }
});

test('childEnv', () => {
  const env = { INPUT_X: '1', ACTIONS_RUNTIME_TOKEN: '2', PATH: '/p', GOOGLE_APPLICATION_CREDENTIALS: '/c' };
  assert.deepEqual(childEnv(env, { E: 'e' }), { PATH: '/p', GOOGLE_APPLICATION_CREDENTIALS: '/c', E: 'e' });
});

test('pemBlocks, jarVerified, codeCell and cnCell', () => {
  assert.deepEqual(pemBlocks(`x\n${CERT_EC}\ny\n${CERT_HSM}\n`), [CERT_EC, CERT_HSM]);
  assert.equal(jarVerified('\njar verified.\n'), true);
  assert.equal(jarVerified('jar is unsigned.\n'), false);
  assert.equal(codeCell('a`b|c'), '`` a`b\\|c ``');
  assert.equal(cnCell(undefined), '— (the DN has no CN)');
  assert.equal(cnCell('a'), '`a`');
});

test('uploadCertificate takes exactly one PEM certificate of an RSA 4096 key', () => {
  assert.equal(uploadCertificate(CERT_HSM).fingerprint256, FP);
  assert.equal(uploadCertificate(`note "x"\n${CERT_HSM}\n`).fingerprint256, FP);
  for (const value of ['', 'not a certificate', `${CERT_HSM}\n${CERT_OTHER}`, CERT_RSA2048, CERT_EC,
    '-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----', CERT_HSM.replace('-----END', '-----FIN')]) {
    assert.equal(uploadCertificate(value), null, value);
  }
});

test('listEntries', () => {
  assert.deepEqual(listEntries('Keystore type: PKCS11\n\nYour keystore contains 0 entries\n\n'), []);
  assert.deepEqual(listEntries(listOut(['upload', CERT_HSM], ['b', CERT_OTHER])),
    [{ alias: 'upload', certificates: [CERT_HSM] }, { alias: 'b', certificates: [CERT_OTHER] }]);
  assert.deepEqual(listEntries('Alias name: x\r\n'), [{ alias: 'x', certificates: [] }]);
});

test('subjectCn', () => {
  assert.equal(subjectCn('Jane Doe'), 'Jane Doe upload key (Cloud HSM)');
});

test('derLength has the short, the 1-byte and the 2-byte form', () => {
  assert.deepEqual([...derLength(0)], [0]);
  assert.deepEqual([...derLength(127)], [0x7f]);
  assert.deepEqual([...derLength(128)], [0x81, 0x80]);
  assert.deepEqual([...derLength(255)], [0x81, 0xff]);
  assert.deepEqual([...derLength(256)], [0x82, 0x01, 0x00]);
  assert.deepEqual([...derLength(65535)], [0x82, 0xff, 0xff]);
  assert.throws(() => derLength(65536), RangeError);
  assert.equal(der(0x04, Buffer.alloc(5)).toString('hex'), '04050000000000');
  assert.deepEqual([...der(0x04, Buffer.alloc(200)).subarray(0, 3)], [0x04, 0x81, 200]);
  const long = der(0x30, Buffer.alloc(1000), Buffer.alloc(24));
  assert.deepEqual([...long.subarray(0, 4)], [0x30, 0x82, 0x04, 0x00]);
  assert.equal(long.length, 1028);
});

test('derInteger, derOid and derTime', () => {
  assert.equal(derInteger(Buffer.from([0, 0, 1])).toString('hex'), '020101');
  assert.equal(derInteger(Buffer.from([0x80])).toString('hex'), '02020080');
  assert.equal(derInteger(Buffer.from([0])).toString('hex'), '020100');
  assert.equal(derOid('1.2.840.113549.1.1.11').toString('hex'), '06092a864886f70d01010b');
  assert.equal(derOid('2.5.29.14').toString('hex'), '0603551d0e');
  assert.equal(derTime(new Date('2049-12-31T23:59:59Z')).toString('hex'),
    `170d${Buffer.from('491231235959Z').toString('hex')}`);
  assert.equal(derTime(new Date('2050-01-01T00:00:00Z')).toString('hex'),
    `180f${Buffer.from('20500101000000Z').toString('hex')}`);
});

test('serialNumber is 16 bytes and positive', () => {
  for (const first of [0x00, 0x01, 0x7f, 0x80, 0xff]) {
    const serial = serialNumber(Buffer.from([first, ...Array(15).fill(0xab)]));
    assert.equal(serial.length, 16);
    assert.ok(serial[0] >= 1 && serial[0] <= 0x7f, String(first));
  }
  assert.equal(serialNumber().length, 16);
});

test('validity is 30 years from now in whole seconds', () => {
  const { notBefore, notAfter } = validity(new Date('2026-12-25T10:11:12.987Z'));
  assert.equal(notBefore.toISOString(), '2026-12-25T10:11:12.000Z');
  assert.equal(notAfter.toISOString(), '2056-12-25T10:11:12.000Z');
});

test('renderSummary', () => {
  const row = { file: 'x.aab', versionName: '1.2.3', versionCode: '1020300', branch: 'main', sha: SHA, cn: '`x`',
    fingerprint: 'AA:BB', hsmKey: HSM_KEY_NAME, signed: 'yes' };
  assert.equal(renderSummary(row), '### Upload signature of x.aab\n| | |\n|---|---|\n'
    + '| Version | `1.2.3`, versionCode 1020300 |\n| Branch | `main` at `0123456` |\n| Upload certificate CN | `x` |\n'
    + '| Upload certificate SHA-256 (Play Console format) | `AA:BB` |\n'
    + `| HSM key | \`${HSM_KEY_NAME}\` |\n| Signed | yes |\n`);
});

// ---- Flow tests ----

function collect() {
  const stdout = [];
  const stderr = [];
  return { stdout: (text) => stdout.push(text), stderr: (text) => stderr.push(text),
    stdoutText: () => stdout.join(''), stderrText: () => stderr.join('') };
}

// Each stub logs its arguments and dumps its environment to env.‹tool›-‹first argument›.
const stubHead = (ctl, name) => `#!/bin/sh
C='${ctl}'
printf '%s\\n' "${name} $*" >> "$C/args.log"
export -p > "$C/env.${name}-$1"
v() { read -r x < "$C/$1"; printf '%s' "$x"; }
`;

const STUBS = {
  keytool: `case "$1" in
-list)
  if [ ! -f "$KMS_PKCS11_CONFIG" ]; then echo 'no KMS_PKCS11_CONFIG' >&2; exit 8; fi
  if [ "$KMSP11_PIN" != unused ]; then echo 'no KMSP11_PIN' >&2; exit 9; fi
  /bin/cat "$C/list.out"
  exit "$(v list.status)"
  ;;
-printcert)
  /bin/cat "$C/printcert.out"
  exit "$(v printcert.status)"
  ;;
esac
`,
  jarsigner: `case "$1" in
-verify)
  /bin/cat "$C/verify.out"
  echo 'verify stderr' >&2
  exit "$(v verify.status)"
  ;;
*)
  if [ "$KMSP11_PIN" != unused ]; then echo 'no KMSP11_PIN' >&2; exit 9; fi
  out=; in=; prev=
  for a in "$@"; do if [ "$prev" = -signedjar ]; then out=$a; fi; in=$prev; prev=$a; done
  s=$(v sign.status); if [ "$s" != 0 ]; then echo 'sign failed' >&2; exit "$s"; fi
  /bin/cp "$in" "$out" || exit 1
  echo 'sign stdout'
  echo 'sign stderr' >&2
  ;;
esac
`,
  curl: `out=; prev=
for a in "$@"; do if [ "$prev" = --output ]; then out=$a; fi; prev=$a; done
s=$(v curl.status); if [ "$s" != 0 ]; then echo 'curl: (22) The requested URL returned error: 404' >&2; exit "$s"; fi
/bin/cat "$C/curl.body" > "$out" || exit 23
`,
  tar: `s=$(v tar.status); if [ "$s" != 0 ]; then echo 'tar failed' >&2; exit "$s"; fi
/bin/mkdir -p "$4/libkmsp11-1.9-linux-amd64" && : > "$4/libkmsp11-1.9-linux-amd64/libkmsp11.so"
`,
};

// What keytool -list -rfc prints for a PKCS #11 key store: per entry its alias and its certificate.
function listOut(...entries) {
  return `Keystore type: PKCS11\nKeystore provider: SunPKCS11-kms\n\nYour keystore contains ${entries.length} entries\n\n`
    + entries.map(([alias, pem]) => `Alias name: ${alias}\nEntry type: PrivateKeyEntry\nCertificate chain length: 1\n`
      + `Certificate[1]:\n${pem}\n\n\n*******************************************\n`
      + '*******************************************\n\n\n').join('');
}

// What keytool -printcert -rfc -jarfile prints: per signer an Owner line and its PEM block.
const printcertOut = (...pems) => pems.map((pem, i) => `Signer #${i + 1}:\n\nCertificate #1:\n`
  + `Owner: ${new X509Certificate(pem).subject}\n${pem}\n`).join('');

const VERIFY_OUT = '\njar verified.\n\nWarning: \nThis jar contains entries whose certificate chain is invalid.';

// Cloud KMS's RSA_SIGN_PKCS1_4096_SHA256: PKCS #1 v1.5 over the DigestInfo of the given SHA-256 digest.
const DIGEST_INFO = Buffer.from('3031300d060960864801650304020105000420', 'hex');
const kmsSign = (privateKey, digest) => privateEncrypt({ key: privateKey, padding: constants.RSA_PKCS1_PADDING },
  Buffer.concat([DIGEST_INFO, digest]));

const json = (body, status = 200) => new Response(JSON.stringify(body), { status });
const versionOf = (fields = {}) => ({ name: VERSION, state: 'ENABLED', algorithm: ALGORITHM, protectionLevel: 'HSM',
  ...fields });

const ROUTES = {
  list: () => json({ cryptoKeyVersions: [versionOf()], totalSize: 1 }),
  publicKey: () => json({ pem: HSM_KEY.publicKey.export({ type: 'spki', format: 'pem' }), algorithm: ALGORITHM }),
  sign: (options) => json({ name: VERSION, signature: kmsSign(HSM_KEY.privateKey,
    Buffer.from(JSON.parse(options.body).digest.sha256, 'base64')).toString('base64') }),
};

function routeOf(url) {
  return { [LIST_URL]: 'list', [PUBLIC_KEY_URL]: 'publicKey', [SIGN_URL]: 'sign' }[url];
}

// A fake fetch answering Cloud KMS; routes overrides the answers.
function fakeFetch(routes = {}) {
  const calls = [];
  const fetch = async (url, options = {}) => {
    const route = routeOf(url);
    calls.push({ route, url, options });
    const handler = { ...ROUTES, ...routes }[route];
    if (handler === undefined) throw new Error(`unexpected fetch of ${url}`);
    return handler(options);
  };
  return { fetch, calls };
}

// A temporary workspace, runner files and stub tools. ctl overrides the stubs' behaviour files, env the environment
// (undefined removes a variable; a function gets the paths).
function setup({ ctl = {}, env = {} } = {}) {
  const dir = mkdtempSync(join(tmpdir(), 'sign-bundle-hsm-flow-'));
  const paths = { dir, ws: join(dir, 'ws'), temp: join(dir, 'temp'), tools: join(dir, 'tools'), ctl: join(dir, 'ctl'),
    summary: join(dir, 'summary'), output: join(dir, 'output'), credentials: join(dir, 'ws', 'gha-creds-1.json') };
  for (const folder of [paths.ws, join(paths.ws, 'unsigned'), paths.temp, paths.tools, paths.ctl]) {
    mkdirSync(folder, { recursive: true });
  }
  writeFileSync(join(paths.ws, 'unsigned', INPUT), 'AAB');
  writeFileSync(paths.credentials, '{"type":"external_account"}');
  for (const file of [paths.summary, join(paths.ctl, 'args.log')]) writeFileSync(file, '');
  const behaviour = {
    'list.status': '0', 'list.out': listOut([KEY, CERT_HSM]), 'sign.status': '0', 'verify.status': '0',
    'verify.out': VERIFY_OUT, 'printcert.status': '0', 'printcert.out': printcertOut(CERT_HSM), 'tar.status': '0',
    'curl.status': '0', 'curl.body': ARCHIVE_BYTES.toString().trimEnd(), ...ctl,
  };
  for (const [name, value] of Object.entries(behaviour)) {
    if (value !== undefined) writeFileSync(join(paths.ctl, name), `${value}\n`);
  }
  for (const name of Object.keys(STUBS)) {
    writeFileSync(join(paths.tools, name), stubHead(paths.ctl, name) + STUBS[name], { mode: 0o755 });
  }

  const fullEnv = {
    PATH: paths.tools, GITHUB_WORKSPACE: paths.ws, GITHUB_STEP_SUMMARY: paths.summary, GITHUB_OUTPUT: paths.output, RUNNER_TEMP: paths.temp,
    GITHUB_REF_NAME: 'main', GITHUB_SHA: SHA, ACTIONS_RUNTIME_TOKEN: 'runtime',
    GOOGLE_APPLICATION_CREDENTIALS: paths.credentials,
    INPUT_APPLICATION_ID: 'x.y', INPUT_VERSION_CODE: '1020300', INPUT_VERSION_NAME: '1.2.3',
    INPUT_KEY_RING: KEY_RING, INPUT_KEY: KEY, INPUT_CERTIFICATE: CERT_HSM, INPUT_DEVELOPER_NAME: 'Test Developer',
    INPUT_AUTH_TOKEN: TOKEN,
    ...(typeof env === 'function' ? env(paths) : env),
  };
  for (const key of Object.keys(fullEnv)) if (fullEnv[key] === undefined) delete fullEnv[key];
  return { paths, env: fullEnv };
}

async function go({ routes, sha256 = ARCHIVE_SHA, before, ...options } = {}) {
  const context = setup(options);
  before?.(context.paths);
  const out = collect();
  const { fetch, calls } = fakeFetch(routes);
  const code = await run({ env: context.env, out, fetch, sha256 });
  const read = (file) => (existsSync(file) ? readFileSync(file, 'utf8') : null);
  const kmsp11 = join(context.paths.temp, 'kmsp11');
  return { ...context, code, calls, stdout: out.stdoutText(), stderr: out.stderrText(),
    summary: read(context.paths.summary), output: read(context.paths.output), args: read(join(context.paths.ctl, 'args.log')),
    toolEnv: (name) => read(join(context.paths.ctl, `env.${name}`)), kmsp11,
    config: join(kmsp11, 'kms.yaml'), cfg: join(kmsp11, 'pkcs11.cfg'),
    signed: existsSync(join(context.paths.ws, 'signed')), aab: existsSync(join(context.paths.ws, OUTPUT)) };
}

const SIGNED = 'yes, with jarsigner and the Cloud HSM key (SHA256withRSA, SHA-256)';

function summary({ signed = SIGNED } = {}) {
  return renderSummary({ file: FILE, versionName: '1.2.3', versionCode: '1020300', branch: 'main', sha: SHA,
    cn: '`upload.test`', fingerprint: FP, hsmKey: HSM_KEY_NAME, signed });
}

const notSigned = (reason) => `— (not signed: ${reason})`;
const FP_LINE = `Upload certificate SHA-256 (Play Console format): ${FP}\n`;
const DOWNLOADED = 'libkmsp11 downloaded; its SHA-256 is the reviewed one.\n';
// The one curl call of the download.
const curlLine = (kmsp11) => 'curl --proto =https --proto-redir =https --location --fail --silent --show-error '
  + `--max-time 60 --output ${join(kmsp11, 'libkmsp11-1.9-linux-amd64.tar.gz')} ${LIBKMSP11_URL}`;

// ---- The correct state: signing ----

test('signing signs with the HSM key and checks', async () => {
  const r = await go();
  assert.equal(r.code, 0, r.stdout);
  assert.equal(r.stdout, `${DOWNLOADED}sign stdout\nsign stderr\n${VERIFY_OUT}\nverify stderr\nSigned ${OUTPUT}.\n`
    + FP_LINE);
  assert.equal(r.stderr, '');
  assert.equal(r.output, `certificate-sha256=${FP}\n`);
  assert.equal(r.summary, summary());
  assert.match(r.summary, /\| Signed \| yes, with jarsigner and the Cloud HSM key \(SHA256withRSA, SHA-256\) \|\n$/);
  assert.match(r.summary, /\| HSM key \| `projects\/keltkey-play\/locations\/europe\/keyRings\/play-signing\/cryptoKeys\/upload` \|/);
  assert.deepEqual(readdirSync(join(r.paths.ws, 'signed')), [FILE]);
  const archive = join(r.kmsp11, 'libkmsp11-1.9-linux-amd64.tar.gz');
  assert.equal(r.args, `${curlLine(r.kmsp11)}\n`
    + `tar -xzf ${archive} -C ${r.kmsp11}\n`
    + `keytool -list -rfc -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerArg ${r.cfg} `
    + '-storepass:env KMSP11_PIN\n'
    + `jarsigner -keystore NONE -storetype PKCS11 -addprovider SunPKCS11 -providerArg ${r.cfg} -storepass:env `
    + `KMSP11_PIN -sigalg SHA256withRSA -digestalg SHA-256 -signedjar ${OUTPUT} unsigned/${INPUT} ${KEY}\n`
    + `jarsigner -verify ${OUTPUT}\n`
    + `keytool -printcert -rfc -jarfile ${OUTPUT}\n`);
  assert.deepEqual(readFileSync(archive), ARCHIVE_BYTES);
  assert.equal(statSync(archive).mode & 0o777, 0o600);
  assert.equal(readFileSync(r.cfg, 'utf8'),
    `name = kms\nlibrary = ${join(r.kmsp11, 'libkmsp11-1.9-linux-amd64', 'libkmsp11.so')}\n`);
  assert.equal(statSync(r.kmsp11).mode & 0o777, 0o700);
  assert.doesNotMatch(r.stdout + r.summary + r.args, new RegExp(TOKEN));
});

test('signing downloads the library with one curl call, HTTPS only, then checks its SHA-256', async () => {
  const r = await go();
  assert.equal(r.code, 0, r.stdout);
  assert.deepEqual(r.calls.map((call) => call.route), ['list', 'publicKey']);
  const lines = r.args.split('\n');
  assert.deepEqual(lines.filter((line) => line.startsWith('curl ')), [curlLine(r.kmsp11)]);
  assert.equal(lines[0], curlLine(r.kmsp11));
  assert.ok(r.stdout.startsWith(DOWNLOADED), r.stdout);
});

test('the library configuration holds the key ring and the certificate, mode 0600', async () => {
  const r = await go();
  const text = readFileSync(r.config, 'utf8');
  assert.deepEqual(JSON.parse(text), { tokens: [{ key_ring: KEY_RING, certs: [CERT_HSM] }] });
  assert.equal(text, `${JSON.stringify({ tokens: [{ key_ring: KEY_RING, certs: [CERT_HSM] }] })}\n`);
  assert.equal(statSync(r.config).mode & 0o777, 0o600);
  assert.equal(statSync(r.cfg).mode & 0o777, 0o600);
});

test('quotes and newlines of the certificate stay inside its JSON string', async () => {
  const value = `Upload "key" \\ x"]}\n${CERT_HSM}\n"}],"generate_certs":true\n`;
  const r = await go({ env: { INPUT_CERTIFICATE: value } });
  assert.equal(r.code, 0, r.stdout);
  const text = readFileSync(r.config, 'utf8');
  assert.equal(text.indexOf('\n'), text.length - 1);
  assert.deepEqual(JSON.parse(text), { tokens: [{ key_ring: KEY_RING, certs: [value] }] });
});

test('the tools get no INPUT_* and no ACTIONS_* and keep GOOGLE_APPLICATION_CREDENTIALS', async () => {
  const r = await go();
  const names = ['curl---proto', 'tar--xzf', 'keytool--list', 'jarsigner--keystore', 'jarsigner--verify', 'keytool--printcert'];
  for (const name of names) {
    const dump = r.toolEnv(name);
    assert.doesNotMatch(dump, /INPUT_|ACTIONS_/, name);
    assert.doesNotMatch(dump, new RegExp(TOKEN), name);
    assert.ok(dump.includes(`GOOGLE_APPLICATION_CREDENTIALS=`), name);
    assert.ok(dump.includes(r.paths.credentials), name);
  }
  for (const name of ['keytool--list', 'jarsigner--keystore']) {
    assert.match(r.toolEnv(name), /KMS_PKCS11_CONFIG=.[^\n]*kmsp11\/kms\.yaml/, name);
    assert.match(r.toolEnv(name), /KMSP11_PIN=.unused/, name);
  }
  for (const name of ['curl---proto', 'tar--xzf', 'jarsigner--verify', 'keytool--printcert']) {
    assert.doesNotMatch(r.toolEnv(name), /KMS_PKCS11_CONFIG|KMSP11_PIN/, name);
  }
});

test('signing names the inputs in the signed file and the summary', async () => {
  const r = await go({ env: { INPUT_APPLICATION_ID: 'app.keltkey', INPUT_VERSION_NAME: 'diagnostic-3',
    INPUT_VERSION_CODE: '1020401', GITHUB_REF_NAME: 'diagnostic/camera' } });
  assert.equal(r.code, 0, r.stdout);
  assert.ok(existsSync(join(r.paths.ws, 'signed', 'app.keltkey-diagnostic-3.aab')));
  assert.equal(r.summary, renderSummary({ file: 'app.keltkey-diagnostic-3.aab', versionName: 'diagnostic-3',
    versionCode: '1020401', branch: 'diagnostic/camera', sha: SHA, cn: '`upload.test`', fingerprint: FP,
    hsmKey: HSM_KEY_NAME, signed: SIGNED }));
});

test('signing does not need DEVELOPER_NAME', async () => {
  const r = await go({ env: { INPUT_DEVELOPER_NAME: undefined } });
  assert.equal(r.code, 0, r.stdout);
});

// Failures before the sign phase: one error, no summary, no tool call, no download, no folder kmsp11.
async function early(options, message, routes = []) {
  const r = await go(options);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, `::error::${message}\n`);
  assert.equal(r.stderr, '');
  assert.equal(r.summary, '');
  assert.equal(r.args, '');
  assert.deepEqual(r.calls.map((call) => call.route), routes);
  assert.equal(existsSync(r.kmsp11), false);
  assert.equal(r.signed, false);
  return r;
}

const AFTER_LOOKUP = ['list', 'publicKey'];

for (const [name, env, message, routes] of [
  ['APPLICATION_ID', { INPUT_APPLICATION_ID: 'x' }, 'APPLICATION_ID is not an app id.', AFTER_LOOKUP],
  ['VERSION_CODE', { INPUT_VERSION_CODE: '0' }, 'VERSION_CODE is not a versionCode.', AFTER_LOOKUP],
  ['an untrimmed VERSION_CODE', { INPUT_VERSION_CODE: '1020300 ' }, 'VERSION_CODE is not a versionCode.', AFTER_LOOKUP],
  ['VERSION_NAME', { INPUT_VERSION_NAME: '../x' }, 'VERSION_NAME is not a version name.', AFTER_LOOKUP],
  ['a missing KEY_RING', { INPUT_KEY_RING: undefined }, KEY_RING_RULE, []],
  ['an untrimmed KEY_RING', { INPUT_KEY_RING: `${KEY_RING} ` }, KEY_RING_RULE, []],
  ['a KEY_RING with a quote', { INPUT_KEY_RING: `${KEY_RING}"` }, KEY_RING_RULE, []],
  ['an empty KEY', { INPUT_KEY: '' }, KEY_RULE, []],
  ['a KEY with a slash', { INPUT_KEY: 'upload/x' }, KEY_RULE, []],
  ['no GOOGLE_APPLICATION_CREDENTIALS', { GOOGLE_APPLICATION_CREDENTIALS: undefined }, NO_CREDENTIALS, AFTER_LOOKUP],
  ['a blank GOOGLE_APPLICATION_CREDENTIALS', { GOOGLE_APPLICATION_CREDENTIALS: '' }, NO_CREDENTIALS, AFTER_LOOKUP],
  ['GOOGLE_APPLICATION_CREDENTIALS of a missing file',
    (paths) => ({ GOOGLE_APPLICATION_CREDENTIALS: join(paths.dir, 'missing.json') }), NO_CREDENTIALS, AFTER_LOOKUP],
  ['GOOGLE_APPLICATION_CREDENTIALS of a folder', (paths) => ({ GOOGLE_APPLICATION_CREDENTIALS: paths.ws }),
    NO_CREDENTIALS, AFTER_LOOKUP],
]) {
  test(`signing fails on ${name}`, async () => {
    await early({ env }, message, routes);
  });
}

// Failures of the sign phase: the annotation, then the summary, then the fingerprint line; signed/ is deleted.
async function failing(options, { message, unexpected = false }) {
  const r = await go(options);
  assert.equal(r.code, 1);
  const annotation = `::error::${message}\n`;
  assert.ok(r.stdout.includes(annotation), r.stdout);
  assert.ok(r.stdout.endsWith(annotation + FP_LINE), r.stdout);
  assert.equal(r.summary, summary({ signed: notSigned(unexpected ? 'the job failed' : message) }));
  assert.equal(r.signed, false);
  assert.equal(r.aab, false);
  assert.ok(r.output === null || !/^certificate-sha256=/m.test(r.output), r.output);
  return r;
}

for (const [name, before] of [
  ['two files', (paths) => writeFileSync(join(paths.ws, 'unsigned', 'b.aab'), '')],
  ['no folder unsigned', (paths) => rmSync(join(paths.ws, 'unsigned'), { recursive: true })],
]) {
  test(`signing fails when the artifact holds ${name}`, async () => {
    const r = await failing({ before }, { message: `The artifact does not hold exactly ${INPUT}.` });
    assert.equal(r.args, '');
    assert.deepEqual(r.calls.map((call) => call.route), ['list', 'publicKey']);
  });
}

test('signing refuses a library with another SHA-256', async () => {
  const r = await failing({ sha256: LIBKMSP11_SHA256 }, { message: `libkmsp11 has SHA-256 ${ARCHIVE_SHA}, expected `
    + `${LIBKMSP11_SHA256}; nothing was signed.` });
  assert.equal(r.args, `${curlLine(r.kmsp11)}\n`);
  assert.deepEqual(readdirSync(r.kmsp11), ['libkmsp11-1.9-linux-amd64.tar.gz']);
});

test('signing fails when curl cannot download the library', async () => {
  const r = await failing({ ctl: { 'curl.status': '22' } }, { message: `Could not download libkmsp11: GET `
    + `${LIBKMSP11_URL} failed: curl exited with status 22: curl: (22) The requested URL returned error: 404` });
  assert.equal(r.args, `${curlLine(r.kmsp11)}\n`);
  assert.doesNotMatch(r.stdout, new RegExp(TOKEN));
});

test('signing fails when tar cannot extract the library', async () => {
  const r = await failing({ ctl: { 'tar.status': '2' } }, { message: 'tar could not extract libkmsp11.' });
  assert.ok(r.stdout.startsWith('tar failed\n'));
  assert.doesNotMatch(r.args, /^keytool /m);
});

test('signing fails when keytool cannot reach the HSM key, and prints its output', async () => {
  const r = await failing({ ctl: { 'list.status': '1', 'list.out': 'keytool error: java.security.KeyStoreException' } },
    { message: 'Could not reach the HSM key; check the settings PLAY_UPLOAD_HSM_* and the configuration\'s '
      + 'permissions.' });
  assert.ok(r.stdout.includes('keytool error: java.security.KeyStoreException\n'));
  assert.doesNotMatch(r.args, /^jarsigner /m);
});

for (const [name, out] of [
  ['no entry', listOut()],
  ['two entries', listOut([KEY, CERT_HSM], ['upload-2', CERT_OTHER])],
  ['the key twice', listOut([KEY, CERT_HSM], [KEY, CERT_HSM])],
  ['another fingerprint', listOut([KEY, CERT_OTHER])],
  ['another alias', listOut(['other', CERT_HSM])],
  ['an entry without a certificate', 'Alias name: upload\nEntry type: PrivateKeyEntry\n'],
]) {
  test(`signing gives no signed bundle when the key store holds ${name}`, async () => {
    const r = await failing({ ctl: { 'list.out': out } }, { message: MISMATCH });
    assert.doesNotMatch(r.args, /^jarsigner /m);
    assert.doesNotMatch(r.stdout, /BEGIN CERTIFICATE/);
  });
}

test('signing fails when jarsigner cannot sign, and prints its message', async () => {
  const r = await failing({ ctl: { 'sign.status': '1' } },
    { message: `jarsigner could not sign ${INPUT} with the HSM key.` });
  assert.ok(r.stdout.includes('sign failed\n'));
  assert.doesNotMatch(r.args, /-verify/);
});

test('signing fails when jarsigner -verify fails, and deletes signed/', async () => {
  const r = await failing({ ctl: { 'verify.status': '1' } }, { message: `jarsigner could not verify ${OUTPUT}.` });
  assert.ok(r.stdout.includes(`${VERIFY_OUT}\nverify stderr\n`));
  assert.doesNotMatch(r.args, /-printcert/);
});

test('signing fails when jarsigner -verify exits 0 without "jar verified."', async () => {
  await failing({ ctl: { 'verify.out': 'jar is unsigned.' } }, { message: `jarsigner could not verify ${OUTPUT}.` });
});

test('signing fails when keytool cannot read the signers', async () => {
  await failing({ ctl: { 'printcert.status': '1' } }, { message: `keytool could not read the signers of ${OUTPUT}.` });
});

for (const [name, pems, message] of [
  ['two signers', [CERT_HSM, CERT_OTHER], `${OUTPUT} has 2 signing certificates; expected one.`],
  ['no signer', [], `${OUTPUT} has 0 signing certificates; expected one.`],
  ['another signer', [CERT_OTHER], `${OUTPUT} is not signed with PLAY_UPLOAD_HSM_CERTIFICATE.`],
]) {
  test(`signing fails on ${name}, and deletes signed/`, async () => {
    await failing({ ctl: { 'printcert.out': printcertOut(...pems) } }, { message });
  });
}

test('signing counts a signer printed twice once', async () => {
  const r = await go({ ctl: { 'printcert.out': printcertOut(CERT_HSM, CERT_HSM) } });
  assert.equal(r.code, 0, r.stdout);
});

test('signing fails when tar is not on PATH', async () => {
  const r = await failing({ before: (paths) => rmSync(join(paths.tools, 'tar')) },
    { message: 'tar is missing on this runner image (not on PATH).', unexpected: true });
  assert.equal(r.stderr, '');
  assert.equal(r.args, `${curlLine(r.kmsp11)}\n`);
});

test('signing fails when jarsigner is not executable', async () => {
  const r = await failing({ before: (paths) => chmodSync(join(paths.tools, 'jarsigner'), 0o644) },
    { message: 'jarsigner is missing on this runner image (not on PATH).', unexpected: true });
  assert.match(r.args, /^keytool -list /m);
});

test('signing reports an exception of the sign phase before the summary', async () => {
  const r = await go({ before: (paths) => writeFileSync(join(paths.ws, 'signed'), '') });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /\n::error::The sign action failed: [^\n]+\nUpload certificate SHA-256 [^\n]+\n$/);
  assert.ok(r.stderr.length > 0);
  assert.equal(r.summary, summary({ signed: notSigned('the job failed') }));
  assert.equal(r.signed, false);
  assert.doesNotMatch(r.args, /^jarsigner /m);
});

test('signing fails when GITHUB_OUTPUT is unset, and deletes signed/', async () => {
  const r = await go({ env: { GITHUB_OUTPUT: undefined } });
  assert.equal(r.code, 1);
  assert.match(r.stdout, /\n::error::The sign action failed: [^\n]+\nUpload certificate SHA-256 [^\n]+\n$/);
  assert.ok(r.stderr.length > 0);
  assert.equal(r.signed, false);
  assert.equal(r.summary, summary({ signed: notSigned('the job failed') }));
});

// ---- The empty and the wrong-content state ----

const EMPTY_ENV = { INPUT_CERTIFICATE: '', INPUT_APPLICATION_ID: undefined, INPUT_VERSION_CODE: undefined,
  INPUT_VERSION_NAME: undefined, GOOGLE_APPLICATION_CREDENTIALS: undefined };
const CN = 'Test Developer upload key (Cloud HSM)';

const emptyGo = ({ env = {}, ...options } = {}) => go({ ...options, env: { ...EMPTY_ENV, ...env } });

// The PEM of the summary's code block.
const summaryPem = (text) => pemBlocks(text)[0];

// The states of the variable, as environments: the correct state is the default.
const STATES = [['empty', EMPTY_ENV], ['wrong', { INPUT_CERTIFICATE: CERT_OTHER }], ['correct', {}]];

// A run that created a certificate: the certificate verifies with the HSM key, the summary is the one of the state.
function checkCreated(r, { state, previous, annotation }) {
  assert.equal(r.code, 1, r.stdout);
  assert.equal(r.stderr, '');
  const pem = summaryPem(r.summary);
  const certificate = new X509Certificate(pem);
  assert.equal(certificate.verify(HSM_KEY.publicKey), true);
  assert.equal(r.stdout, CREATED_LOG(certificate.fingerprint256) + `::error::${annotation}\n`);
  assert.equal(r.summary, renderCertificateSummary({ state, previous, pem: certificate.toString(),
    fingerprint: certificate.fingerprint256, subject: `CN=${CN}`, notBefore: new Date(certificate.validFrom),
    notAfter: new Date(certificate.validTo), version: VERSION }));
  assert.doesNotMatch(r.stdout + r.summary, new RegExp(TOKEN));
  // No tool, no library, no file, no bundle.
  assert.equal(r.args, '');
  assert.equal(existsSync(r.kmsp11), false);
  assert.equal(r.signed, false);
  assert.equal(r.aab, false);
  assert.equal(r.output, null);
  return certificate;
}

test('the empty state creates a certificate that verifies with the HSM key, and fails', async () => {
  const start = Math.floor(Date.now() / 1000) * 1000;
  const r = await emptyGo();
  const end = Date.now();
  const certificate = checkCreated(r, { state: 'empty', previous: undefined, annotation: EMPTY_ANNOTATION });
  assert.equal(certificate.verify(OTHER_KEY.publicKey), false);
  assert.ok(certificate.publicKey.equals(HSM_KEY.publicKey));
  assert.equal(certificate.checkIssued(certificate), true);
  assert.equal(certificate.toLegacyObject().subject.CN, CN);
  assert.equal(certificate.subject, `CN=${CN}`);
  assert.equal(certificate.issuer, `CN=${CN}`);
  // 30 years, from now in whole seconds.
  const notBefore = new Date(certificate.validFrom);
  const notAfter = new Date(certificate.validTo);
  assert.ok(notBefore.getTime() >= start && notBefore.getTime() <= end, certificate.validFrom);
  const expected = new Date(notBefore);
  expected.setUTCFullYear(expected.getUTCFullYear() + 30);
  assert.equal(notAfter.getTime(), expected.getTime());
  // The end is a GeneralizedTime (2050 and later), the start a UTCTime.
  const raw = certificate.raw;
  const endText = notAfter.toISOString().replace(/[-:T]/g, '').replace(/\.\d{3}Z$/, 'Z');
  assert.ok(raw.includes(Buffer.concat([Buffer.from([0x18, 0x0f]), Buffer.from(endText)])));
  assert.ok(raw.includes(Buffer.concat([Buffer.from([0x17, 0x0d]), Buffer.from(
    notBefore.toISOString().replace(/[-:T]/g, '').replace(/\.\d{3}Z$/, 'Z').slice(2))])));
  // A positive serial of 16 bytes.
  assert.equal(certificate.serialNumber.length, 32);
  assert.ok(parseInt(certificate.serialNumber.slice(0, 2), 16) < 0x80);
  assert.ok(parseInt(certificate.serialNumber.slice(0, 2), 16) > 0);
  // The summary.
  assert.ok(r.summary.startsWith('### `PLAY_UPLOAD_HSM_CERTIFICATE` is empty: nothing was built or signed\n'));
  assert.ok(r.summary.includes(`| Subject | \`CN=${CN}\` |\n`));
  assert.ok(r.summary.includes(`| SHA-256 (Play Console format) | \`${certificate.fingerprint256}\` |\n`));
  assert.ok(r.summary.includes(' (30 years) |\n'));
  assert.ok(r.summary.includes(`\`\`\`\n${summaryPem(r.summary)}\n\`\`\`\n`));
  assert.deepEqual(readdirSync(r.paths.ws).sort(), ['gha-creds-1.json', 'unsigned']);
});

test('a missing CERTIFICATE is the empty state', async () => {
  const r = await emptyGo({ env: { INPUT_CERTIFICATE: undefined } });
  checkCreated(r, { state: 'empty', previous: undefined, annotation: EMPTY_ANNOTATION });
});

test('the empty state calls Cloud KMS with the token', async () => {
  const r = await emptyGo();
  assert.equal(r.code, 1, r.stdout);
  assert.deepEqual(r.calls.map((call) => [call.options.method, call.url]),
    [['GET', LIST_URL], ['GET', PUBLIC_KEY_URL], ['POST', SIGN_URL]]);
  for (const call of r.calls) {
    assert.equal(call.options.headers.Authorization, `Bearer ${TOKEN}`);
    assert.ok(call.options.signal instanceof AbortSignal);
  }
  const post = r.calls[2].options;
  assert.equal(post.headers['Content-Type'], 'application/json');
  const body = JSON.parse(post.body);
  assert.deepEqual(Object.keys(body), ['digest']);
  assert.deepEqual(Object.keys(body.digest), ['sha256']);
  // The digest is the SHA-256 of the certificate's to-be-signed part.
  const raw = new X509Certificate(summaryPem(r.summary)).raw;
  assert.deepEqual([...raw.subarray(0, 2)], [0x30, 0x82]);
  assert.deepEqual([...raw.subarray(4, 6)], [0x30, 0x82]);
  const tbsLength = raw[6] * 256 + raw[7] + 4;
  assert.equal(body.digest.sha256, createHash('sha256').update(raw.subarray(4, 4 + tbsLength)).digest('base64'));
});

test('the empty state takes a non-ASCII name and a CN of 64 characters', async () => {
  const name = 'Jürgen Ä'.padEnd(64 - [...subjectCn('')].length, 'x');
  assert.equal([...subjectCn(name)].length, 64);
  const r = await emptyGo({ env: { INPUT_DEVELOPER_NAME: name } });
  assert.equal(r.code, 1, r.stdout);
  assert.equal(new X509Certificate(summaryPem(r.summary)).toLegacyObject().subject.CN, subjectCn(name));
});

test('wrong content, another key: a new certificate of the HSM key is offered, the bundle is not signed', async () => {
  const r = await go({ env: { INPUT_CERTIFICATE: CERT_OTHER } });
  checkCreated(r, { state: 'wrong', previous: FP_OTHER, annotation: wrongAnnotation(OTHER_DETAIL(FP_OTHER)) });
  assert.ok(r.summary.startsWith('### `PLAY_UPLOAD_HSM_CERTIFICATE` has the wrong content: nothing was signed\n'));
  assert.ok(r.summary.includes(`(SHA-256 \`${FP_OTHER}\`)`));
  assert.equal(readdirSync(r.paths.ws).includes('signed'), false);
});

const MALFORMED = ['not a certificate', ' \n', CERT_RSA2048, CERT_EC, `${CERT_HSM}\n${CERT_OTHER}`,
  '-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----'];

for (const value of MALFORMED) {
  test(`wrong content, malformed (${JSON.stringify(value.slice(0, 24))}): a certificate is offered`, async () => {
    const r = await go({ env: { INPUT_CERTIFICATE: value } });
    checkCreated(r, { state: 'wrong', previous: null, annotation: wrongAnnotation(MALFORMED_DETAIL) });
  });
}

test('the empty and the wrong-content state need DEVELOPER_NAME and a short subject', async () => {
  const longName = 'n'.repeat(65 - [...subjectCn('')].length);
  for (const [, state] of STATES.slice(0, 2)) {
    for (const [env, message] of [
      [{ INPUT_DEVELOPER_NAME: ' ' }, 'DEVELOPER_NAME is not set; the upload certificate\'s subject needs it.'],
      [{ INPUT_DEVELOPER_NAME: undefined }, 'DEVELOPER_NAME is not set; the upload certificate\'s subject needs it.'],
      [{ INPUT_DEVELOPER_NAME: longName }, `The subject CN ${subjectCn(longName)} has 65 characters, more than the 64 of `
        + 'X.520; shorten DEVELOPER_NAME.'],
    ]) {
      const r = await go({ env: { ...state, ...env } });
      assert.equal(r.code, 1);
      assert.equal(r.stdout, `::error::${message}\n`);
      assert.equal(r.summary, '');
      assert.deepEqual(r.calls.map((call) => call.route), ['list', 'publicKey']);
      assert.equal(r.args, '');
    }
  }
});

// The inputs every state needs: one error, no request, no tool call, nothing created.
for (const [stateName, state] of STATES.filter(([name]) => name !== 'wrong')) {
  for (const [name, env, message] of [
    ['a missing KEY_RING', { INPUT_KEY_RING: undefined }, KEY_RING_RULE],
    ['a malformed KEY_RING', { INPUT_KEY_RING: 'projects/x/locations/europe/keyRings/r' }, KEY_RING_RULE],
    ['a malformed KEY', { INPUT_KEY: 'a b' }, KEY_RULE],
    ['a missing AUTH_TOKEN', { INPUT_AUTH_TOKEN: undefined }, NO_TOKEN],
    ['a blank AUTH_TOKEN', { INPUT_AUTH_TOKEN: '\n' }, NO_TOKEN],
  ]) {
    test(`the ${stateName} state fails on ${name} and does nothing`, async () => {
      await early({ env: { ...state, ...env } }, message);
    });
  }
}

// Failures of Cloud KMS or of the key: one error, no summary, never the token.
async function lookupFailing(routes, message, expected = ['list']) {
  for (const [, state] of STATES) {
    const r = await go({ routes, env: state });
    assert.equal(r.code, 1);
    assert.equal(r.stdout, command('error', message));
    assert.equal(r.stderr, '');
    assert.equal(r.summary, '');
    assert.equal(r.args, '');
    assert.equal(r.signed, false);
    assert.equal(r.calls.some((call) => call.route === 'sign'), false);
    assert.doesNotMatch(r.stdout, new RegExp(TOKEN));
    assert.deepEqual(r.calls.map((call) => call.route), expected);
  }
}

for (const [name, versions, message] of [
  ['no enabled version', {}, `The key ${KEY} in ${KEY_RING} has 0 enabled versions; expected one.`],
  ['two enabled versions', { cryptoKeyVersions: [versionOf(), versionOf({ name: `${HSM_KEY_NAME}/cryptoKeyVersions/2` })] },
    `The key ${KEY} in ${KEY_RING} has 2 enabled versions; expected one.`],
  ['another algorithm', { cryptoKeyVersions: [versionOf({ algorithm: 'RSA_SIGN_PKCS1_2048_SHA256' })] },
    `The key version ${VERSION} has the algorithm RSA_SIGN_PKCS1_2048_SHA256; expected ${ALGORITHM}.`],
  ['a software key', { cryptoKeyVersions: [versionOf({ protectionLevel: 'SOFTWARE' })] },
    `The key version ${VERSION} has the protection level SOFTWARE; expected HSM.`],
  ['a version of another key', { cryptoKeyVersions: [versionOf({ name: `${KEY_RING}/cryptoKeys/other/cryptoKeyVersions/1` })] },
    `GET ${LIST_URL} answered HTTP 200 without a key version name of ${HSM_KEY_NAME}.`],
  ['a list that is not a list', { cryptoKeyVersions: 'x' }, `GET ${LIST_URL} answered HTTP 200 without a list of key `
    + 'versions.'],
]) {
  test(`the key lookup fails on ${name}`, async () => {
    await lookupFailing({ list: () => json(versions) }, message);
  });
}

test('the key lookup fails on an HTTP error with Google\'s message and without the token', async () => {
  const routes = { list: () => json({ error: { code: 403, status: 'PERMISSION_DENIED',
    message: `Permission 'cloudkms.cryptoKeyVersions.list' denied on resource '${HSM_KEY_NAME}'.` } }, 403) };
  await lookupFailing(routes, `GET ${LIST_URL} failed with HTTP 403: Permission 'cloudkms.cryptoKeyVersions.list' `
    + `denied on resource '${HSM_KEY_NAME}'.`);
});

test('the key lookup fails on an HTTP error without a JSON body', async () => {
  await lookupFailing({ publicKey: () => new Response('<html>bad gateway</html>', { status: 502 }) },
    `GET ${PUBLIC_KEY_URL} failed with HTTP 502: no error message`, ['list', 'publicKey']);
});

test('the key lookup fails on a public key without pem or one that cannot be read', async () => {
  await lookupFailing({ publicKey: () => json({ algorithm: ALGORITHM }) },
    `GET ${PUBLIC_KEY_URL} answered HTTP 200 without a public key.`, ['list', 'publicKey']);
  await lookupFailing({ publicKey: () => json({ pem: 'not a key' }) },
    `GET ${PUBLIC_KEY_URL} answered a public key that cannot be read.`, ['list', 'publicKey']);
});

// Failures of asymmetricSign: one error, no summary, never the token.
async function signFailing(routes, message) {
  const r = await emptyGo({ routes });
  assert.equal(r.code, 1);
  assert.equal(r.stdout, command('error', message));
  assert.equal(r.stderr, '');
  assert.equal(r.summary, '');
  assert.doesNotMatch(r.stdout, new RegExp(TOKEN));
}

test('the empty state fails on a network error of asymmetricSign', async () => {
  const routes = { sign: () => {
    throw new TypeError('fetch failed', { cause: new Error('connect ECONNREFUSED') });
  } };
  await signFailing(routes, `POST ${SIGN_URL} failed: fetch failed (connect ECONNREFUSED)`);
});

test('the empty state fails on an answer of asymmetricSign without a signature', async () => {
  await signFailing({ sign: () => json({ name: VERSION }) }, `POST ${SIGN_URL} answered HTTP 200 without a signature.`);
  await signFailing({ sign: () => new Response('not json') },
    `POST ${SIGN_URL} answered HTTP 200 without a signature.`);
});

test('the empty state shows nothing when the signature does not verify', async () => {
  const routes = { sign: (options) => json({ signature: kmsSign(OTHER_KEY.privateKey,
    Buffer.from(JSON.parse(options.body).digest.sha256, 'base64')).toString('base64') }) };
  await signFailing(routes, 'The certificate signed with the HSM key does not verify with the key\'s public '
    + 'key; nothing was created.');
  await signFailing({ sign: () => json({ signature: 'AAAA' }) }, 'The certificate signed with the HSM key does '
    + 'not verify with the key\'s public key; nothing was created.');
});

// ---- The texts of the three states ----

// One fixed input; the expected summaries are written out, not composed from the module.
const FIXED = { pem: CERT_HSM, fingerprint: 'AA:BB', subject: 'CN=x', notBefore: new Date('2026-12-25T10:00:00Z'),
  notAfter: new Date('2056-12-25T10:00:00Z'), version: VERSION };
const FIXED_TABLE = `| | |
|---|---|
| Subject | \`CN=x\` |
| Valid | 2026-12-25T10:00:00Z to 2056-12-25T10:00:00Z (30 years) |
| SHA-256 (Play Console format) | \`AA:BB\` |
| HSM key version | \`${VERSION}\` |

\`\`\`
${CERT_HSM}
\`\`\`
`;
const EMPTY_SUMMARY = `### \`PLAY_UPLOAD_HSM_CERTIFICATE\` is empty: nothing was built or signed

**Reason:** no upload certificate is set: the repository variable \`PLAY_UPLOAD_HSM_CERTIFICATE\` is empty. This run built no bundle and offers no release. It created the upload certificate of the HSM key, below.

**Fix:** set the repository variable \`PLAY_UPLOAD_HSM_CERTIFICATE\`, then start the workflow again.

1. If a certificate of this key is already registered in Play Console, set the variable to exactly that certificate: the upload key certificate downloaded from *Manage Play app signing* in Play Console. Do not use the offered certificate: a new certificate needs an upload key reset.
2. If nothing is registered in Play yet, set it to the offered certificate, start the workflow again and upload that bundle: the first upload registers it.

**The certificate** (its PEM follows the table):

${FIXED_TABLE}`;
const wrongSummary = (reason) => `### \`PLAY_UPLOAD_HSM_CERTIFICATE\` has the wrong content: nothing was signed

**Reason:** wrong content. ${reason} This run signed no bundle and offers no release. It created a new upload certificate of the HSM key, below, and did not change the variable.

**Fix:** replace the repository variable \`PLAY_UPLOAD_HSM_CERTIFICATE\`, then start the workflow again.

1. If a certificate of this key is already registered in Play Console, replace the variable with exactly that certificate: the upload key certificate downloaded from *Manage Play app signing* in Play Console. Do not use the offered certificate: a new certificate needs an upload key reset.
2. If nothing is registered in Play yet, replace it with the offered certificate and register that in Play: start the workflow again and upload that bundle, and the first upload registers it.

**The offered certificate** (its PEM follows the table):

${FIXED_TABLE}`;
const OTHER_REASON = 'The certificate in `PLAY_UPLOAD_HSM_CERTIFICATE` (SHA-256 `AA:BB`) does not belong to the HSM key.';
const MALFORMED_REASON = '`PLAY_UPLOAD_HSM_CERTIFICATE` is not one PEM certificate of an RSA 4096 key, so it holds no '
  + 'certificate of the HSM key.';

const TEXTS = [
  ['empty', { state: 'empty' }, EMPTY_ANNOTATION, EMPTY_SUMMARY],
  ['wrong, another key', { state: 'wrong', previous: 'AA:BB' }, wrongAnnotation(OTHER_DETAIL('AA:BB')),
    wrongSummary(OTHER_REASON)],
  ['wrong, malformed', { state: 'wrong', previous: null }, wrongAnnotation(MALFORMED_DETAIL),
    wrongSummary(MALFORMED_REASON)],
];

test('certificateAnnotation and renderCertificateSummary give the texts of the states', () => {
  for (const [name, decided, annotation, text] of TEXTS) {
    assert.equal(certificateAnnotation(decided), annotation, name);
    assert.equal(renderCertificateSummary({ ...decided, ...FIXED }), text, name);
  }
});

test('the texts say set for the empty state, replace for wrong content, and name the Play cases', () => {
  for (const [name, decided, annotation, text] of TEXTS) {
    for (const part of [annotation, text]) {
      assert.match(part, /already registered/, name);
      assert.match(part, /first upload registers it/, name);
      assert.equal(part.split('upload key reset').length - 1, 1, name);
      assert.doesNotMatch(part, /another upload key|saved/, name);
      if (decided.state === 'empty') {
        assert.match(part, /\bset\b/, name);
        assert.doesNotMatch(part, /replace/i, name);
      } else {
        assert.match(part, /wrong content/, name);
        assert.match(part, /replace/i, name);
        assert.doesNotMatch(part, /\bempty\b/i, name);
        assert.doesNotMatch(part, /\bset\b/i, name);
      }
    }
  }
});

test('certificateState', () => {
  const spki = HSM_KEY.publicKey.export({ type: 'spki', format: 'der' });
  assert.deepEqual(certificateState('', spki), { state: 'empty' });
  for (const value of [CERT_HSM, `note "x"\n${CERT_HSM}\n`, ` \n${CERT_HSM}\n `]) {
    const decided = certificateState(value, spki);
    assert.equal(decided.state, 'correct', value);
    assert.equal(decided.x509.fingerprint256, FP);
  }
  assert.deepEqual(certificateState(CERT_OTHER, spki), { state: 'wrong', previous: FP_OTHER });
  for (const value of [`${CERT_HSM}\n${CERT_OTHER}`, CERT_HSM.replace('-----END', '-----FIN'), 'not a certificate',
    CERT_RSA2048, CERT_EC, ' \n']) {
    assert.deepEqual(certificateState(value, spki), { state: 'wrong', previous: null }, value);
  }
});

// ---- Entry files ----

function start(file, env) {
  const result = spawnSync(process.execPath, [file], { env, encoding: 'utf8' });
  return { code: result.status, stdout: result.stdout };
}

const REMOVED = 'libkmsp11 and its configuration removed, if there were any.\n';

test('sign-bundle-hsm.mjs runs the main step', () => {
  const { paths, env } = setup({ env: { INPUT_KEY_RING: '' } });
  const r = start(MODULE, env);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, `::error::${KEY_RING_RULE}\n`);
  assert.deepEqual(readdirSync(paths.temp), []);
  assert.equal(readFileSync(paths.summary, 'utf8'), '');
});

test('post.mjs only removes the folder kmsp11', () => {
  const { paths, env } = setup();
  const kmsp11 = join(paths.temp, 'kmsp11');
  mkdirSync(join(kmsp11, 'libkmsp11-1.9-linux-amd64'), { recursive: true });
  writeFileSync(join(kmsp11, 'kms.yaml'), '{}', { mode: 0o600 });
  writeFileSync(join(kmsp11, 'libkmsp11-1.9-linux-amd64', 'libkmsp11.so'), '');
  writeFileSync(join(paths.temp, 'other'), 'o');
  let r = start(POST, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, REMOVED);
  assert.equal(existsSync(kmsp11), false);
  assert.deepEqual(readdirSync(paths.temp), ['other']);
  assert.ok(existsSync(paths.credentials));
  for (const file of [join(paths.ctl, 'args.log'), paths.summary]) assert.equal(readFileSync(file, 'utf8'), '', file);
  r = start(POST, env);
  assert.equal(r.code, 0);
  assert.equal(r.stdout, REMOVED);
  const { RUNNER_TEMP, ...withoutTemp } = env;
  r = start(POST, withoutTemp);
  assert.equal(r.code, 1);
  assert.equal(r.stdout, '');
  assert.equal(RUNNER_TEMP, paths.temp);
});
