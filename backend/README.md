# Smooth Moves Backend (Firebase)

Smooth Moves stores shared move workspaces in Cloud Firestore so household members can read and edit boxes, tasks, spaces, people, and expenses directly from Firestore's on-device offline cache. Only identity-sensitive operations (creating or joining a move, rotating join codes, removing or leaving members, updating display names across memberships, and deleting moves or accounts) run in 2nd-generation Callable Cloud Functions (`nodejs20`).

## Local Setup and Emulator Suite

Prerequisites: Node.js 20 LTS, npm, Java 17+ (for the Firestore Emulator), and the Firebase CLI (`npx -y firebase-tools@latest`).

1. **(one-time)** Install Cloud Functions dependencies from the `backend/` directory:
   ```bash
   cd backend
   npm --prefix functions ci
   ```

2. **(one-time)** Install Firestore security rules test dependencies:
   ```bash
   npm --prefix rules-tests ci
   ```

3. **(every session)** Compile TypeScript Cloud Functions before starting emulators:
   ```bash
   npm --prefix functions run build
   ```

4. **(every session)** Start the local Firebase Emulator Suite for the Android `debug` app (`project_id`: `demo-smoothmoves`):
   ```bash
   npx -y firebase-tools@latest emulators:start --project demo-smoothmoves
   ```

5. **(every session)** Run the full automated verification suite (pure unit tests, Cloud Functions emulator integration tests, and Firestore security rules tests):
   ```bash
   npx -y firebase-tools@latest emulators:exec --project demo-smoothmoves "npm --prefix functions test && npm --prefix rules-tests test"
   ```

## Frontend Alignment (`android/`)

The emulator configuration in `firebase.json` matches the Android project in `android/`:

| Service | Host (Workstation) | Host (Android Emulator) | Port | Notes |
|---|---|---|---|---|
| Authentication | `127.0.0.1` | `10.0.2.2` | `9099` | Email/Password and Google providers |
| Cloud Firestore | `127.0.0.1` | `10.0.2.2` | `8080` | `(default)` database, rules from `firestore.rules` |
| Cloud Functions | `127.0.0.1` | `10.0.2.2` | `5001` | Default region `us-central1` (`SMOOTH_MOVES_REGION`) |
| Firebase Hosting | `127.0.0.1` | `10.0.2.2` | `5000` | Account deletion web page at `/delete-account` |
| Emulator UI | `127.0.0.1` | n/a | `4000` | Local inspection only |

Android build variants enforce environment isolation through `verifyFirebaseConfig`:
- `debug` (`com.smoothmoves.app.debug`): uses `demo-smoothmoves` against the local Emulator Suite.
- `staging` (`com.smoothmoves.app.staging`): uses `smooth-moves-staging` (alias `staging` in `.firebaserc`).
- `release` (`com.smoothmoves.app`): uses the owner-created production project (alias `prod` in `.firebaserc`).

## Required Owner Actions Before Staging and Production

Agents cannot perform console provisioning or billing steps; complete these before deploying:

1. **(one-time) Choose the Firebase region (D19)**: Select the permanent Firestore multi-region or region before creating the production database (it cannot be changed afterward). Set `SMOOTH_MOVES_REGION` in `functions/src/moves.ts` (currently defaulting to `us-central1`) and `DEFAULT_FUNCTIONS_REGION` in `hosting/delete-account/app.js` if you pick a different region.
2. **(one-time) Create and configure projects (D23, D24)**: Confirm or create the staging project (`smooth-moves-staging`) and create a separate production project; update the `prod` project ID in `.firebaserc`. Upgrade both projects to the Blaze plan (required by Cloud Functions 2nd gen) and enable Authentication (Email/Password and Google), Firestore Native mode, Functions, Hosting, and App Check.
3. **(one-time) Register Android apps and SHA fingerprints**: Register `com.smoothmoves.app.staging` in the staging project and `com.smoothmoves.app` (or existing Play listing ID per D23) in production. Add SHA-1 and SHA-256 certificates for the debug key, upload key, and Google Play App Signing key, then fetch each `google-services.json` via `npx -y firebase-tools@latest apps:sdkconfig ANDROID <APP_ID> --project <PROJECT_ID>` into `android/app/src/staging/` and `android/app/src/release/`.
4. **(one-time) Configure App Check (D18)**: Register Play Integrity for Android in staging and production. Leave `SMOOTH_MOVES_ENFORCE_APP_CHECK` unset (`false`, monitor mode) until staging metrics confirm clean client tokens, then set `SMOOTH_MOVES_ENFORCE_APP_CHECK=true` and enable Firestore App Check enforcement.
5. **(one-time) Restrict API keys and set billing alerts**: In Google Cloud Console, restrict each Android API key to its exact package name and SHA-1 fingerprint, and create budget alerts on both staging and production billing accounts.
6. **(one-time) Confirm policy and content decisions (D14, D16)**: Confirm the starter task wording/offsets derived from MoveAdvisor (`D16`), confirm the ownership-transfer behavior on owner account deletion (`D14`), publish the privacy policy, and enter `https://<prod-project>.web.app/delete-account` in Google Play Console's Account Deletion URL field.

## Deploying to Staging

Deploy to staging only when explicitly requested; never deploy directly to production from automated scripts without owner approval:

```bash
cd backend
npm --prefix functions run lint
npm --prefix functions run build
npx -y firebase-tools@latest deploy --only firestore:rules,firestore:indexes,functions,hosting --project staging
```

## Rollback Procedure

Because `schemaVersion: 3` documents use additive optional fields and client-generated UUIDs, rules, functions, and hosting can be rolled back independently:

1. **Firestore Security Rules**: List recent rulesets in Firebase Console (Firestore -> Rules -> History) or run `git checkout <previous-good-commit> -- backend/firestore.rules` followed by:
   ```bash
   npx -y firebase-tools@latest deploy --only firestore:rules --project <staging|prod>
   ```
2. **Cloud Functions**: Check out the last known-good commit, rebuild `functions/`, and redeploy functions:
   ```bash
   npm --prefix functions ci
   npm --prefix functions run build
   npx -y firebase-tools@latest deploy --only functions --project <staging|prod>
   ```
3. **Firebase Hosting**: Roll back instantaneously in Firebase Console (Hosting -> Release history -> Roll back) or redeploy `hosting/` from the previous commit:
   ```bash
   npx -y firebase-tools@latest deploy --only hosting --project <staging|prod>
   ```
