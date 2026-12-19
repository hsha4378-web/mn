# UPDATE v2 — same project, change only what is below (do NOT rebuild from scratch)

The card-reader app already exists. Keep its structure, screens and exports. This update fixes: (1) wrong names, (2) cards where only the back side is read, (3) weak child data. Attached files:
- `card_template_front.png`, `card_template_back.png` — the card layout with every field region marked.
- `card_regions.json` — the same regions as normalized `[x0,y0,x1,y1]` of the card rectangle.
- `kurdish_names_fawj3.json` — 1,110 real name tokens from our unit with frequency (preferred spellings).
- The user also has an Excel with columns **ناو | UPN | ژمارەی کارتی نیشتیمانی** of all 467 peshmerga (`Fawj3_Names_UPN_NID_*.xlsx`). Add an import for it (Settings → «لیستی پێشمەرگەکان»), store in Room table `roster(upn, name, nid)`.

---

## 1. Read cards by REGION, not the whole page

Lessons learned from testing on real scans:
- Whole-page OCR misses many cards (blue/colored backgrounds, photos of paper, shadows). Always: detect each card → perspective-correct → normalize → OCR small crops.
- **Pre-processing per crop**: grayscale → divide by heavy blur (flat-field, radius ≈ 3% of card width) → ×238 → contrast stretch. Upscale every crop so the text height is ≥ 40 px (card width ≥ 1600 px). Light unsharp mask. Do NOT hard-binarize Arabic text (dots disappear).
- **Card detection**: OpenCV — threshold on saturation+brightness vs white paper, morphology close, contours with 4 corners and aspect 1.45–1.75 → `warpPerspective` to 1600×1009. If a contour holds 2 cards side by side (aspect ≈ 3.2) split it in half. Fallback: find the MRZ block (3 lines of `[A-Z0-9<]{30}`) with ML Kit on the whole page and derive the card rectangle from it (MRZ spans card x 0.03–0.97, y 0.62–0.96).
- **Orientation**: if MRZ lines are found upside down / rotated, rotate 90/180 and retry. Front side: the 12-digit NID must be in region `nid_front`; if not found, try rotation 180.
- **Refine the template with anchors**: after warping, locate the MRZ (back) or the NID number (front) and shift/scale the template boxes so they match the actual card. Add 12% padding to every box.

### Back side — regions (`card_template_back.png`)
| region | what | how |
|---|---|---|
| `MRZ_line1_docno_NID` | `IDIRQ`+doc no(9)+check+**NID(12)** | ML Kit Latin, whitelist `A-Z0-9<` |
| `MRZ_line2_birth_sex_expiry` | birth YYMMDD+chk, M/F, expiry YYMMDD+chk | checksum 7-3-1, repair O↔0 I↔1 S↔5 B↔8 Z↔2 G↔6 |
| `MRZ_line3_name_latin` | Latin first name (e.g. `<<MXHMD`, `ALBRZNJY<<DNYA`) | used to verify the Arabic name |
| `issue_date` | `YYYY/MM/DD` (2nd text row) | digits only |
| `expiry_date` | `YYYY/MM/DD` (3rd row) | must equal MRZ expiry |
| `birth_date` | `YYYY/MM/DD` (5th row) | must equal MRZ birth |
| `family_no` | 18 chars `\d{4}[A-Z][0-9A-Z]{13}` e.g. `1317E3671504835014`, `1328L00M8050015301` | |

### Front side — regions (`card_template_front.png`)
| region | what |
|---|---|
| `nid_front` | 12-digit NID (digits only) |
| `doc_no_front` | doc number like `AL7279172`, `A71664828`, `G70215827` — **equals the doc number in MRZ line 1 of the back** |
| `name`, `father`, `grandfather` | Arabic/Kurdish names (value part only; the label column at right is NOT part of the value) |
| `mother`, `mother_father` | used for family checks |
| `sex` | ذكر / انثى |
| `photo_NEVER_SEND` | never OCR, never send anywhere |

## 2. Fix "only the back is read" (front/back pairing)
Pair a front with a back using, in this order:
1. **doc number**: front `doc_no_front` == MRZ line-1 doc number (strongest; both printed, Latin+digits, reliable).
2. **NID**: front NID == MRZ NID (exact, or Hamming ≤ 2 → flag).
3. **Position**: on scanned pages the back and front of the same card are side by side in the same row (left/right columns). Same row index + similar height → pair.
4. **Family + names**: unpaired front whose father == peshmerga first name and sex/birth fit an unpaired back.
If a back has no front after all pages: mark «ڕووی کارت نەدۆزرایەوە», keep NID/dates, and fill the name from the family rules in §4 (child = MRZ Latin name transliterated + father + grandfather) — never leave a family member without a name.
Log for every page how many fronts/backs/pairs were found (debug screen) so missing ones are visible.

## 3. Google API for names (user now has a key)
Use Gemini (model configurable). Rules that cut errors:
- Send **one request per card front**, containing ONLY the name-value crops (name, father, grandfather, mother, mother_father) stacked vertically, each labelled with a Latin tag drawn on the image (`[NAME]`, `[FATHER]`…). Never send photo/NID/MRZ.
- Put the known context **in the prompt** so the model chooses, not guesses:
  - the MRZ Latin first name of this card (e.g. `MXHMD`), the sex, the birth year;
  - the peshmerga's full name from the roster (§4) when the card belongs to his family;
  - the expected father/grandfather (e.g. "father should be «مریوان», grandfather «محمد»");
  - the 30 most similar names from `kurdish_names_fawj3.json` for each field (by MRZ transliteration + fuzzy match of the offline OCR).
- Ask for strict JSON `{name, father, grandfather, mother, mother_father, confidence:{...}, unreadable:[...]}`; temperature 0; "copy exactly as printed; Kurdish letters ە ێ ۆ ڵ ڕ ڤ گ چ پ ژ ک ی; do not translate; if unsure choose from the candidate list only when it matches the image".
- Post-check every answer (§5). If it fails, retry once with a 1.5× larger crop of only that field; if still failing → flag for the user.
- Digits/dates are NOT taken from Gemini — they come from MRZ (checksum) and the back text. Gemini may be asked for the back only as a *second opinion* when the MRZ checksum fails twice.

## 4. Roster: find the peshmerga by NID, reuse his name
- When a card's NID is in `roster` → that person is the **peshmerga**. Use the roster name as his name (do not OCR-override it; show OCR only as info). Take UPN from roster.
- Split roster name into first / father / grandfather (first three tokens).
- For every other card in the same family (same family number):
  - **child**: father must = peshmerga first name, grandfather = peshmerga father → set them directly from the roster; only the child's own first name needs reading. Full child name = `<child first> <pesh first> <pesh father>`.
  - **wife**: her father ≠ peshmerga first name; read her name normally; children's `mother` field should equal her first name → use it to confirm/correct the wife's first name.
- Use the roster name tokens as top-ranked candidates in the dictionary for that family.
- If no card NID matches the roster: show «پێشمەرگە لە لیستدا نییە» and let the user pick from a searchable roster list.

## 5. Name validation / correction (offline, always)
1. Normalize: Arabic ي/ى→ی, ك→ک, ة→ە (for Kurdish names), remove tatweel/diacritics, collapse spaces; strip label words that leaked in (الاسم ناو الأب باوک الجد بابیر اللقب نازناو الأم دایک).
2. **MRZ check**: transliterate the Arabic first name → Latin (rules: ئا/ا→A, ە/ه→H or A, و→W, ۆ→O/W, ی/ێ→Y or I, خ→X, ش→SH, چ→CH, ژ→ZH, ڤ→V, ر/ڕ→R, ل/ڵ→L, ح→H, ع→(drop), ق→Q, ک→K, گ→G, ج→J, پ→P, ف→F, ز→Z, س→S, ص→S, ط→T, ت→T, د→D, ب→B, م→M, ن→N; vowels optional). Compare with MRZ line 3 by edit distance after removing vowels. Real examples: محمد→MXHMD, مریوان→MRYWAN, دیدار→DXYADAR, میرڤان→MXYARVAN, کاروان→KARWAN, بازین/بارین→BARXYAN, شادۆست→XSHADXOVST, کیوان→KHXYAWAN, نمە→NMH. Note the extra `X`/`XY`/`KH` characters — treat X as a separator/vowel marker, not a letter.
3. **Dictionary**: fuzzy-match each token to `kurdish_names_fawj3.json` (Levenshtein on normalized forms + MRZ consonant skeleton). Auto-correct only if distance ≤ 1 and the MRZ check agrees; else show the top 3 suggestions as chips.
4. **Family consistency** (§4) overrides OCR for father/grandfather of children.
5. Known OCR confusions to try as alternatives: ئ↔ن, ە↔ه, ێ↔ی, ڵ↔ل, ڕ↔ر, ڤ↔ف, ۆ↔و, ب↔ت↔ث↔ن (dots), ج↔ح↔خ, ر↔ز, د↔ذ, س↔ش, ص↔ض, ع↔غ.
6. Every name has a status: ✔ (MRZ + dictionary agree), ⚠ (one check failed), ✘ (both failed) — ✘ and ⚠ go to the «پێویستی بە پشکنین» filter, with the field crop shown next to the input.

## 6. Children — highest priority fields
For each child the 4 fields **NID, birth date, issue date, expiry date** must be right:
- NID: MRZ line 1 (after checksum on doc no) AND front NID; if they differ → red. NID usually starts with the birth year (e.g. born 2016 → `2016…`); if not → warn.
- Birth: MRZ (checksum) == back `birth_date` text. Expiry: MRZ (checksum) == back `expiry_date` text.
- Issue: back `issue_date` text, then validate: child cards are valid **6 years** (expiry = issue + 6y − 1 day) **or capped at age 12** (expiry = birth + 12y − 1 day). Adults 10 years. If the OCR issue date does not satisfy the rule, re-OCR that crop at 2× and try digit swaps (1↔7, 3↔8, 5↔6, 0↔8); if still no match → keep OCR value, mark ⚠. If no issue date could be read: compute it only for the 6y/10y case and mark «حیسابکراو»; for the age-12-cap case leave it empty and mark «پێویستی بە سکان».
- Child age: boys born before 2009-01-01 are not counted for allowance (show a grey tag, don't delete). Girls stay. Max 4 children counted.
- Show children's 4 fields in a compact table with ✔/⚠/✘ per field.

## 7. Test / acceptance
- Unit tests: region mapping on a warped card, doc-number pairing, MRZ→transliteration examples above (all must match), roster lookup, child date rules.
- On the user's test PDF: every back must have a paired front or a reason shown; peshmerga names = roster names; children father/grandfather always filled.
- Keep all existing exports; ministry Excel child name = `<child first> <pesh first> <pesh father>`.
