#!/usr/bin/env bash
# Generates the two self-contained preview pages for the PDF All Rounder
# store assets, with every image inlined as base64 data URIs so they render
# in the Preview tab's htmlPath mode (which serves only the HTML file):
#
#   store-assets/screenshots/preview.html   -> polished screenshot gallery
#   store-assets/tour.html                  -> full product tour page
#
# Usage: bash .freebuff/make-preview.sh [PROJECT_ROOT] [--lean]
#   PROJECT_ROOT defaults to the current directory. The PNGs must already exist
#   under <PROJECT_ROOT>/store-assets (see .freebuff/run.md).
#   --lean  emit pages with relative image paths instead of base64 data URIs
#           (suitable for committing to the repo / hosting on GitHub Pages).
set -euo pipefail

PROJ="${1:-.}"
LEAN=0
if [ "${2:-}" = "--lean" ]; then LEAN=1; fi

ASSETS="$PROJ/store-assets"
SHOTS="$ASSETS/screenshots"

b64() { base64 -w 0 "$1"; }

ICON=$(b64 "$ASSETS/play-store-icon.png")
GRAPHIC=$(b64 "$ASSETS/feature-graphic.png")
S1=$(b64 "$SHOTS/01-library.png")
S2=$(b64 "$SHOTS/02-reader.png")
S3=$(b64 "$SHOTS/03-tools.png")
S4=$(b64 "$SHOTS/04-settings.png")
S5=$(b64 "$SHOTS/05-recycle-bin.png")

if [ "$LEAN" = "1" ]; then
  # preview.html lives in screenshots/; tour.html lives in store-assets/
  G_ICON="play-store-icon.png"; G_GRAPHIC="feature-graphic.png"
  G_1="screenshots/01-library.png"; G_2="screenshots/02-reader.png"
  G_3="screenshots/03-tools.png";   G_4="screenshots/04-settings.png"
  G_5="screenshots/05-recycle-bin.png"
  P_ICON="../play-store-icon.png"
  P_1="01-library.png"; P_2="02-reader.png"; P_3="03-tools.png"
  P_4="04-settings.png"; P_5="05-recycle-bin.png"
else
  G_ICON="data:image/png;base64,$ICON"; G_GRAPHIC="data:image/png;base64,$GRAPHIC"
  G_1="data:image/png;base64,$S1"; G_2="data:image/png;base64,$S2"
  G_3="data:image/png;base64,$S3"; G_4="data:image/png;base64,$S4"
  G_5="data:image/png;base64,$S5"
  P_ICON="data:image/png;base64,$ICON"
  P_1="data:image/png;base64,$S1"; P_2="data:image/png;base64,$S2"
  P_3="data:image/png;base64,$S3"; P_4="data:image/png;base64,$S4"
  P_5="data:image/png;base64,$S5"
fi

SHARED_CSS='<style>
  :root { --bg:#0d0f14; --panel:#171a22; --line:#262b36; --ink:#e8eaf0; --muted:#8b93a3; --accent:#DD202A; --accent2:#ff525b; }
  * { box-sizing:border-box; margin:0; padding:0; }
  html { scroll-behavior:smooth; }
  body { background:var(--bg); color:var(--ink); font-family:system-ui,-apple-system,"Segoe UI",Roboto,Helvetica,Arial,sans-serif; }
  a { color:var(--accent2); text-decoration:none; }
  a:hover { text-decoration:underline; }
</style>'

# ---------------------------------------------------------------------------
# 1) Polished screenshot gallery
# ---------------------------------------------------------------------------
cat > "$SHOTS/preview.html" <<EOF
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>PDF All Rounder — Store Screenshots</title>
$SHARED_CSS
<style>
  header { padding: 28px 24px 18px; display:flex; align-items:center; gap:16px; max-width:1200px; margin:0 auto; }
  header img { width:72px; height:72px; border-radius:18px; box-shadow:0 4px 18px rgba(0,0,0,.55); }
  header h1 { font-size:21px; font-weight:800; letter-spacing:.2px; }
  header h1 span { color:var(--accent2); }
  header p { color:var(--muted); font-size:12.5px; margin-top:3px; }
  .icShow { display:flex; align-items:center; justify-content:center; gap:34px; padding:10px 28px 6px; flex-wrap:wrap; }
  .icShow img { width:132px; height:132px; border-radius:30px; box-shadow:0 18px 44px rgba(0,0,0,.6); }
  .icShow .cap { max-width:380px; }
  .icShow .cap b { display:block; font-size:16px; }
  .icShow .cap small { color:var(--muted); font-size:12.5px; line-height:1.55; display:block; margin-top:4px; }
  .strip { display:flex; gap:22px; overflow-x:auto; padding:8px 28px 26px; scroll-snap-type:x mandatory; }
  .strip::-webkit-scrollbar { height:8px; }
  .strip::-webkit-scrollbar-thumb { background:#333a48; border-radius:4px; }
  .strip::-webkit-scrollbar-track { background:transparent; }
  .card { flex:0 0 auto; scroll-snap-align:center; position:relative; }
  .frame { width:300px; border-radius:22px; overflow:hidden; border:1px solid var(--line); background:#000; box-shadow:0 14px 34px rgba(0,0,0,.5); position:relative; }
  .frame img { width:300px; height:668px; display:block; object-fit:cover; }
  .frame .cap { position:absolute; left:0; right:0; bottom:0; padding:34px 16px 14px; background:linear-gradient(180deg,transparent,rgba(0,0,0,.86)); font-size:13px; font-weight:600; opacity:0; transform:translateY(6px); transition:opacity .22s ease,transform .22s ease; }
  .card:hover .frame .cap { opacity:1; transform:translateY(0); }
  .card .under { text-align:center; margin-top:10px; }
  .card .under b { display:block; font-size:13.5px; }
  .card .under small { color:var(--muted); font-size:12px; }
  .hint { text-align:center; color:var(--muted); font-size:12px; padding:0 24px 26px; letter-spacing:.4px; }
  footer { text-align:center; color:#5c6472; font-size:11.5px; padding:0 20px 26px; }
</style>
</head>
<body>
<header>
  <img src="$P_ICON" alt="PDF All Rounder icon">
  <div>
    <h1>PDF <span>All Rounder</span> — Store Listing Screenshots</h1>
    <p>Captured from Pixel 10 Pro XL emulator · 1344×2992 portrait · all within Play Store spec (320–3840px)</p>
  </div>
</header>
<div class="icShow">
  <img src="$P_ICON" alt="PDF All Rounder app icon">
  <div class="cap">
    <b>Meet the new app icon</b>
    <small>Your documents, front and center — the PDF document with the red badge and the ALL ROUNDER wordmark, ready for the launcher and the Play Store listing.</small>
  </div>
</div>
<div class="strip">
  <div class="card">
    <div class="frame"><img src="$P_1" alt="Library"><div class="cap">1 · Library — browse &amp; open your documents</div></div>
    <div class="under"><b>1 · Library</b><small>Browse and open documents</small></div>
  </div>
  <div class="card">
    <div class="frame"><img src="$P_2" alt="Reader"><div class="cap">2 · Reader / Editor — read, annotate &amp; edit</div></div>
    <div class="under"><b>2 · Reader / Editor</b><small>Read, annotate and edit</small></div>
  </div>
  <div class="card">
    <div class="frame"><img src="$P_3" alt="Tools"><div class="cap">3 · Tools — convert, merge, split, secure</div></div>
    <div class="under"><b>3 · Tools</b><small>Convert, merge, split, secure</small></div>
  </div>
  <div class="card">
    <div class="frame"><img src="$P_4" alt="Settings"><div class="cap">4 · Settings — themes, language, privacy</div></div>
    <div class="under"><b>4 · Settings</b><small>Themes, language, privacy</small></div>
  </div>
  <div class="card">
    <div class="frame"><img src="$P_5" alt="Recycle Bin"><div class="cap">5 · Recycle Bin — recover deleted PDFs</div></div>
    <div class="under"><b>5 · Recycle Bin</b><small>Recover deleted PDFs</small></div>
  </div>
</div>
<p class="hint">← scroll horizontally →</p>
<footer>PDF All Rounder · Reader · Editor · Scanner · Converter — one app, all your documents.</footer>
</body>
</html>
EOF

# ---------------------------------------------------------------------------
# 2) Full product tour page
# ---------------------------------------------------------------------------
cat > "$ASSETS/tour.html" <<EOF
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>PDF All Rounder — Product Tour</title>
<meta name="description" content="PDF All Rounder: a complete, privacy-first PDF reader, editor, scanner and converter for Android. 100% on-device processing.">
$SHARED_CSS
<style>
  .wrap { max-width:1060px; margin:0 auto; padding:0 22px; }
  .hero { padding:38px 22px 8px; text-align:center; }
  .hero img.banner { width:100%; max-width:1024px; border-radius:18px; border:1px solid var(--line); box-shadow:0 18px 44px rgba(0,0,0,.5); }
  .hero .appIcon { width:128px; height:128px; border-radius:29px; box-shadow:0 18px 44px rgba(0,0,0,.6); display:inline-block; }
  .hero .appIcon img { width:128px; height:128px; border-radius:29px; display:block; }
  .hero h1 { font-size:clamp(26px,4.5vw,40px); font-weight:800; margin-top:24px; }
  .hero h1 span { color:var(--accent2); }
  .hero p.tag { color:var(--muted); font-size:15.5px; margin-top:10px; max-width:640px; margin-left:auto; margin-right:auto; line-height:1.6; }
  .cta { margin-top:22px; display:flex; gap:12px; justify-content:center; flex-wrap:wrap; }
  .cta a { padding:11px 22px; border-radius:999px; font-size:14px; font-weight:700; }
  .cta a.primary { background:linear-gradient(135deg,var(--accent),#b3121f); color:#fff; }
  .cta a.ghost { border:1px solid var(--line); color:var(--ink); }
  section { padding:46px 0 6px; }
  section h2 { font-size:22px; font-weight:800; margin-bottom:6px; }
  section h2 span { color:var(--accent2); }
  section .sub { color:var(--muted); font-size:13.5px; margin-bottom:22px; }
  .grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(290px,1fr)); gap:16px; }
  .tile { background:var(--panel); border:1px solid var(--line); border-radius:16px; padding:20px; }
  .tile .ico { font-size:26px; }
  .tile h3 { font-size:15.5px; margin:10px 0 6px; }
  .tile p { color:var(--muted); font-size:13px; line-height:1.55; }
  .shots { display:flex; gap:14px; overflow-x:auto; padding:4px 2px 10px; scroll-snap-type:x mandatory; }
  .shots .s { flex:0 0 auto; scroll-snap-align:center; width:172px; border-radius:14px; overflow:hidden; border:1px solid var(--line); }
  .shots .s img { width:172px; height:383px; display:block; object-fit:cover; }
  .shots .s small { display:block; text-align:center; padding:7px 4px; color:var(--muted); font-size:11px; background:var(--panel); }
  .privacy { background:var(--panel); border:1px solid var(--line); border-radius:16px; padding:24px; margin-bottom:26px; }
  .privacy h3 { font-size:16px; margin-bottom:8px; }
  .privacy p { color:var(--muted); font-size:13.5px; line-height:1.6; }
  .privacy code { display:inline-block; margin-top:10px; font-size:12.5px; color:#9fd0ff; background:#0e1626; border:1px solid #22314d; padding:8px 12px; border-radius:8px; word-break:break-all; }
  footer { text-align:center; color:#5c6472; font-size:12px; padding:34px 20px 40px; border-top:1px solid var(--line); margin-top:30px; }
</style>
</head>
<body>
<div class="hero">
  <img class="banner" src="$G_GRAPHIC" alt="PDF All Rounder — Reader, Editor, Scanner, Converter">
  <div class="appIcon"><img src="$G_ICON" alt="PDF All Rounder app icon"></div>
  <h1>Your phone becomes a complete <span>PDF office</span></h1>
  <p class="tag">Read, annotate, scan, merge, split, encrypt and convert PDFs — fast and 100% on-device. No cloud uploads, no waiting, no limits on your documents.</p>
  <div class="cta">
    <a class="primary" href="#features">Explore the features</a>
    <a class="ghost" href="#screens">See it in action</a>
    <a class="ghost" href="https://dingdongames-ship-it.github.io/pdf-all-rounder/" target="_blank" rel="noopener">Privacy policy</a>
  </div>
</div>

<section id="features">
  <div class="wrap">
    <h2><span>Everything</span> you need, in one app</h2>
    <p class="sub">A native C++ (PDFium) engine keeps rendering lightning-fast — even for large documents.</p>
    <div class="grid">
      <div class="tile"><div class="ico">📖</div><h3>Reader</h3><p>Lightning-fast native rendering, pinch-to-zoom, page slider, thumbnails, bookmarks, search with highlight, read-aloud (TTS), document statistics and password-protected PDF support.</p></div>
      <div class="tile"><div class="ico">✏️</div><h3>Editor &amp; Annotations</h3><p>Draw freehand with color and stroke controls, highlight, underline, strikethrough, text boxes, signatures and watermarks — saved directly into the PDF.</p></div>
      <div class="tile"><div class="ico">📷</div><h3>Scanner &amp; OCR</h3><p>Turn your camera into a document scanner with live OCR overlay, auto edge detection, flattening and enhancement — export scans to PDF instantly.</p></div>
      <div class="tile"><div class="ico">🔧</div><h3>Tools &amp; Converters</h3><p>Merge or split PDFs, reorder and rotate pages, convert images and text to PDF, extract text from Word, Excel and PowerPoint, and export to Word (.docx).</p></div>
      <div class="tile"><div class="ico">🔒</div><h3>Security &amp; Privacy</h3><p>AES-256 encryption, password protection, biometric lock for sensitive files and a trash bin with recoverable deletions. Your files never leave your phone.</p></div>
      <div class="tile"><div class="ico">🤖</div><h3>Smart Features</h3><p>On-device translation (ML Kit), optional AI chat assistant for document questions, and edge detection powered by on-device ML — all offline-capable.</p></div>
    </div>
  </div>
</section>

<section id="screens">
  <div class="wrap">
    <h2><span>See</span> it in action</h2>
    <p class="sub">Real screens captured from a Pixel 10 Pro XL · 1344×2992 portrait.</p>
    <div class="shots">
      <div class="s"><img src="$G_1" alt="Library"><small>Library</small></div>
      <div class="s"><img src="$G_2" alt="Reader / Editor"><small>Reader / Editor</small></div>
      <div class="s"><img src="$G_3" alt="Tools"><small>Tools</small></div>
      <div class="s"><img src="$G_4" alt="Settings"><small>Settings</small></div>
      <div class="s"><img src="$G_5" alt="Recycle Bin"><small>Recycle Bin</small></div>
    </div>
  </div>
</section>

<section>
  <div class="wrap">
    <div class="privacy">
      <h3>🔐 Privacy-first by design</h3>
      <p>PDF All Rounder processes every document locally on your device. There is no account, no cloud storage, and your files are never uploaded. The optional AI chat sends only the text you type, under Google's terms. Read the full policy:</p>
      <code>https://dingdongames-ship-it.github.io/pdf-all-rounder/</code>
    </div>
  </div>
</section>

<footer>
  © 2026 PDF All Rounder · <a href="https://play.google.com/console" target="_blank" rel="noopener">Available on Google Play</a> · Processes documents 100% on-device.<br>
  Questions: <a href="mailto:dingdonggames@gmail.com">dingdonggames@gmail.com</a>
</footer>
</body>
</html>
EOF

echo "wrote $SHOTS/preview.html ($(wc -c < "$SHOTS/preview.html") bytes)"
echo "wrote $ASSETS/tour.html ($(wc -c < "$ASSETS/tour.html") bytes)"
