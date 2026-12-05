# Legal compliance strategy — PDF All Rounder

Goal: an app that can be distributed worldwide (Google Play) without infringing anyone's
copyright, licence or trademark, and without consumer-protection or Play-policy violations.
This document records what was found, what was changed, and the rules to follow from now on.
It is an engineering summary, not legal advice — have a lawyer review before launch in
regulated markets.

## 1. What was wrong and what was done

| # | Risk | Law / policy | Fix (2026-11-19) |
|---|---|---|---|
| 1 | **iText 5 (AGPL-3.0)** shipped in a closed-source, paid app | AGPL-3.0 §§ 6, 13; iText states a commercial licence is required for closed-source products | iText removed. Password protection → PdfBox-Android (Apache-2.0); text/HTML/JSON/XML→PDF → Android `PdfDocument` (`StyledPdfWriter`). |
| 2 | **91 resource files copied from a competitor's APK** (`tt_*` ad artwork, launcher layers) | Copyright (Berne Convention; India Copyright Act 1957; US 17 U.S.C.; EU InfoSoc) | Moved out of the app into `_quarantine_competitor_assets/`. |
| 3 | 4 UI texts copied word-for-word from the competitor | Copyright | Rewritten. |
| 4 | **Edge-detection model of unknown origin** | Copyright / licence unknown → cannot prove right to distribute | Removed; replaced by OpenCV (Apache-2.0) Canny + contour detection. |
| 5 | **"100% OFF – First 500 users"** shown to every install; the cap was never enforced | False urgency/scarcity: India CCPA Dark Patterns Guidelines 2023; EU UCPD (Annex I item 7); US FTC Act § 5; Play "Deceptive behavior" policy | Promo switched off (`FIRST_500_PROMO_ACTIVE = false`) and its texts removed from the paywall. Users who already claimed it keep premium. |
| 6 | **Hard-coded ₹ prices** and fixed "90% / 70% / 58% OFF" badges | Price-indication rules (EU Directive 98/6/EC Art. 6a; India Legal Metrology/Consumer Protection); Play Payments policy (accurate pricing) | Paywall shows only Google Play's localised prices; "% OFF" is computed from two real Play prices in the same currency and period, otherwise nothing is claimed. The button buys exactly the product whose price is shown. |
| 7 | Purchases never **acknowledged** | Play Billing: unacknowledged purchases are refunded after 3 days | `acknowledgePurchase` after granting entitlement. |
| 8 | Premium never revoked after cancellation/refund | Fairness to paying users; revenue integrity | Owned subscriptions re-checked on every billing connection; paid premium removed only on a successful "no active subscription" answer. |
| 9 | Subscriptions launched **without offer token** | Play Billing Library 5+ requirement (purchases fail) | Base-plan offer token passed. |
| 10 | **No open-source notices** in the app | Apache-2.0 § 4, BSD/MIT notice clauses, FreeType FTL credit, IJG credit | Settings → "Open-source licences" shows `assets/licenses/third_party_notices.txt` (full texts + required credits). |
| 11 | Store listing named "iText" | Accuracy | Text updated. |

## 2. Rules for all future work (keep these)

**Dependencies — allow-list by licence**
- ✅ Allowed without review: Apache-2.0, MIT, BSD-2/3-Clause, ISC, zlib, libpng, FTL, IJG, Unicode, OFL (fonts), MPL-2.0 (file-level copyleft only — keep files unmodified or publish changes to those files).
- ⚠️ Review first: LGPL (dynamic linking only, allow relinking), EPL, CDDL, CC-BY (attribution), any "custom" licence.
- ❌ Never in this closed-source app: **GPL and AGPL** libraries (e.g. iText, MuPDF, Ghostscript, Poppler), SSPL, "non-commercial" licences (e.g. the Artifex Community Licence), and anything with no licence at all. (qpdf, by contrast, is Apache-2.0.)
- Every new dependency: add a row to `DEPENDENCY_AND_LICENSE_AUDIT.md`, add its notice to `assets/licenses/third_party_notices.txt`, pin the exact version, and check advisories.

**Clean-room rule for competitor/reference apps**
- The decompiled competitor APK (`All PDF Reader.apk_Decompiler.com*`) may be used only to understand *what* features exist. Never copy its code, resources, images, texts, layouts, animations, models or file names. Better: delete it from the working machine once no longer needed (it is git-ignored, but it remains on disk).
- Open-source apps (Stirling-PDF, PDF Arranger, Okular, SumatraPDF, Sioyek) are GPL/AGPL: study behaviour, do not copy code.
- AI-generated code or assets: record the prompt/source; do not accept models, fonts, images or data files whose origin cannot be stated.

**Models, fonts, images, animations**
- Only ship assets you created, commissioned with a written assignment/licence, or obtained under a licence from the allow-list — and record provenance next to the file.

**Pricing, offers and marketing**
- Prices come only from Google Play `ProductDetails`. Never hard-code a price or currency.
- Never claim scarcity ("first N users", "only X left") unless it is enforced server-side or by Play promo codes, and true.
- A "% OFF" or struck-through price must compare against a price that is genuinely charged (EU Art. 6a: the lowest price in the prior 30 days for announced reductions).
- Show renewal terms (price, period, auto-renew, how to cancel) next to every subscribe button — done.

**Privacy (GDPR, India DPDP Act 2023, CCPA/CPRA, etc.)**
- Keep consent (UMP) before personalised ads; keep the Data Safety form in sync with what the SDKs collect.
- Documents stay on-device unless the user explicitly chooses a cloud feature with a clear disclosure.

## 3. Owner actions (cannot be done from code)

1. **Git history:** the 91 copied files and the model are still in past commits, and the GitHub repo `dingdongames-ship-it/pdf-all-rounder` is **public**. Commit the removals; consider making the repo private or rewriting history (e.g. `git filter-repo`) — destructive, so do it yourself after a backup.
2. **Previous releases** that shipped iText 5 (internal test track v1.0.3 and later): stop distributing them. If they reached users outside your own testers, ask a lawyer whether to contact iText/Apryse about a retroactive licence (they state this is possible).
3. **Play Console:** create the products `premium_monthly`, `premium_yearly` (and the `_discounted` variants only if you really sell them cheaper to new subscribers). Do not describe a "first 500" offer in the store listing.
4. **Launcher icon:** keep the designer's licence/assignment for the icon artwork.
5. **PDFium:** pin `fetch_pdfium.sh` to a specific release tag and record SHA-256 checksums.
6. **Legal review** of paywall wording for the EU, UK, India and US before production launch.
7. Build and test: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest --console=plain`, then on a device check: lock/unlock a PDF, text/HTML→PDF, scanner edge detection, paywall prices from Play, Settings → Open-source licences.
