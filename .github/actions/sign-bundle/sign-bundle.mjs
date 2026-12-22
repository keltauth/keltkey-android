// The signing logic of the job sign of prepare-play.yml (spec play-release-build M5, M16): a JavaScript action of the
// repository on Node.js built-ins only, running jarsigner and keytool of the runner's JDK (M14) with execFile and the
// password only in the tool's environment (T11). It imports nothing from .github/actions/sign/; the helpers both need
// are written in each (T10). The keystore is a new file readable only by its owner (T12). This file is the main step;
// post.mjs is the post step, which only removes the keystore.
import { appendFileSync, existsSync, mkdirSync, readdirSync, realpathSync, rmSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { execFile } from 'node:child_process';
import { X509Certificate } from 'node:crypto';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';

const execFileAsync = promisify(execFile);

export const SECRET_NAMES = ['PLAY_UPLOAD_KEYSTORE_BASE64', 'PLAY_UPLOAD_KEYSTORE_PASSWORD', 'PLAY_UPLOAD_KEY_ALIAS'];
const KEYSTORE = 'play-upload.p12';
const INPUT = 'app-release.aab';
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

export function missingSecrets(inputs) {
  return SECRET_NAMES.filter((name) => isBlank(inputs[name]));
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

export function decodeBase64(text) {
  const value = text.replaceAll('\n', '');
  if (!/^(?:[A-Za-z0-9+/]{4})*(?:[A-Za-z0-9+/]{2}==|[A-Za-z0-9+/]{3}=)?$/.test(value)) return null;
  return Buffer.from(value, 'base64');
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

// jarsigner -verify exits 0 also for an unsigned file; only this line says that the signature verified (T11).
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

export function renderSummary({ file, versionName, versionCode, branch, sha, cn, fingerprint, signed }) {
  // The run's ref is a branch, main or diagnostic/<topic> (prepare-play M15).
  return [
    `### Upload signature of ${file}`,
    '| | |',
    '|---|---|',
    `| Version | \`${versionName}\`, versionCode ${versionCode} |`,
    `| Branch | ${codeCell(branch)} at \`${sha.slice(0, 7)}\` |`,
    `| Upload certificate CN | ${cn} |`,
    `| Upload certificate SHA-256 (Play Console format) | ${fingerprint ? `\`${fingerprint}\`` : '—'} |`,
    `| Signed | ${signed} |`,
  ].map((line) => `${line}\n`).join('');
}

// ---- Effectful functions ----

const messageOf = (error) => String(error?.message ?? error);

class MissingToolError extends Error {}

// A tool that cannot be started (ENOENT, EACCES) is missing on the runner image. Any other failure (a non-zero exit, a
// signal, an exceeded buffer) gives ok: false with the tool's output.
async function call(file, args, { cwd, env }) {
  try {
    const { stdout, stderr } = await execFileAsync(file, args,
      { cwd, env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
    return { ok: true, stdout, stderr };
  } catch (error) {
    if (error.code === 'ENOENT' || error.code === 'EACCES') {
      throw new MissingToolError(`${file} is missing on this runner image (not on PATH).`);
    }
    return { ok: false,
      stdout: typeof error.stdout === 'string' ? error.stdout : '',
      stderr: typeof error.stderr === 'string' ? error.stderr : `${messageOf(error)}\n` };
  }
}

// The checks of the sign phase in order. Returns true when all pass; a failed check sets row.reason and gives its
// error. A missing tool throws to run().
async function checks(row, { env, out, keystore, secrets, output }) {
  const workspace = env.GITHUB_WORKSPACE;
  // keytool and jarsigner are found on the PATH of the child environment.
  const tool = (name, args, extra) => call(name, args, { cwd: workspace, env: childEnv(env, extra) });
  const fail = (message) => {
    row.reason = message;
    out.stdout(command('error', message));
    return false;
  };
  const password = { PLAY_UPLOAD_KEYSTORE_PASSWORD: secrets.PLAY_UPLOAD_KEYSTORE_PASSWORD };
  const alias = secrets.PLAY_UPLOAD_KEY_ALIAS;

  // 1. The artifact holds exactly the unsigned release bundle.
  const dir = join(workspace, 'unsigned');
  const files = existsSync(dir) ? readdirSync(dir) : [];
  if (files.length !== 1 || files[0] !== INPUT) return fail(`The artifact does not hold exactly ${INPUT}.`);

  // 2. The upload certificate. keytool's output is never printed.
  const exported = await tool('keytool', ['-exportcert', '-rfc', '-keystore', keystore, '-storetype', 'PKCS12',
    '-alias', alias, '-storepass:env', 'PLAY_UPLOAD_KEYSTORE_PASSWORD'], password);
  if (!exported.ok) {
    return fail('keytool could not read the upload certificate from the keystore; check PLAY_UPLOAD_KEY_ALIAS and '
      + 'PLAY_UPLOAD_KEYSTORE_PASSWORD.');
  }
  const [block] = pemBlocks(exported.stdout);
  if (block === undefined) return fail('keytool printed no certificate for the upload keystore.');
  const certificate = new X509Certificate(block);
  row.fingerprint = certificate.fingerprint256;
  row.cn = cnCell(certificate.toLegacyObject().subject.CN);

  // 3. Sign. In PKCS12 the key password is the store password (play-release-build M15); -keypass:env stops jarsigner
  // from asking for it on standard input.
  mkdirSync(join(workspace, 'signed'), { recursive: true });
  const sign = await tool('jarsigner', ['-keystore', keystore, '-storetype', 'PKCS12',
    '-storepass:env', 'PLAY_UPLOAD_KEYSTORE_PASSWORD', '-keypass:env', 'PLAY_UPLOAD_KEYSTORE_PASSWORD',
    '-sigalg', 'SHA256withRSA', '-digestalg', 'SHA-256', '-signedjar', output, `unsigned/${INPUT}`, alias], password);
  out.stdout(sign.stdout + sign.stderr);
  if (!sign.ok) {
    return fail(`jarsigner could not sign ${INPUT}. The upload key must be an RSA key (TECHNICAL.md, Release `
      + 'procedure (Google Play)).');
  }

  // 4. The signature verifies.
  const verify = await tool('jarsigner', ['-verify', output]);
  out.stdout(verify.stdout + verify.stderr);
  if (!verify.ok || !jarVerified(verify.stdout)) return fail(`jarsigner could not verify ${output}.`);

  // 5. Exactly one signing certificate, the keystore's; a certificate printed twice counts once.
  const printed = await tool('keytool', ['-printcert', '-rfc', '-jarfile', output]);
  if (!printed.ok) return fail(`keytool could not read the signers of ${output}.`);
  const signers = new Set(pemBlocks(printed.stdout).map((pem) => new X509Certificate(pem).fingerprint256));
  if (signers.size !== 1) return fail(`${output} has ${signers.size} signing certificates; expected one.`);
  if (!signers.has(row.fingerprint)) return fail(`${output} is not signed with the upload keystore's certificate.`);

  // 6. Done.
  row.signed = 'yes, with jarsigner (SHA256withRSA, SHA-256)';
  out.stdout(`Signed ${output}.\n`);
  return true;
}

// The main step. Returns 0 or 1. Once the sign phase has started, the job summary and the fingerprint's log line are
// written also when it fails, after the failure's error, and a failure deletes signed/, so nothing is uploaded.
export async function run({ env, out = defaultOut }) {
  const input = (name) => env[`INPUT_${name}`];
  const error = (message) => (out.stdout(command('error', message)), 1);
  let row = null;
  let summary = null;
  try {
    // Only the names of blank secrets are printed, never a value.
    const secrets = Object.fromEntries(SECRET_NAMES.map((name) => [name, input(name)]));
    const missing = missingSecrets(secrets);
    if (missing.length > 0) {
      return error(`Missing secrets of the environment google-play: ${missing.join(', ')}. See TECHNICAL.md, Release `
        + 'procedure (Google Play).');
    }

    // The inputs name the signed file and fill the summary; they are never trimmed.
    const applicationId = input('APPLICATION_ID') ?? '';
    const versionCode = input('VERSION_CODE') ?? '';
    const versionName = input('VERSION_NAME') ?? '';
    if (!isAppId(applicationId)) return error('APPLICATION_ID is not an app id.');
    if (!isVersionCode(versionCode)) return error('VERSION_CODE is not a versionCode.');
    if (!isVersionName(versionName)) return error('VERSION_NAME is not a version name.');

    // The upload keystore, a new file readable only by its owner (play-release-build T12).
    const keystore = join(env.RUNNER_TEMP, KEYSTORE);
    const buffer = decodeBase64(secrets.PLAY_UPLOAD_KEYSTORE_BASE64);
    if (buffer === null) return error('PLAY_UPLOAD_KEYSTORE_BASE64 is not valid Base64.');
    writeFileSync(keystore, buffer, { flag: 'wx', mode: 0o600 });
    out.stdout('Upload keystore decoded.\n');

    // The sign phase: from here on the summary is written.
    const file = `${applicationId}-${versionName}.aab`;
    const output = `signed/${file}`;
    summary = { file, versionName, versionCode };
    row = { fingerprint: null, cn: '—', signed: '', reason: '', passed: false };
    row.passed = await checks(row, { env, out, keystore, secrets, output });
    return row.passed ? 0 : 1;
  } catch (thrown) {
    if (thrown instanceof MissingToolError) {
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
      if (row.fingerprint !== null) {
        out.stdout(`Upload certificate SHA-256 (Play Console format): ${row.fingerprint}\n`);
      }
    }
  }
}

// Only when Node.js started this file, so the tests can import it.
if (process.argv[1] && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = await run({ env: process.env });
}
