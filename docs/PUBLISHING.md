# Nocturne — Google Play publication plan

Written 2026-12-09. Nothing here is done yet unless ticked. Current state: `applicationId com.nocturne`,
`versionCode 1`, `versionName 0.1.0`, `minSdk 26`, `targetSdk 35`. Debug build works on the emulator
and the Galaxy A24. There is no release signing, minify is off, and nothing store-facing exists.

## Risks to settle first

These can block or reshape the whole plan. Decide them before spending time on the rest.

1. **Reviewers cannot use the app without a rig.** Nocturne controls a Raspberry Pi running a forked
   KStars/Ekos (`docs/FORK.md`), found by UDP beacon on the LAN. It has no demo mode ("N/A", no demo
   values). Play review needs working access or a demo. Options:
   - Provide a reviewer-reachable rig (a Pi on a public address with login info in the App access
     section). Heavy.
   - Add a **demo/simulator mode** (a fake rig that answers the websocket protocol). Best long-term
     fix, and it also gives store screenshots without a clear sky. Needs a decision, since STATUS says
     "no demo values".
   - Record a screen video of the app against a real rig and link it in App access. Weakest, but
     accepted for hardware-bound apps if the video is thorough.
2. **Sideloaded fork dependency.** Users need the forked rig image to use the app. The store listing
   must say so up front, or the reviews will be one-star. Decide where the rig image/instructions live
   (GitHub release or a site) and link it.
3. **Package name.** `com.nocturne` is permanent after the first upload. Confirm it, or change to
   something owned, e.g. `io.github.sryu81.nocturne`, **before** the first upload.
4. **Sky data licence.** The offline atlas is DSS2 colour HiPS (about 211 MB, orders 0–4). Check the
   terms for redistribution and the attribution text required. Same for the app's own Sh2, LBN, LDN,
   vdB and Barnard catalogue (`tools/build_nebula_catalog.py`): confirm the source licences allow
   shipping. Add credits in an About screen.
5. **Cleartext traffic.** The manifest sets `usesCleartextTraffic="true"` for the `ws://` LAN link to the Pi.
   Play allows it, but expect a lint warning. Mention it in the privacy policy (traffic stays on the local
   network) and confirm the release build still connects.

## Phase 1 — Accounts and identity

- [ ] Create a Play Console developer account ($25 one-off, ID verification). Choose **personal** or
      **organisation**. A personal account created after Nov 2023 must run a **closed test with 12+
      testers opted in for 14 continuous days** before it can request production access. Start this
      early: it is the longest lead time in the whole plan.
- [ ] Decide the package name (risk 3).
- [ ] Set up a contact email and, if wanted, a website. The privacy policy URL needs a host
      (GitHub Pages on this repo works).

## Phase 2 — Release build

- [ ] Generate an **upload keystore** (`keytool -genkeypair -v -keystore nocturne-upload.jks
      -keyalg RSA -keysize 2048 -validity 10000 -alias upload`). Keep it **outside git**, back it up
      in two places, and enrol in **Play App Signing** (Google holds the app signing key; losing the
      upload key is recoverable, losing a self-managed key is not).
- [x] (done 2026-12-09) Add a `signingConfigs.release` in `app/build.gradle.kts` reading path and passwords from
      `~/.gradle/gradle.properties` or env vars. Never commit them. Add `*.jks` / `keystore.properties`
      to `.gitignore`.
- [x] (done 2026-12-09; launches on emulator, rig-connected paths such as serialization still untested) Turn on `isMinifyEnabled = true` and `isShrinkResources = true` for release. Add keep rules in
      `proguard-rules.pro` for Room, kotlinx.serialization (the serializers of the websocket message
      classes) and OkHttp. Run the whole app on the release build: every screen, a rig connection, a
      sequence run, Frames, rig storage.
- [ ] **Bundle size**: Build `./gradlew :app:bundleRelease` and check the AAB. The sky atlas assets
      make the base about 211 MB, over Play's 200 MB base-module limit. Pick one:
      - **Play Asset Delivery** install-time pack for `hips/DSSColor` (cleanest, keeps it offline from
        first launch, up to 1 GB total; the atlas moves out of `app/` into its own `:skyatlas` asset-pack
        module).
      - Fast-follow / on-demand pack, so the app installs small and fetches the atlas on first use of
        framing.
      - Drop the atlas from the store build and keep `tools/push_sky_atlas.sh` (loads from the Pi). Order 5
        (~760 MB) is already outside the APK, so the app already has the "atlas in app storage" path.
      Decide, then adjust the asset loading code to read from the pack.
- [ ] Review the manifest for the store: remove unused permissions, `allowBackup` (decide whether
      DataStore/Room data should back up; if not set `false` or add `dataExtractionRules`), and set
      `android:exported` explicitly everywhere.
- [ ] Set `targetSdk` to the level Play requires at upload time (35 now; the floor goes up each August).
- [ ] Test the **signed release AAB** via `bundletool build-apks --local-testing` or an internal test
      track on the A24 and the emulator.
- [ ] Version scheme: `versionName` semver, `versionCode` +1 on every upload (it must strictly increase).

### Build status (2026-12-09)

- `./gradlew :app:bundleRelease` works: AAB 5.5 MB, unsigned APK 2.5 MB (debug was 13.7 MB).
  **The sky atlas is not in these numbers**: `~/astro-data/hips/DSSColor` is absent on this machine, so
  the 211 MB atlas size problem is still unmeasured. Mirror it, rebuild, and re-check.
- Signing: put `storeFile`, `storePassword`, `keyAlias`, `keyPassword` in `keystore.properties` at the repo root
  (git-ignored) or set `NOCTURNE_STORE_FILE`, `NOCTURNE_STORE_PASSWORD`, `NOCTURNE_KEY_ALIAS`,
  `NOCTURNE_KEY_PASSWORD`. Without them the release build is unsigned. The keystore itself isn't created yet.
- Smoke-test an unsigned release APK: sign it with the debug keystore using `apksigner`, then install.

## Phase 3 — Policy and declarations

Each item is a form in Play Console under **Policy and programs** or **App content**.

- [ ] **Privacy policy** page. It must cover location (used to set KStars' site and compute rise/set),
      local network access, notifications, and state that data stays between the phone and the user's
      own rig and nothing goes to a server (if true; verify no analytics or crash SDK is in the build). Host it
      at a stable URL.
- [ ] **Data safety** form. Likely answers: location collected (precise and approximate), used for app
      functionality, shared with nothing external (it goes to the user's own Pi: state this
      carefully, Play may count it as "shared" only if it reaches a third party), not sold; no data
      required to be provided by a policy-restricted category. Re-check against the final code.
- [ ] **Permissions**:
      - `ACCESS_FINE/COARSE_LOCATION`: foreground only, request at runtime with a rationale. No
        background location. No declaration form needed if foreground-only.
      - `FOREGROUND_SERVICE_SPECIAL_USE`: needs the **foreground service declaration** in Console
        (what the service does, why no standard type fits, and a demo video link). Make sure the
        `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` text in the manifest matches it.
      - `POST_NOTIFICATIONS`: runtime request on Android 13+, fine.
      - `CHANGE_WIFI_MULTICAST_STATE` / `ACCESS_WIFI_STATE`: used for LAN discovery. Explain in the policy.
      - `WAKE_LOCK`: standard.
- [ ] **Content rating** questionnaire (IARC). Expected: Everyone.
- [ ] **Target audience**: 18+ or "not designed for children". Declare ads: none.
- [ ] **App category**: Tools (or Utilities). Pick one and keep the listing consistent.
- [ ] **App access**: instructions or a demo for reviewers (risk 1).
- [ ] Government/financial/health/news declarations: all "no".

## Phase 4 — Store listing

- [ ] App name (30 chars): "Nocturne" plus a short subtitle if the bare name is taken, e.g.
      "Nocturne – Astro Rig Control".
- [ ] Short description (80 chars), full description (4000). State the rig requirement in the first lines.
- [ ] **Icon**: 512×512 PNG, 32-bit, no rounded corners. The adaptive launcher icon must also
      be present in the app.
- [ ] **Feature graphic**: 1024×500.
- [ ] **Screenshots**: min 2 and up to 8 for phone. `docs/screenshots/` has `controls`, `frames`, `gear`,
      `plan`, `sequence`, `session`. Re-capture at store resolution from a real rig or the demo mode,
      with no private location or names visible. 7"/10" tablet screenshots are optional but
      recommended; the Pixel Fold AVD can produce them.
- [ ] Contact email, website, privacy URL.
- [ ] Credits for the sky data and the open source libraries (store text and an in-app About).

## Phase 5 — Testing tracks and launch

1. **Internal testing** (up to 100 testers, no review wait): upload the first AAB, install on the A24.
2. **Closed testing**: recruit 12+ testers (astro forums, Cloudy Nights, r/astrophotography, Discord).
   Keep them opted in for 14 days (personal accounts). Gather feedback on the rig requirement.
3. Apply for **production access** in Console, answering the questions about testing and feedback.
4. **Production**: staged rollout (e.g. 10% → 50% → 100%). Review typically takes a few days for a
   first release.
5. After launch: watch Android vitals (crashes/ANRs), reply to reviews, bump `versionCode` for each fix.

## Suggested order

1. Decide the risks (demo mode, package name, atlas delivery, licences). **This week.**
2. Create the developer account and start identity verification (it can take days).
3. Release signing + minify + AAB size fix. Test on the A24.
4. Privacy policy, data safety, declarations, listing assets.
5. Internal test → closed test (14-day clock) → production.

## Open decisions

| Decision | Options | Leaning |
|---|---|---|
| Reviewer access | public rig / demo mode / video | demo mode |
| Atlas delivery | install-time pack / on-demand / Pi-only | install-time pack |
| Package name | keep `com.nocturne` / owned domain | owned domain, before upload |
| Account type | personal / organisation | personal (12-tester rule applies) |
