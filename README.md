# sapi

Android app plus a local backend for testing the BCA sandbox balance inquiry. It started as a minimal Hello World app (see git history).

## BCA sandbox test

Uses BCA SNAP OAuth B2B and Banking Balance Inquiry from the BCA Developer API documentation updated 17 March 2025 and Sandbox Guide v1.1, April 2025: https://developer.bca.co.id/en/Dokumentasi

```bash
cd backend
cp env-template.txt .env
openssl rand -hex 32   # save only in TESTER_TOKEN
# Fill BCA sandbox values locally. Never commit or share credentials/private keys.
npm run check
npm start
adb reverse tcp:8787 tcp:8787
```

Build the Android APK as below. Paste only TESTER_TOKEN into the app. BCA success requires responseCode 2001100. The backend is sandbox-only, loopback-only, redacts identity fields, and exposes no transfer endpoint.

For a walkthrough of what the code does and what is untested, see [docs/HOW-IT-WORKS.md](docs/HOW-IT-WORKS.md).

## Path to production

[docs/BCA-PRODUCTION-MAP.md](docs/BCA-PRODUCTION-MAP.md) holds the five-step BCA production cooperation map (from Rapi), and [docs/BCA-PRODUCTION-MAP-CHECKS.md](docs/BCA-PRODUCTION-MAP-CHECKS.md) checks each step against BCA's official pages and the national SNAP standard, including what is blocked on the cooperation application and what can proceed now.

## Getting BCA sandbox credentials, step by step

Sandbox only. Do not use real banking credentials, and never commit or share secrets. Steps marked (unverified) are things I could not confirm from BCA's public pages, so check them on the portal.

Source pages: [How to Use](https://developer.bca.co.id/en/Cara-Penggunaan), [Sandbox](https://developer.bca.co.id/en/Sandbox), [API documentation](https://developer.bca.co.id/en/Dokumentasi) (BCA, read 19 Nov 2026).

1. Register or log in on the BCA Developer API website (https://developer.bca.co.id). BCA emails you a registration link; check spam.
2. Create an application under "My Application" and select the API service you want to try (here: Account Information, Balance Inquiry). BCA's page says an application is confirmed after you answer questions about your product, and you then get a Client ID. How long that takes, and whether a personal account is accepted: (unverified).
3. Copy the security key (Client ID and Client Secret) from "My Application" into `BCA_CLIENT_ID` and `BCA_CLIENT_SECRET`. BCA says to keep the secret private and to reset it if exposed.
4. Make an RSA key pair on your computer for the token signature. BCA's docs say the partner sends BCA a public key, and show a sample that starts with "BEGIN PUBLIC KEY". These openssl commands only make a plain RSA key pair; they do not make a certificate. Whether BCA wants a bare public key or a certificate, the required key size, and where to submit it in the portal are all (unverified):
   ```bash
   cd backend
   openssl genrsa -out bca-sandbox-private.pem 2048
   openssl rsa -in bca-sandbox-private.pem -pubout -out bca-sandbox-public.pem
   ```
   Keep the private key on your computer. `*.pem` is in `.gitignore`.
5. Fill `backend/.env` from `env-template.txt`:
   - `BCA_CLIENT_ID`, `BCA_CLIENT_SECRET`: step 3.
   - `BCA_PRIVATE_KEY_PATH=./bca-sandbox-private.pem`: step 4.
   - `BCA_PARTNER_ID`: BCA's docs call this X-PARTNER-ID, the Corporate ID (max 32 characters). Use the sandbox value shown in BCA's documentation: (unverified which value).
   - `BCA_CHANNEL_ID=95051`: the SNAP Balance Inquiry section lists 95051 (KlikBCA Bisnis). Other sections of the same page list 95411, so confirm for your application.
   - `BCA_SANDBOX_ACCOUNT`: a 10-digit sandbox account number. BCA says sandbox uses dummy static data and the usable values are in the blue boxes of its documentation. Take it from there.
   - `TESTER_TOKEN`: `openssl rand -hex 32`. Paste the same value into the app.
6. Run the backend and the app as described in "BCA sandbox test" above.

### Mismatches with BCA's documentation (fixed locally, not verified against BCA)

Found by comparing `backend/server.js` with BCA's SNAP documentation, and changed to match it:

- `X-EXTERNAL-ID` is listed as a required header (numeric string, max 36 characters, unique within a day). The balance request now sends one.
- `X-TIMESTAMP` is documented as ISO 8601 with a timezone offset, 25 characters (for example `2022-04-21T17:34:52+07:00`). The backend now sends local time with its offset instead of UTC with `Z`.
- The docs also contain a different, older sandbox flow with other headers. This project follows the SNAP flow only.

These fixes are covered by tests with fake keys and a fake HTTP function (`cd backend && npm test`). They have not been tried against BCA, so a real balance call may still fail for other reasons.

## Requirements

- JDK 17
- Android SDK 35
- Gradle 8.9

## Build

```bash
gradle :app:assembleDebug
```

APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Pushing to GitHub also runs the included GitHub Actions workflow and publishes `sapi-debug-apk` as a workflow artifact.

## Roadmap

One line per open item, and the line points at the issue that carries it.

- [#3 Coverage gate at 100%, no exclusions: JVM unit tests, the ratchet, and the emulator smoke in the check list](https://github.com/irvan-putra/sapi/issues/3)

Built with AI assistance (Instinct, Rapi (biks.ai) and others). Not everything has been reviewed by Irvan.

## Who wrote the commits

Commits here carry `irvan-putra <irvan.putra@gmail.com>`, with one exception: the first two,
"Add Hello World Android app and APK build workflow" (19 November 2026), carry
`Adithya Rowi <adithyarowi@gmail.com>`. That is Rapi's founder, and those commits stay his
(Irvan, app chat 2026-12-22). The address is recorded as a known third party in patuh's
`conventions.json`, so the family's commit-identity check passes it instead of failing the
repository, and nothing rewrites it.
