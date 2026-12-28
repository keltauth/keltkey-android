// The signing logic of the job sign of prepare-play-hsm.yml (spec cloud-hsm-signing M20, T4): a JavaScript action of
// the repository on Node.js built-ins only. It reads the public key of the HSM key through Cloud KMS and compares it
// with PLAY_UPLOAD_HSM_CERTIFICATE (certificate-by-state M1, M2, T1, T3). When the certificate belongs to the key, it
// signs the bundle with jarsigner through the JDK's SunPKCS11 provider and Google's PKCS #11 library libkmsp11 (M19,
// T5), so the key never leaves Cloud HSM (M1); when the variable is empty or holds anything else, it builds the key's
// self-signed upload certificate in this file, has Cloud KMS sign it, shows it in the job summary and fails (M26, T6;
// certificate-by-state M3, M5-M8). It imports nothing from .github/actions/sign/; the helpers it needs are written in
// this file (play-release-build T10). This file is the main step; post.mjs is the post step, which only removes
// $RUNNER_TEMP/kmsp11/. The Google credentials come from google-github-actions/auth (cloud-hsm-signing §4.2,
// variant A). When the action signs, it writes the output certificate-sha256 after the signer check
// (release-text-hashes M1, T2).
import { appendFileSync, existsSync, mkdirSync, readFileSync, readdirSync, realpathSync, rmSync, statSync,
  writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { execFile } from 'node:child_process';
import { X509Certificate, createHash, createPublicKey, randomBytes } from 'node:crypto';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';

const execFileAsync = promisify(execFile);

// The reviewed release of libkmsp11 (T5); a new release changes both constants in a reviewed pull request.
export const LIBKMSP11_URL = 'https://github.com/GoogleCloudPlatform/kms-integrations/releases/download/pkcs11-v1.9/'
  + 'libkmsp11-1.9-linux-amd64.tar.gz';
export const LIBKMSP11_SHA256 = '5397f965073cd5d1e2c43e5148f102f31a7c835902f97eb41c7c9c0f1b876a40';
const ARCHIVE = 'libkmsp11-1.9-linux-amd64.tar.gz';
const LIBRARY = 'libkmsp11-1.9-linux-amd64/libkmsp11.so';
// The library ignores any PIN (§14 item 5); keytool and jarsigner still want a store password.
const PIN = 'unused';
const ALGORITHM = 'RSA_SIGN_PKCS1_4096_SHA256';
const KMS = 'https://cloudkms.googleapis.com/v1/';
const TIMEOUT = 60000;
const INPUT = 'app-release.aab';
const SEE = 'See TECHNICAL.md, Signing with the Cloud HSM key.';
const VARIABLE = '`PLAY_UPLOAD_HSM_CERTIFICATE`';
const defaultOut = { stdout: (text) => process.stdout.write(text), stderr: (text) => process.stderr.write(text) };

// ---- Pure functions ----

// The whitespace of String.prototype.trim().
export function isBlank(value) {
  return value === undefined || value.trim() === '';
}

export function escapeData(text) {
  return String(text).replaceAll('%', '%25').replaceAll('\r', '%0D').replaceAll('\n', '%0A');
}

export function command(kind, message) {
  return `::${kind}::${escapeData(message)}\n`;
}

// The app id pattern of buildSrc's AppIds.kt.
export function isAppId(value) {
  return /^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$/.test(value);
}

// Play's largest versionCode is 2100000000.
export function isVersionCode(value) {
  return /^[1-9][0-9]{0,9}$/.test(value) && Number(value) <= 2100000000;
}

export function isVersionName(value) {
  return /^[A-Za-z0-9][A-Za-z0-9._-]{0,49}$/.test(value);
}

export function isKeyRing(value) {
  return /^projects\/[a-z][a-z0-9-]{4,28}[a-z0-9]\/locations\/[a-z0-9-]+\/keyRings\/[A-Za-z0-9_-]{1,63}$/.test(value);
}

export function isKey(value) {
  return /^[A-Za-z0-9_-]{1,63}$/.test(value);
}

export function childEnv(env, extra = {}) {
  const result = {};
  for (const [key, value] of Object.entries(env)) {
    if (!/^(INPUT|ACTIONS)_/.test(key)) result[key] = value;
  }
  return { ...result, ...extra };
}

// The PEM certificates in a tool's output, in order.
export function pemBlocks(text) {
  return text.match(/-----BEGIN CERTIFICATE-----[\s\S]*?-----END CERTIFICATE-----/g) ?? [];
}

// PLAY_UPLOAD_HSM_CERTIFICATE: exactly one PEM certificate block of an RSA 4096 key, else null (§7.2).
export function uploadCertificate(value) {
  const blocks = pemBlocks(value);
  if (blocks.length !== 1) return null;
  let certificate;
  try {
    certificate = new X509Certificate(blocks[0]);
  } catch {
    return null;
  }
  const { publicKey } = certificate;
  return publicKey.asymmetricKeyType === 'rsa' && publicKey.asymmetricKeyDetails.modulusLength === 4096
    ? certificate : null;
}

// The state of PLAY_UPLOAD_HSM_CERTIFICATE against the DER SubjectPublicKeyInfo of the HSM key's version
// (certificate-by-state T2): empty is the empty string only; a whitespace-only value is malformed.
export function certificateState(value, spki) {
  if (value === '') return { state: 'empty' };
  const x509 = uploadCertificate(value);
  if (x509 === null) return { state: 'wrong', previous: null };
  if (!x509.publicKey.export({ type: 'spki', format: 'der' }).equals(spki)) {
    return { state: 'wrong', previous: x509.fingerprint256 };
  }
  return { state: 'correct', x509 };
}

// The annotation of a run that created a certificate, one line (certificate-by-state M5, M7, M8).
export function certificateAnnotation({ state, previous }) {
  if (state === 'empty') {
    return 'The repository variable PLAY_UPLOAD_HSM_CERTIFICATE is empty, so no upload certificate is set: this run '
      + 'built no bundle and created the upload certificate of the HSM key. Set the variable, then start the workflow '
      + 'again. (1) If a certificate of this key is already registered in Play Console, set the variable to exactly '
      + 'that certificate, not to the one this run offers: a new certificate needs an upload key reset. (2) If nothing '
      + 'is registered in Play yet, set it to the offered certificate, start the workflow again and upload that '
      + `bundle: the first upload registers it. The summary of sign shows the certificate. ${SEE}`;
  }
  const detail = previous === null
    ? 'it is not one PEM certificate of an RSA 4096 key, so it holds no certificate of the HSM key'
    : `the certificate in it (SHA-256 ${previous}) does not belong to the HSM key`;
  return `PLAY_UPLOAD_HSM_CERTIFICATE has the wrong content: ${detail}. Nothing was signed. Replace the variable, then `
    + 'start the workflow again. (1) If a certificate of this key is already registered in Play Console, replace the '
    + 'variable with exactly that certificate, not with the one this run offers: a new certificate needs an upload key '
    + 'reset. (2) If nothing is registered in Play yet, replace it with the offered certificate and register that in '
    + 'Play: start the workflow again and upload that bundle, and the first upload registers it. The summary of sign '
    + `offers the certificate. ${SEE}`;
}

// The entries of keytool -list -rfc: each alias with the PEM blocks of its chain.
export function listEntries(text) {
  return text.split(/^Alias name: /m).slice(1).map((part) => {
    const end = part.indexOf('\n');
    return { alias: (end === -1 ? part : part.slice(0, end)).replace(/\r$/, ''), certificates: pemBlocks(part) };
  });
}

// jarsigner -verify exits 0 also for an unsigned file; only this line says that the signature verified.
export function jarVerified(stdout) {
  return stdout.split('\n').some((line) => line.trim() === 'jar verified.');
}

// A value as a Markdown code span in a table cell: the fence is longer than any backtick run in it, | is escaped.
export function codeCell(value) {
  let fence = '`';
  while (value.includes(fence)) fence += '`';
  const span = fence.length === 1 ? fence + value + fence : `${fence} ${value} ${fence}`;
  return span.replaceAll('|', '\\|');
}

// cn is the CN of a certificate's toLegacyObject().subject: a string, an array of strings, or undefined.
export function cnCell(cn) {
  const values = [cn ?? []].flat();
  return values.length === 0 ? '— (the DN has no CN)' : values.map(codeCell).join(', ');
}

// The certificate's subject (M26).
export function subjectCn(developerName) {
  return `${developerName} upload key (Cloud HSM)`;
}

// ---- DER (the upload certificate, T6) ----

// The short form below 128, else the long form with one or two length bytes.
export function derLength(length) {
  if (length < 0x80) return Buffer.from([length]);
  if (length < 0x100) return Buffer.from([0x81, length]);
  if (length < 0x10000) return Buffer.from([0x82, length >> 8, length & 0xff]);
  throw new RangeError(`DER length ${length} is too large.`);
}

export function der(tag, ...parts) {
  const content = Buffer.concat(parts);
  return Buffer.concat([Buffer.from([tag]), derLength(content.length), content]);
}

const sequence = (...parts) => der(0x30, ...parts);
const set = (...parts) => der(0x31, ...parts);
const explicit = (number, ...parts) => der(0xa0 + number, ...parts);
const utf8String = (text) => der(0x0c, Buffer.from(text, 'utf8'));
const bitString = (bytes) => der(0x03, Buffer.from([0]), bytes);
const octetString = (bytes) => der(0x04, bytes);

// A non-negative INTEGER from big-endian bytes: no superfluous leading zero, a zero byte before a set high bit.
export function derInteger(bytes) {
  let start = 0;
  while (start < bytes.length - 1 && bytes[start] === 0) start += 1;
  const value = bytes.subarray(start);
  return der(0x02, Buffer.from(value[0] & 0x80 ? [0] : []), value);
}

export function derOid(dotted) {
  const [first, second, ...rest] = dotted.split('.').map(Number);
  const bytes = [];
  for (const arc of [first * 40 + second, ...rest]) {
    const groups = [arc & 0x7f];
    for (let value = Math.floor(arc / 128); value > 0; value = Math.floor(value / 128)) {
      groups.unshift((value & 0x7f) | 0x80);
    }
    bytes.push(...groups);
  }
  return der(0x06, Buffer.from(bytes));
}

// RFC 5280: UTCTime before 2050, GeneralizedTime from 2050 on; seconds, UTC.
export function derTime(date) {
  const text = date.toISOString().replace(/[-:T]/g, '').replace(/\.\d{3}Z$/, 'Z');
  return date.getUTCFullYear() < 2050 ? der(0x17, Buffer.from(text.slice(2), 'ascii'))
    : der(0x18, Buffer.from(text, 'ascii'));
}

const SHA256_WITH_RSA = sequence(derOid('1.2.840.113549.1.1.11'), Buffer.from([0x05, 0x00]));

// 16 random bytes as a positive serial of exactly 16 bytes: the high bit clear, the first byte not zero.
export function serialNumber(random = randomBytes(16)) {
  const serial = Buffer.from(random);
  serial[0] = (serial[0] & 0x7f) || 1;
  return serial;
}

// From now, in whole seconds, to the same moment 30 years later (M26).
export function validity(now) {
  const notBefore = new Date(Math.floor(now.getTime() / 1000) * 1000);
  const notAfter = new Date(notBefore);
  notAfter.setUTCFullYear(notAfter.getUTCFullYear() + 30);
  return { notBefore, notAfter };
}

// The to-be-signed part of an X.509 v3 certificate, issuer = subject = one CN, with a Subject Key Identifier (the SHA-1
// of the subject public key's bit string, which for RSA is the PKCS #1 key).
export function tbsCertificate({ serial, cn, notBefore, notAfter, publicKey }) {
  const name = sequence(set(sequence(derOid('2.5.4.3'), utf8String(cn))));
  const keyId = createHash('sha1').update(publicKey.export({ type: 'pkcs1', format: 'der' })).digest();
  return sequence(
    explicit(0, derInteger(Buffer.from([2]))),
    derInteger(serial),
    SHA256_WITH_RSA,
    name,
    sequence(derTime(notBefore), derTime(notAfter)),
    name,
    publicKey.export({ type: 'spki', format: 'der' }),
    explicit(3, sequence(sequence(derOid('2.5.29.14'), octetString(octetString(keyId))))),
  );
}

export function certificateDer(tbs, signature) {
  return sequence(tbs, SHA256_WITH_RSA, bitString(signature));
}

// ---- Summaries ----

export function renderSummary({ file, versionName, versionCode, branch, sha, cn, fingerprint, hsmKey, signed }) {
  // The run's ref is a branch, main or diagnostic/<topic> (prepare-play M15).
  return [
    `### Upload signature of ${file}`,
    '| | |',
    '|---|---|',
    `| Version | \`${versionName}\`, versionCode ${versionCode} |`,
    `| Branch | ${codeCell(branch)} at \`${sha.slice(0, 7)}\` |`,
    `| Upload certificate CN | ${cn} |`,
    `| Upload certificate SHA-256 (Play Console format) | ${fingerprint ? `\`${fingerprint}\`` : '—'} |`,
    `| HSM key | ${codeCell(hsmKey)} |`,
    `| Signed | ${signed} |`,
  ].map((line) => `${line}\n`).join('');
}

const utc = (date) => date.toISOString().replace(/\.\d{3}Z$/, 'Z');

export function renderCertificateSummary({ state, previous, pem, fingerprint, subject, notBefore, notAfter, version }) {
  const table = [
    '| | |',
    '|---|---|',
    `| Subject | ${codeCell(subject)} |`,
    `| Valid | ${utc(notBefore)} to ${utc(notAfter)} (30 years) |`,
    `| SHA-256 (Play Console format) | \`${fingerprint}\` |`,
    `| HSM key version | ${codeCell(version)} |`,
  ];
  const head = state === 'empty' ? [
    `### ${VARIABLE} is empty: nothing was built or signed`,
    '',
    `**Reason:** no upload certificate is set: the repository variable ${VARIABLE} is empty. This run built no bundle `
      + 'and offers no release. It created the upload certificate of the HSM key, below.',
    '',
    `**Fix:** set the repository variable ${VARIABLE}, then start the workflow again.`,
    '',
    '1. If a certificate of this key is already registered in Play Console, set the variable to exactly that '
      + 'certificate: the upload key certificate downloaded from *Manage Play app signing* in Play Console. Do not use '
      + 'the offered certificate: a new certificate needs an upload key reset.',
    '2. If nothing is registered in Play yet, set it to the offered certificate, start the workflow again and upload '
      + 'that bundle: the first upload registers it.',
    '',
    '**The certificate** (its PEM follows the table):',
  ] : [
    `### ${VARIABLE} has the wrong content: nothing was signed`,
    '',
    `**Reason:** wrong content. ${previous === null
      ? `${VARIABLE} is not one PEM certificate of an RSA 4096 key, so it holds no certificate of the HSM key.`
      : `The certificate in ${VARIABLE} (SHA-256 \`${previous}\`) does not belong to the HSM key.`} This run signed no `
      + 'bundle and offers no release. It created a new upload certificate of the HSM key, below, and did not change '
      + 'the variable.',
    '',
    `**Fix:** replace the repository variable ${VARIABLE}, then start the workflow again.`,
    '',
    '1. If a certificate of this key is already registered in Play Console, replace the variable with exactly that '
      + 'certificate: the upload key certificate downloaded from *Manage Play app signing* in Play Console. Do not use '
      + 'the offered certificate: a new certificate needs an upload key reset.',
    '2. If nothing is registered in Play yet, replace it with the offered certificate and register that in Play: start '
      + 'the workflow again and upload that bundle, and the first upload registers it.',
    '',
    '**The offered certificate** (its PEM follows the table):',
  ];
  return [...head, '', ...table, '', '```', pem.trimEnd(), '```'].map((line) => `${line}\n`).join('');
}

// ---- Effectful functions ----

const messageOf = (error) => String(error?.message ?? error);
// fetch's own message is "fetch failed"; the reason is in its cause.
const networkMessage = (error) => messageOf(error) + (error?.cause ? ` (${messageOf(error.cause)})` : '');

class MissingToolError extends Error {}
// An expected failure: its message is the annotation and the summary's reason.
class Failure extends Error {}

// A tool that cannot be started (ENOENT, EACCES) is missing on the runner image. Any other failure (a non-zero exit, a
// signal, an exceeded buffer) gives ok: false with the tool's output and its exit status (or the signal or error code).
async function call(file, args, { cwd, env }) {
  try {
    const { stdout, stderr } = await execFileAsync(file, args,
      { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
    return { ok: true, stdout, stderr };
  } catch (error) {
    if (error.code === 'ENOENT' || error.code === 'EACCES') {
      throw new MissingToolError(`${file} is missing on this runner image (not on PATH).`);
    }
    return { ok: false, status: error.code ?? error.signal,
      stdout: typeof error.stdout === 'string' ? error.stdout : '',
      stderr: typeof error.stderr === 'string' ? error.stderr : `${messageOf(error)}\n` };
  }
}

// The inputs every run needs, never trimmed; the first rule that fails throws its message. The certificate is not
// checked here: its state decides what the run does.
function readSettings(env) {
  const input = (name) => env[`INPUT_${name}`] ?? '';
  const keyRing = input('KEY_RING');
  if (!isKeyRing(keyRing)) {
    throw new Failure('The repository variable PLAY_UPLOAD_HSM_KEY_RING is not a Cloud KMS key ring name. '
      + SEE);
  }
  const key = input('KEY');
  if (!isKey(key)) {
    throw new Failure(`The repository variable PLAY_UPLOAD_HSM_KEY is not a Cloud KMS key id. ${SEE}`);
  }
  const token = input('AUTH_TOKEN');
  if (isBlank(token)) {
    throw new Failure('No Google access token: the step google-github-actions/auth did not run.');
  }
  return { keyRing, key, token, certificate: input('CERTIFICATE') };
}

// The inputs of signing, when the certificate belongs to the key.
function readBundleSettings(env) {
  const input = (name) => env[`INPUT_${name}`] ?? '';
  const applicationId = input('APPLICATION_ID');
  const versionCode = input('VERSION_CODE');
  const versionName = input('VERSION_NAME');
  if (!isAppId(applicationId)) throw new Failure('APPLICATION_ID is not an app id.');
  if (!isVersionCode(versionCode)) throw new Failure('VERSION_CODE is not a versionCode.');
  if (!isVersionName(versionName)) throw new Failure('VERSION_NAME is not a version name.');
  const credentials = env.GOOGLE_APPLICATION_CREDENTIALS;
  if (isBlank(credentials) || !existsSync(credentials) || !statSync(credentials).isFile()) {
    throw new Failure('No Google credentials: the step google-github-actions/auth did not run.');
  }
  return { applicationId, versionCode, versionName };
}

// The name of the upload certificate's subject, when the run creates a certificate.
function readDeveloperName(env) {
  const developerName = env.INPUT_DEVELOPER_NAME ?? '';
  if (isBlank(developerName)) {
    throw new Failure('DEVELOPER_NAME is not set; the upload certificate\'s subject needs it.');
  }
  const length = [...subjectCn(developerName)].length;
  if (length > 64) {
    throw new Failure(`The subject CN ${subjectCn(developerName)} has ${length} characters, more than `
      + 'the 64 of X.520; shorten DEVELOPER_NAME.');
  }
  return developerName;
}

// Signing (cloud-hsm-signing §7.3). Returns when the bundle is signed and checked; a failed check throws its Failure.
async function signBundle(row, settings, { env, out, sha256, output }) {
  const workspace = env.GITHUB_WORKSPACE;
  const dir = join(env.RUNNER_TEMP, 'kmsp11');
  const config = join(dir, 'kms.yaml');
  const cfg = join(dir, 'pkcs11.cfg');
  // The tools are found on the PATH of the child environment, which keeps GOOGLE_APPLICATION_CREDENTIALS.
  const tool = (name, args, extra) => call(name, args, { cwd: workspace, env: childEnv(env, extra) });
  const pkcs11 = { KMS_PKCS11_CONFIG: config, KMSP11_PIN: PIN };
  const store = ['-keystore', 'NONE', '-storetype', 'PKCS11', '-addprovider', 'SunPKCS11', '-providerArg', cfg,
    '-storepass:env', 'KMSP11_PIN'];
  const { keyRing, key } = settings;

  // 1. The artifact holds exactly the unsigned release bundle.
  const unsigned = join(workspace, 'unsigned');
  const files = existsSync(unsigned) ? readdirSync(unsigned) : [];
  if (files.length !== 1 || files[0] !== INPUT) throw new Failure(`The artifact does not hold exactly ${INPUT}.`);

  // 2. The library, the reviewed release only (T5). curl of the runner image downloads it, HTTPS only, also after the
  // redirect, into the archive, which is created first with mode 0600; nothing in it is used before its SHA-256 matches.
  mkdirSync(dir, { recursive: true, mode: 0o700 });
  const archive = join(dir, ARCHIVE);
  writeFileSync(archive, '', { flag: 'wx', mode: 0o600 });
  const downloaded = await tool('curl', ['--proto', '=https', '--proto-redir', '=https', '--location', '--fail',
    '--silent', '--show-error', '--max-time', String(TIMEOUT / 1000), '--output', archive, LIBKMSP11_URL]);
  if (!downloaded.ok) {
    throw new Failure(`Could not download libkmsp11: GET ${LIBKMSP11_URL} failed: curl exited with status `
      + `${downloaded.status}: ${downloaded.stderr.trim() || 'no message'}`);
  }
  const actual = createHash('sha256').update(readFileSync(archive)).digest('hex');
  if (actual !== sha256) throw new Failure(`libkmsp11 has SHA-256 ${actual}, expected ${sha256}; nothing was signed.`);
  const extracted = await tool('tar', ['-xzf', archive, '-C', dir]);
  if (!extracted.ok) {
    out.stdout(extracted.stdout + extracted.stderr);
    throw new Failure('tar could not extract libkmsp11.');
  }
  out.stdout('libkmsp11 downloaded; its SHA-256 is the reviewed one.\n');

  // 3. The library's configuration, as JSON, which YAML accepts; only the owner can write it. generate_certs and
  // allow_software_keys stay off, so the library offers only HSM keys, and only with this certificate.
  writeFileSync(config, `${JSON.stringify({ tokens: [{ key_ring: keyRing, certs: [settings.certificate] }] })}\n`,
    { flag: 'wx', mode: 0o600 });
  writeFileSync(cfg, `name = kms\nlibrary = ${join(dir, LIBRARY)}\n`, { flag: 'wx', mode: 0o600 });

  // 4. The key store holds exactly the HSM key with the configured certificate (§7.4). keytool's output holds no
  // secret.
  const listed = await tool('keytool', ['-list', '-rfc', ...store], pkcs11);
  if (!listed.ok) {
    out.stdout(listed.stdout + listed.stderr);
    throw new Failure('Could not reach the HSM key; check the settings PLAY_UPLOAD_HSM_* and the configuration\'s '
      + 'permissions.');
  }
  const entries = listEntries(listed.stdout);
  if (entries.length !== 1 || entries[0].alias !== key || entries[0].certificates.length === 0
    || new X509Certificate(entries[0].certificates[0]).fingerprint256 !== row.fingerprint) {
    throw new Failure(`The HSM key ${key} in ${keyRing} does not match PLAY_UPLOAD_HSM_CERTIFICATE.`);
  }

  // 5. Sign in the HSM.
  mkdirSync(join(workspace, 'signed'), { recursive: true });
  const sign = await tool('jarsigner', [...store, '-sigalg', 'SHA256withRSA', '-digestalg', 'SHA-256',
    '-signedjar', output, `unsigned/${INPUT}`, key], pkcs11);
  out.stdout(sign.stdout + sign.stderr);
  if (!sign.ok) throw new Failure(`jarsigner could not sign ${INPUT} with the HSM key.`);

  // 6. The signature verifies.
  const verify = await tool('jarsigner', ['-verify', output]);
  out.stdout(verify.stdout + verify.stderr);
  if (!verify.ok || !jarVerified(verify.stdout)) throw new Failure(`jarsigner could not verify ${output}.`);

  // 7. Exactly one signing certificate, the configured one; a certificate printed twice counts once.
  const printed = await tool('keytool', ['-printcert', '-rfc', '-jarfile', output]);
  if (!printed.ok) throw new Failure(`keytool could not read the signers of ${output}.`);
  const signers = new Set(pemBlocks(printed.stdout).map((pem) => new X509Certificate(pem).fingerprint256));
  if (signers.size !== 1) throw new Failure(`${output} has ${signers.size} signing certificates; expected one.`);
  if (!signers.has(row.fingerprint)) throw new Failure(`${output} is not signed with PLAY_UPLOAD_HSM_CERTIFICATE.`);

  appendFileSync(env.GITHUB_OUTPUT, `certificate-sha256=${row.fingerprint}\n`);   // release-text-hashes M1, T2
  row.signed = 'yes, with jarsigner and the Cloud HSM key (SHA256withRSA, SHA-256)';
  out.stdout(`Signed ${output}.\n`);
}

// One Cloud KMS REST call. A failure names the method, the URL, the status and Google's error.message, never the token.
async function google(fetch, { method, path, token, body, expect, what }) {
  const url = KMS + path;
  let response;
  let text;
  try {
    response = await fetch(url, { method,
      headers: { Authorization: `Bearer ${token}`,
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
      body: body === undefined ? undefined : JSON.stringify(body), signal: AbortSignal.timeout(TIMEOUT) });
    text = await response.text();
  } catch (error) {
    throw new Failure(`${method} ${url} failed: ${networkMessage(error)}`);
  }
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    // Not JSON: handled below.
  }
  if (!response.ok) {
    const message = typeof json?.error?.message === 'string' ? json.error.message : 'no error message';
    throw new Failure(`${method} ${url} failed with HTTP ${response.status}: ${message}`);
  }
  if (json === null || typeof json !== 'object' || !expect(json)) {
    throw new Failure(`${method} ${url} answered HTTP ${response.status} without ${what}.`);
  }
  return json;
}

// Exactly one enabled version, RSA 4096 in the HSM, and its public key.
async function lookUpKey({ keyRing, key, token }, fetch) {
  const keyPath = `${keyRing}/cryptoKeys/${key}`;

  // 1. Exactly one enabled version, RSA 4096 in the HSM.
  const listPath = `${keyPath}/cryptoKeyVersions?filter=state%3DENABLED`;
  const { cryptoKeyVersions: versions = [] } = await google(fetch, { method: 'GET', path: listPath, token,
    expect: (json) => json.cryptoKeyVersions === undefined || Array.isArray(json.cryptoKeyVersions),
    what: 'a list of key versions' });
  if (versions.length !== 1) {
    throw new Failure(`The key ${key} in ${keyRing} has ${versions.length} enabled versions; expected one.`);
  }
  const [version] = versions;
  const prefix = `${keyPath}/cryptoKeyVersions/`;
  if (typeof version?.name !== 'string' || !version.name.startsWith(prefix)
    || !/^[0-9]+$/.test(version.name.slice(prefix.length))) {
    throw new Failure(`GET ${KMS}${listPath} answered HTTP 200 without a key version name of ${keyPath}.`);
  }
  if (version.algorithm !== ALGORITHM) {
    throw new Failure(`The key version ${version.name} has the algorithm ${version.algorithm}; expected ${ALGORITHM}.`);
  }
  if (version.protectionLevel !== 'HSM') {
    throw new Failure(`The key version ${version.name} has the protection level ${version.protectionLevel}; expected `
      + 'HSM.');
  }

  // 2. Its public key.
  const { pem } = await google(fetch, { method: 'GET', path: `${version.name}/publicKey`, token,
    expect: (json) => typeof json.pem === 'string', what: 'a public key' });
  let publicKey;
  try {
    publicKey = createPublicKey(pem);
  } catch {
    throw new Failure(`GET ${KMS}${version.name}/publicKey answered a public key that cannot be read.`);
  }
  return { version, publicKey, spki: publicKey.export({ type: 'spki', format: 'der' }) };
}

// Creating the upload certificate (cloud-hsm-signing §7.5): nothing is written but the job summary, then it fails.
async function createCertificate(settings, { version, publicKey, spki }, decided, { env, out, fetch }) {
  const { token } = settings;
  const developerName = readDeveloperName(env);

  // 3. and 4. The to-be-signed part, signed in the HSM.
  const cn = subjectCn(developerName);
  const { notBefore, notAfter } = validity(new Date());
  const tbs = tbsCertificate({ serial: serialNumber(), cn, notBefore, notAfter, publicKey });
  const { signature } = await google(fetch, { method: 'POST', path: `${version.name}:asymmetricSign`, token,
    body: { digest: { sha256: createHash('sha256').update(tbs).digest('base64') } },
    expect: (json) => typeof json.signature === 'string', what: 'a signature' });

  // 5. The result parses, verifies with the key and has its public key and subject.
  let certificate = null;
  try {
    certificate = new X509Certificate(certificateDer(tbs, Buffer.from(signature, 'base64')));
  } catch {
    // Checked below.
  }
  if (certificate === null || !certificate.verify(publicKey)
    || !certificate.publicKey.export({ type: 'spki', format: 'der' }).equals(spki)
    || certificate.toLegacyObject().subject.CN !== cn) {
    throw new Failure('The certificate signed with the HSM key does not verify with the key\'s public key; nothing was '
      + 'created.');
  }

  // 6. The summary, the log and the failure.
  appendFileSync(env.GITHUB_STEP_SUMMARY, renderCertificateSummary({ state: decided.state,
    previous: decided.previous ?? null, pem: certificate.toString(), fingerprint: certificate.fingerprint256,
    subject: `CN=${cn}`, notBefore, notAfter, version: version.name }));
  out.stdout('Upload certificate created; its PEM is in the job summary.\n'
    + `Upload certificate SHA-256 (Play Console format): ${certificate.fingerprint256}\n`);
  throw new Failure(certificateAnnotation(decided));
}

// The main step. Returns 0 or 1. Once the sign phase has started, the job summary and the fingerprint's log
// line are written also when it fails, after the failure's error, and a failure deletes signed/, so nothing is
// uploaded. fetch and sha256 are parameters for the tests only.
export async function run({ env, out = defaultOut, fetch = globalThis.fetch, sha256 = LIBKMSP11_SHA256 }) {
  let row = null;
  let summary = null;
  try {
    const settings = readSettings(env);
    const key = await lookUpKey(settings, fetch);
    const decided = certificateState(settings.certificate, key.spki);
    if (decided.state !== 'correct') await createCertificate(settings, key, decided, { env, out, fetch }); // throws
    const bundle = readBundleSettings(env);

    // The sign phase: from here on the summary is written.
    const file = `${bundle.applicationId}-${bundle.versionName}.aab`;
    summary = { file, versionName: bundle.versionName, versionCode: bundle.versionCode,
      hsmKey: `${settings.keyRing}/cryptoKeys/${settings.key}` };
    row = { fingerprint: decided.x509.fingerprint256, cn: cnCell(decided.x509.toLegacyObject().subject.CN),
      signed: '', reason: '', passed: false };
    await signBundle(row, settings, { env, out, sha256, output: `signed/${file}` });
    row.passed = true;
    return 0;
  } catch (thrown) {
    if (thrown instanceof Failure) {
      if (row !== null) row.reason = thrown.message;
      out.stdout(command('error', thrown.message));
    } else if (thrown instanceof MissingToolError) {
      out.stdout(command('error', thrown.message));
    } else {
      out.stdout(command('error', `The sign action failed: ${messageOf(thrown)}`));
      out.stderr(`${thrown?.stack ?? thrown}\n`);
    }
    return 1;
  } finally {
    if (row !== null) {
      if (!row.passed) rmSync(join(env.GITHUB_WORKSPACE, 'signed'), { recursive: true, force: true });
      appendFileSync(env.GITHUB_STEP_SUMMARY, renderSummary({ ...summary, branch: env.GITHUB_REF_NAME,
        sha: env.GITHUB_SHA, cn: row.cn, fingerprint: row.fingerprint,
        signed: row.signed || `— (not signed: ${row.reason || 'the job failed'})` }));
      out.stdout(`Upload certificate SHA-256 (Play Console format): ${row.fingerprint}\n`);
    }
  }
}

// Only when Node.js started this file, so the tests can import it.
if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = await run({ env: process.env });
}
