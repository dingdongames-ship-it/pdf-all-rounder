# Architecture Documentation — PDF All Rounder

This directory records the architectural design of **PDF All Rounder**
(Android, Kotlin, Jetpack Compose, MVVM, Room, native JNI engines) and maps
the **software architecture design checklist** to concrete artifacts.

## Checklist coverage

| Checklist area | Status | Artifact |
|---|---|---|
| Functional requirements gathered & prioritised | ✅ | `specs/` (spec-kit) + `.specify/memory/constitution.md` |
| Non-functional requirements defined | ✅ | [nfr.md](nfr.md) + success criteria in `specs/*/spec.md` |
| Architecture patterns chosen with rationale | ✅ | [adr/0001-mvvm-repository.md](adr/0001-mvvm-repository.md) |
| Design patterns documented (rationale) | ✅ | ADRs (Singleton DB, Observer/Flow, Factory-ish builders) |
| Database schema + integrity + evolution | ✅ | [adr/0002-room-schema-migration-policy.md](adr/0002-room-schema-migration-policy.md) + `app/schemas/` (Room exports) |
| Data access layer + caching strategy | ✅ | [adr/0002](adr/0002-room-schema-migration-policy.md) + [adr/0004-page-bitmap-cache.md](adr/0004-page-bitmap-cache.md) |
| CI/CD pipeline | ✅ | `.github/workflows/build.yml` (release AAB, lint, unit tests; `connectedDebugAndroidTest` runs locally) |
| Automated testing | ✅ | 10 unit-test files under `app/src/test/` + instrumented Room schema test (`app/src/androidTest/.../MigrationTest.kt`); lint gate in CI |
| Version control | ✅ | Git, GitHub `dingdongames-ship-it/pdf-all-rounder` |
| Monitoring & logging plan | ✅ | [monitoring.md](monitoring.md) |
| Debug hardening (StrictMode, LeakCanary) | ✅ | `PDFAllRounderApp.onCreate` (debug-only) + `debugImplementation(leakcanary)` |
| Network security config (cleartext off) | ✅ | `res/xml/network_security_config.xml`, referenced from the manifest |
| R8 mapping output (crash deobfuscation) | ✅ | `-printmapping mapping.txt` in `proguard-rules.pro` |
| Migration testing (Room) | ✅ | `app/src/androidTest/.../MigrationTest.kt` + `room-testing`; schemas bundled via `androidTest.assets` |
| Play Store assets | ✅ | `store-assets/` — 5 screenshots, 512×512 icon, 1024×500 feature graphic |
| Compliance & security | ✅ | [adr/0005-security-data-at-rest.md](adr/0005-security-data-at-rest.md) + privacy policy (`docs/index.html`, hosted on GitHub Pages) |
| Architecture reviews | ✅ | Constitution gates (`.specify/memory/constitution.md`) + code review in workflow |
| ADRs documented & up to date | ✅ | [adr/](adr/) |

## ADR index

| ADR | Decision |
|---|---|
| [0001](adr/0001-mvvm-repository.md) | MVVM + Repository, manual DI, unidirectional state via StateFlow |
| [0002](adr/0002-room-schema-migration-policy.md) | Room persistence, schema exports, migration policy (destructive now, explicit from v6) |
| [0003](adr/0003-native-jni-engines.md) | Native PDFium/OpenCV/TFLite engines via one JNI lib, 16 KB alignment |
| [0004](adr/0004-page-bitmap-cache.md) | Synchronized LRU page-bitmap cache, recycle-on-evict, IO-thread rendering |
| [0005](adr/0005-security-data-at-rest.md) | EncryptedFile + biometric gate + MANAGE_EXTERNAL_STORAGE justification |
| [0006](adr/0006-trash-lifecycle.md) | Trash (recycle bin): copy+delete across filesystems, 30-day retention |

## Conventions

- New architectural decisions are recorded as ADRs before large changes land.
- The spec-kit constitution (`.specify/memory/constitution.md`) governs
  process gates (factual grounding, read-before-write, native/memory safety,
  concurrency, verification loop).
- ADRs reference real symbols/files; if a referenced file moves, update the ADR.
