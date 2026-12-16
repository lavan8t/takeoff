# Takeoff Agent Rules

1. **Strict Android Scope**: Work strictly under `android/app/` and `android/shared/`. Leave non-Android folders untouched unless explicitly asked.
2. **Git Safety**: Working-tree edits belong to the user. Fix mistakes with targeted edits; never run destructive git commands (`git checkout <file>`, `git restore`, `git reset`, `git revert`, `git clean`) or delete working files.
3. **Time Reporting**: Report all times, timestamps, and dates in Indian Standard Time (`IST` / `UTC+05:30`).
4. **Verification Commands**:
   - Iterate: `cd android && ./gradlew :app:testDebugUnitTest --tests <Class>`
   - Finish: `cd android && ./gradlew :shared:testAndroidHostTest verifyUi` and `./gradlew :app:lintDebug`
   - Release check: `cd android && ./gradlew :app:assembleRelease` when changing reflection, TLS, or `proguard-rules.pro`.
5. **UI & Standards**: Follow `CODING_STANDARDS.md` and Material 3 Expressive only (`ExperimentalMaterial3ExpressiveApi` + latest Compose BOM `2026.11.01`).
