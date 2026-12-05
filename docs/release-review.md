# Play Store Release Readiness

Reviewed: November 18, 2026

## Current project state

- Application ID: `com.pdfallrounder.app`
- Source version: `1.0.5` (`versionCode 6`)
- Target SDK: 36
- Production AdMob app, banner, and rewarded-interstitial IDs are configured.
- Release signing files are present locally. Keep the upload keystore and its passwords backed up.
- The existing release AAB was built October 23, 2026. It predates the current reader/editor changes and must not be uploaded as the final build.

## Current code changes to verify

- Home-screen indexing now inserts files incrementally so the list can populate before a full scan finishes.
- Reader and editor pages open at fit-page scale; immersive controls overlay the page with lower opacity.
- Signature placement supports dragging and resizing within page bounds.
- Re-imported files get unique storage paths while keeping the original display name.

## Release gates

1. Rebuild a signed `bundleRelease` from the current source and verify the AAB signature, 16 KB native alignment, and install/start behavior on physical devices.
2. Run the current unit-test and lint tasks, then test PDF open, page navigation/zoom, annotations, signature placement and save, import, and file listing on a device.
3. Complete the Play Console declaration for `MANAGE_EXTERNAL_STORAGE`. Google permits this for qualifying file-management/document-management core features, but requires a declaration and approval. Keep the permission only if the app's core use and listed features justify it.
4. Complete Data Safety and the ads declaration using the behavior of every included SDK, including AdMob SDK collection. Document insights run locally. Keep the privacy policy consistent with those answers.
5. If this is a personal developer account created after November 13, 2023, complete a closed test with at least 12 opted-in testers for 14 continuous days before applying for production access.
6. Confirm the store listing, screenshots, support contact, app access instructions, content rating, and target audience in Play Console.

## Build attempt in this workspace

The Gradle wrapper could not start because its lock file under the user Gradle directory was denied. A direct Gradle retry also failed to load `native-platform.dll`; the offline retry could not provision the configured JDK toolchain. No fresh release bundle or test results were produced in this session.