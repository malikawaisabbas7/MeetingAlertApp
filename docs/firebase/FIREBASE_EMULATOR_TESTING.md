# Firebase Emulator Suite Testing — Meeting Alert

---

## 1. Configuration (`firebase.json`)
- **Auth Emulator:** port `9099`
- **Firestore Emulator:** port `8080` (`rules: "firestore.rules"`)
- **Functions Emulator:** port `5001` (`source: "functions"`)
- **Emulator UI:** port `4000`

## 2. Commands
1. **Cloud Functions build & unit tests (no emulator required):**
   `cd functions && npm run build && npm test`
2. **Firestore Security Rules tests against Emulator:**
   `firebase emulators:exec --only firestore "npm --prefix functions run test:rules"`
3. **Interactive full local emulator suite:**
   `firebase emulators:start`
