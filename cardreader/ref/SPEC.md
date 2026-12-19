# Fawj3 Card Reader — Android app (new project)

Build a native Android app (Kotlin, Jetpack Compose, minSdk 26, target latest) that reads **Iraqi national ID cards** (البطاقة الوطنية) from PDFs, photos or the camera, groups them into families, lets the user review/fix, and exports data for two systems. UI language: **Kurdish Sorani, RTL** (all strings in `strings.xml`). Must build with `./gradlew assembleDebug` and produce an installable APK. No paid services.

Reference files in `ref/` (a working HTML/JS prototype — port its logic, do not embed it):
- `ref/engine.js` — flat-field normalisation, MRZ parsing + checksum repair, back-side date/family-number parsing, page analysis by anchors.
- `ref/assemble.js` — merging fronts/backs by NID, family grouping, role guessing, issue-date rules.
- `ref/ministry_template.xlsx` — exact headers of the ministry import Excel (3 sheets).

---

## 1. What must be extracted (only these)

Per person (peshmerga, wife, children):
| field | primary source | fallback |
|---|---|---|
| National ID number (12 digits) | MRZ line 1 (back) | front big number; must agree |
| Birth date | MRZ line 2 + checksum | back text `تاريخ الولادة` |
| Sex | MRZ line 2 | front `ذكر/انثى` |
| Expiry date | MRZ line 2 + checksum | back text `تاريخ النفاذ` |
| Issue date | back text `تاريخ الاصدار` (first date line) | computed (see §5), flagged |
| Family number (الرقم العائلي, 18 chars e.g. `1315L0M73740011901`, `1317E3671504835014`) | back text | — |
| Name: first / father / grandfather (+ mother, for checks) | **front, Arabic script** | MRZ line 3 (Latin, first name only) |

Marriage date / contract number are typed by the user later — just provide empty editable fields.

## 2. Card layout facts (from real scans)
- Scans are A4 pages, usually 2 columns: back of card on one side, front on the other; 1–6 cards per page; pages may be photos (shadow, perspective, coloured backgrounds) or flatbed scans. Cards of one family may span pages; page order is not guaranteed.
- Back: header lines with dates `YYYY/MM/DD`, family number line, then 3 MRZ lines (TD1, 30 chars):
  - L1: `IDIRQ` + doc no (9) + check + **NID (12)** + `<<<`
  - L2: `YYMMDD`(birth)+check + `M|F` + `YYMMDD`(expiry)+check + `IRQ` …
  - L3: transliterated **first name only**, e.g. `<<MXHMD<<<`, `<<KARZAN<<<`, `ALBRZNJY<<DNYA` (surname<<name).
- Front: NID printed large top-centre; labelled lines `الاسم / ناو`, `الأب / باوک`, `الجد / بابیر`, `اللقب / نازناو`, `الأم / دایک`, `الجد / بابیر` (mother's father), `الجنس / رەگەز`. Names are Arabic/Kurdish script.

## 3. Pipeline

1. **Input**: PDF via `android.graphics.pdf.PdfRenderer` (render ~2200 px wide), images from gallery (multi-select), or CameraX (live capture, one card side at a time, auto-capture when MRZ checksums pass).
2. **Pre-processing (critical — learned the hard way)**: grayscale → divide by a heavy blur of itself (flat-field, see `normalize()` in engine.js) → ×238. Without this, coloured/blue card backgrounds make OCR return nothing on many pages. Also try deskew. Use OpenCV (`org.opencv:opencv` from Maven Central) for card detection (contours, perspective warp) where possible; fall back to the anchor approach in engine.js (find MRZ lines / 12-digit numbers on the whole page and crop around them).
3. **Latin/digits OCR (offline)**: Google **ML Kit Text Recognition v2, bundled Latin model** (`com.google.mlkit:text-recognition`, on-device, free). Use for MRZ, dates, NID, family number.
4. **MRZ**: parse + ICAO 7-3-1 checksum; on failure try single-char swaps O↔0, I↔1, S↔5, B↔8, Z↔2, G↔6 until checksum passes (see `candidates()`). Years: birth `YY<=current YY` → 20YY else 19YY; expiry always 20YY. Line 3 name: strip leading `<`/K/L noise, cut at `<` or runs of `K/L/C`.
5. **Arabic names** — ML Kit has no Arabic script. Two engines, user-selectable in Settings:
   - **A. Google Gemini API (online, recommended for names)** — see §4.
   - **B. Offline**: Tesseract via `cz.adaptech.tesseract4android` with bundled `ara.traineddata` (best). Lower accuracy; always mark names "پێویستی بە پشکنین".
6. **Merge**: key by NID; front↔back match exact or Hamming ≤2 on NID (flag if not exact). Group by family number (merge numbers within Hamming ≤2 into the most frequent one, flag the change).
7. **Roles**: oldest adult male = peshmerga; wife = adult female whose father ≠ peshmerga first name and age close; rest children. User can change role per person. Also use names: children's father name == peshmerga first name; children's mother == wife's first name.

## 4. Google Gemini for names (online mode)
- User pastes their own free API key (Google AI Studio, no card needed) in Settings; store with EncryptedSharedPreferences. Model name configurable (default: a current Flash model on the free tier). Respect free-tier rate limits (queue, 1 request at a time, retry with backoff on 429).
- **Privacy — send the minimum**: crop ONLY the name block of the front (lines الاسم/الأب/الجد/الأم/الجد) — **never send the photo, the NID number, MRZ, or the back side.** Downscale to ≤1000 px. Show a first-run warning in Kurdish: free-tier Google may store/review inputs; ask explicit consent; toggle to disable online mode entirely. App works fully offline without it.
- Prompt (JSON mode, `responseMimeType: application/json`): "This is the name block of an Iraqi national ID card (Arabic/Kurdish Sorani script). Return JSON {name, father, grandfather, mother, mother_father, sex} exactly as printed, keep Kurdish letters (ە ێ ۆ ڵ ڕ ڤ گ چ پ ژ ک ی) as printed, no translation, empty string if unreadable, plus confidence 0–1 per field." Optionally batch several crops in one request (label them) to save quota.
- Batch both: run offline first (instant), then upgrade names from Gemini in background; show which engine produced each name.

## 5. Validation & review rules (name review = "پێداچوونەوە")
Flag (yellow/red) instead of silently accepting:
- MRZ checksum failed; front NID ≠ back NID; NID not 12 digits; NID prefix vs birth year mismatch (NID starts with birth year for most cards, e.g. 1985… / 2016…).
- **Name consistency inside a family** (strong check): child.father == peshmerga.name; child.grandfather == peshmerga.father; child.mother == wife.name; wife.father not equal peshmerga.name. If OCR disagrees, propose the family-consistent spelling.
- **MRZ transliteration check**: transliterate the Arabic first name to Latin with the rules below and compare to MRZ L3 (edit distance); mismatch → flag. Kurdish/Arabic→MRZ rules seen on real cards: ئا/ا→A (XI+A sometimes for ئا), ە/ه→H or A, و→W, ۆ→O/W, ی/ێ→Y, ی as vowel→I sometimes, خ→X, ش→SH, چ→CH, ژ→ZH, ڤ→V, ڕ/ر→R, ڵ/ل→L, ح→H, ع→dropped/A, ق→Q, ک/ك→K, گ→G, ج→J. Use also the reverse (MRZ→Kurdish candidates) to rank OCR alternatives. Known OCR confusion: printed «ئ» often read as «ن».
- Optional **name dictionary**: user can import a list of known names (CSV/Excel column) — fuzzy-correct to nearest known name, show both.
- Dates: issue < expiry; adult cards valid 10 years (expiry = issue + 10y − 1 day); children 6 years, or capped at age 12 (expiry = birth + 12y − 1 day). If issue date unreadable → compute (10y/6y), mark «حیسابکراو»; if age-12 cap case → leave empty, mark «پێویستی بە سکان». **Expired cards are NOT an error.**
- Family members with different family numbers → flag (user may mark «تازە زەواج»).
- Show next to every value a **thumbnail crop of where it was read** so the user verifies by eye.

## 6. Screens (Kurdish, RTL, dark theme, large touch targets)
1. **Home**: «PDF هەڵبژێرە», «وێنە», «کامێرا», recent jobs, Settings.
2. **Processing (live)**: progress «لاپەڕە X لە Y — ماوە نزیکەی Z خولەک», pause/stop/resume; panel «📡 دوایین لاپەڕەی خوێندراو» with page thumbnail and every record read from it (NID, DOB ✔/✘, EXP ✔/✘, issue, family no, name). Families touched by the last page jump to top with green outline. Run in a **foreground service** (WorkManager) so 100+ page PDFs continue with screen off; persist results per page in **Room** so a crash/kill resumes where it stopped.
3. **Review**: list of families → family detail with editable rows (role, name parts, NID, birth, sex, issue, expiry), field crops, flags, filter «تەنها کێشەدارەکان». Swipe to delete a wrong record, merge two records, move person to another family.
4. **Export** (§7).
5. **Settings**: OCR engine (offline / Gemini), API key, model, consent, name dictionary import, UPN list import, clear all data.

## 7. Exports (save to Downloads via MediaStore + share sheet; every file gets a new timestamped name, never overwrite)
1. **Ministry Excel** — exactly the 3 sheets/headers of `ref/ministry_template.xlsx`:
   - `کارمەند`: UPN *, ناوی کارمەند, ژمارەی کارتی نیشتمانی, الرقم العائلی, مۆبایل, ڕۆژی/مانگی/ساڵی دەرچوونی کارت, ڕۆژی/مانگی/ساڵی بەسەرچوونی کارت
   - `هاوسەر`: UPN *, ناوی کارمەند, ناوی هاوسەر *, پیشەی هاوسەر, ڕەگەزنامە, وەزارەتی هاوسەر, فەرمانگەی هاوسەر, ڕۆژی/مانگی/ساڵی هاوسەرگیری, ژمارەی گرێبەستی هاوسەرگیری (digits only, e.g. `351/م.ن/2008` → `351`), ژمارەی کارتی نیشتمانی, الرقم العائلی
   - `منداڵان`: UPN *, ناوی کارمەند, ناوی منداڵ *, ڕەگەز * (نێر/مێ), ڕۆژی/مانگی/ساڵی لەدایکبوون *, دۆخ, ژمارەی کارتی نیشتمانی, الرقم العائلی, ڕۆژی/مانگی/ساڵی دەرچوونی کارت, ڕۆژی/مانگی/ساڵی بەسەرچوونی کارت
   - All cells text (`@`), day/month zero-padded, font Arial. Use a lightweight xlsx writer that works on Android (e.g. `org.dhatim:fastexcel`) — not full Apache POI.
   - Child full name = child first name + peshmerga first + father names (e.g. `ئادەم ئاکار جبار`).
2. **Scan_Check patch (.txt, JSON one line)** for the user's existing HTML system:
```
{"v":5,"app":"Scan_Check","date":"YYYY-MM-DD","patch":{"<UPN>":{
 "k":"<UPN>","s":"<ز no>","n":"<full name>","r":"<rank>","g":"<group>","st":"کارا","u":"<UPN>","id":"<NID>","m":"<mobile>","w":"<unit>",
 "sc":1,"pv":<integer, must be larger than the previous one; use epoch seconds>,
 "fm":[["s",name,"نێر",birth,nid,famno,issue,expiry,""],["w",...,"مێ",...],["c",name,"نێر|مێ",birth,nid,famno,issue,expiry,""]],
 "md":"<marriage YYYY-MM-DD or empty>","mc":"<contract digits or empty>",
 "f":{"h":"<wife name>","c":[["<child first name>","<birth year>"]],"p":[],"m":[]},
 "fp":[],"pr":[],"nf":[],"nt":["<notes: what was computed/uncertain>"]}}}
```
   Keep fields `s,n,r,g,w,m` from the imported UPN list when known, else empty strings.
3. **CSV** (UTF-8 BOM) and **JSON** of all rows; **raw debug JSON** (all OCR text per page) for troubleshooting.
4. **Per-person PDF zip**: folder `ز<no> - <full name>/فۆڕمی دەرماڵە.pdf` containing that family's page images (plain sRGB JPEG inside PDF, no ICC — otherwise they show black in the user's viewer) + `index.json` `{"v":1,"app":"fawj3_scan","people":[{"k":UPN,"d":folder,"f":[[file,"n"]]}]}`.

## 8. UPN lookup (optional, separate from reading)
Import an Excel (salary list / Access export) with columns UPN, name, NID, ز no, rank, group, unit, mobile → match peshmerga by NID (exact) then by fuzzy name. **Reading must never depend on this data**; it only fills UPN/rank/etc. for exports and shows «لە لیستدا نییە» if no match.

## 9. Accuracy test mode (developer screen, hidden behind long-press on version)
Import a ground-truth JSON (list of {nid, birth, expiry, issue, famno, name, role}) and show per-field accuracy % and a list of mismatches, so the user can test with a known PDF.

## 10. Security & privacy
- Offline by default; INTERNET permission is used only by the Gemini module, and only when enabled.
- `FLAG_SECURE` on all screens with ID data; app data in internal storage; «سڕینەوەی هەموو داتا» button; optional app PIN.
- Never log NIDs to Logcat in release builds.
- Every export screen shows: «⚠️ ژمارەی ناسنامەی تێدایە — بە واتسئاپ مەینێرە».

## 11. Performance targets
- Offline: ≤5 s per page on a Galaxy S22 Ultra; 100-page PDF in background without OOM (process one page at a time, recycle bitmaps).
- Gemini: queue with rate limit; resumable.

## 12. Deliverables / acceptance
- Full Gradle project, README in Kurdish (how to build on the laptop with Android Studio, how to get a free Gemini key, how to install the APK).
- Unit tests: MRZ parser (checksums, O/0 repair, year rules), date rules (10y/6y/12-cap), family-number merge, transliteration matcher, xlsx headers equal the template.
- Manual test: open a multi-page PDF of family cards → families appear live → export ministry Excel opens in Excel with correct sheets.

Work incrementally: first MRZ + export (offline), then fronts/names (Tesseract), then Gemini, then camera.
