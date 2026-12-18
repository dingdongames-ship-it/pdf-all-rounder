# Developer tools in PDF All Rounder: design

Status: approved by the owner on 2026-12-05. They chose "Dev tools in this app" and approved the 10-tool set.

## Intent

The goal is more reasons to open the app and more ad impressions, which means more income. We do this by adding a small set of everyday developer utilities to PDF All Rounder. The idea came from jellykit.net/developer, a website of browser tools. That site offers no SDK, API or licence, so **nothing is copied from it**: no code, text, names or look. We write our own versions of common, generic utilities.

## Goals

- One **Developer tools** tile on the Tools screen opens a Developer tools screen. That screen has a search field and a list of the 10 tools.
- **The 10 tools.** All work fully offline and use only the Android SDK and Kotlin standard library. No new dependencies and no new permissions.

| # | Tool | What it does |
|---|---|---|
| 1 | JSON formatter | Pretty-print with 2-space indent, minify, and validate. Errors show the line and column. |
| 2 | Base64 | Encode and decode text in UTF-8, with a standard / URL-safe switch. Also encodes a picked file to Base64 text (file limit 5 MB). Decodes text to a file saved via the system "Save as" dialog. |
| 3 | Hash generator | MD5, SHA-1, SHA-256 and SHA-512 of text (UTF-8) or of a picked file. Files are streamed, so there is no size limit. Output is lowercase hex. |
| 4 | URL encode/decode | `URLEncoder` / `URLDecoder` with UTF-8. Invalid input shows an error. |
| 5 | UUID generator | Version 4 UUIDs, from 1 to 100 at a time, with optional uppercase. |
| 6 | Regex tester | Pattern, flags (i, m, s) and test text. Highlights matches and lists each match's groups. Invalid patterns show the error. The match count is capped at 1,000, and evaluation stops after 2 seconds. |
| 7 | Text diff | Line-by-line diff of two texts, using an LCS / Myers diff we write ourselves. Added and removed lines are coloured. Each side may have up to 5,000 lines. |
| 8 | JWT decoder | Decodes only; it does not verify signatures. Shows the header and payload pretty-printed, plus `exp`, `iat` and `nbf` as readable dates with "expired" or "valid". The screen says plainly that the signature is not checked. |
| 9 | Timestamp converter | Unix seconds or milliseconds to a date and back, in a chosen time zone, with a "Now" button. |
| 10 | Text case and counter | UPPER, lower, Title, camelCase, snake_case and kebab-case. Shows counts of characters, characters without spaces, words and lines. |

- **Every tool** has these actions:
  - copy the result to the clipboard;
  - share the result;
  - clear the input.
- **Saved input:** text input survives rotation, using `rememberSaveable` or a ViewModel. Very large text is not saved.
- **Free for everyone.**
  - Free users: when they leave a tool after producing a result, `InterstitialAdManager.showPostActionAd(activity, isPremium, "devtool_<name>")` runs. The existing pacing still applies: a 60 s cooldown and at least 2 finished actions.
  - Premium users: no ads.
- **Strings:** all text lives in a new `res/values/strings_devtools.xml`. Nothing is hard-coded.
- **"New" badge:** the Developer tools tile shows it until 30 days after release.

## Non-goals

- No network tools: no cURL runner, HTTP client or DNS lookup.
- No code execution.
- No QR code tools.
- No JWT signing or verification.
- No syncing or history.

## Anti-goals

It counts as a failure if any of these happen:

- Any request leaves the device. All tools run on-device.
- A huge input freezes or crashes the app.
- The PDF sections of the Tools screen become cluttered. That is why there is one tile, not ten.

## Constraints

- **minSdk 24 with no desugaring.** That rules out `java.time` and `java.util.Base64`, which need API 26+. Use `android.util.Base64`, `java.util.Calendar` / `SimpleDateFormat` / `TimeZone`, and `java.security.MessageDigest`. JSON uses our own small tokenizer instead of `org.json`. It keeps key order and keeps number and escape text exactly as typed; org.json would rewrite large numbers.
- **Heavy work stays off the main thread.** Hashing, diffing, regex and large JSON run on `Dispatchers.Default` or `Dispatchers.IO`, can be cancelled, and the UI shows a progress indicator.
- **Input limit.** Text over 2 MB shows a "too large" message instead of being processed.
- **Code layout.**
  - The pure logic goes in `com.pdfallrounder.app.devtools.*`, one object per tool, each with JVM unit tests.
  - The UI goes in `presentation/ui/devtools/`.
- **Navigation** follows the app's existing `Screen` sealed class and `when(screen)` pattern in MainActivity. Back goes Tool → Developer tools → Tools.
- **Branch:** `feature/dev-tools`, built on `feature/wave1-tools`.
- **Release:** version 1.2.0, versionCode 9. If Wave 1 and these tools ship together, the owner can fold them into one release.

## Approaches considered

1. **Add the tools in this app** (chosen by the owner). It is quickest and reuses the ads and Premium already in place. The risk is that the app becomes less focused on PDFs. We limit that with a single tile.
2. **A separate "Dev Toolbox" app.** It has cleaner positioning but means more work and a second Play listing. The owner did not choose it.
3. **A WebView wrapper around the website.** Rejected: there is no licence, it depends on the network, and Play treats such apps as low quality.

## Left to the builder

- Icon and colour for each tool.
- Exact layout of each tool screen. Follow the existing Material 3 style.
- Whether the tools share one `DevToolScaffold` composable. Recommended.
