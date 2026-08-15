# Play testing & production access checklist

Tracks the Google Play requirements for moving PDF All Rounder from internal
testing to production. Verified states are marked with ✅ and dated.

## Current status (2026-08-10)

| Requirement | Status |
|---|---|
| Internal testing release live (1.0.3 / code 4) | ✅ Published via `publishReleaseBundle` |
| 12+ testers opted in to **closed** test | ✅ Completed |
| Closed test running 14 days | ⏳ Started Aug 10 → clears ~Aug 24 |
| Production access granted | ❌ Pending (after 14-day window) |

## Production-access requirements (Google)

For accounts created after Nov 2023, Google requires a closed test before
production:

1. **At least 12 testers opted-in to your closed test** — ✅ done (keep ≥12;
   keep 2 extra in reserve in case someone drops out).
2. **Run the closed test for at least 14 days** — ⏳ **Aug 10 → Aug 24**. Do not
   deactivate the track or remove testers during this window. The clock pauses
   if the count drops below 12.

After both checkboxes show Completed, apply for production access from the
Play Console **Dashboard** ("Apply for production access").

## Store-listing items to have ready for production review

- [ ] Content rating questionnaire (Play Console → App content → Content rating)
- [ ] Privacy policy URL (App content → Privacy policy)
- [ ] Data safety form (App content → Data safety)
- [ ] Target audience declaration (App content → Target audience)
- [ ] Ads declaration (the app shows ads — App content → Ads)
- [ ] App access / permissions declarations (App content → App access)
- [ ] Store listing complete: title, short & full description, icon, feature
      graphic, screenshots (phone/tablet) — assets already staged under
      `app/src/main/play/listings/en-US/`

## Release workflow (verified)

```bash
./scripts/release.sh            # bump version, build, publish to internal testing
```

- Version codes must be unique per app; the script bumps automatically.
- `bootstrapListing` fails with "Please migrate to the new publishing API" —
  harmless, the publish path works. See `AUTOMATED_UPLOADS.md`.

## History

- 2026-08-10: Automated publishing set up and verified; v1.0.3 (code 4) uploaded
  to internal testing; 12 testers added; 14-day closed-test clock started.
