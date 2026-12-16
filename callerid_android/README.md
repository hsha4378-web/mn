# ناسینەوەی پێشمەرگە — Fawj3 Caller ID (Android)

Shows a card (salary, subscription, photo, name, rank, سریە, شوێنکار, ز, group, unit, residence, wife/children, note) over the call
screen when an incoming or outgoing call belongs to one of the bundled contacts. Offline, no libraries.

- Package `krd.fawj3.callerid`, minSdk 26, targetSdk 34.
- Incoming: `CallScreeningService` (role CALL_SCREENING, never blocks) + `PHONE_STATE` fallback.
- Outgoing: `CallRedirectionService` (role CALL_REDIRECTION, always `placeCallUnmodified()`) + `NEW_OUTGOING_CALL` / `PHONE_STATE` fallback.
- Card: `TYPE_APPLICATION_OVERLAY` from a short `specialUse` foreground service; closes on IDLE or after the chosen seconds.
- Numbers compare on the last 10 digits (`+964…`, `00964…`, `0…`, Arabic digits).

In-app: add / edit / delete people; «نوێکردنەوە لە ئێکسڵ» reads every sheet of an .xlsx / .csv, finds the
header row and columns by name (Kurdish / Arabic / English), matches people by UPN → phone → زنجیرە → name,
and shows a preview (old → new) before saving; manual column mapping is remembered. JSON/VCF update and a
full backup/restore file.

The card is an HTML template rendered in a WebView — see [DESIGN_GUIDE.md](DESIGN_GUIDE.md).

## Data (not in git — personal information)
Copy these two files into `app/src/main/assets/` before building:
`Fawj3_Contacts_v5.vcf` and `fawj3_callerid_data.json`. They are imported into the app's own
storage on first start; the in-app "Import VCF / JSON" button updates or replaces them later.

## Signing
Keep `signing/debug.keystore` (not in git). Builds use it when present, so a new APK installs
over the old one without losing the app's data.

## Build
Open the folder in Android Studio, or run `./gradlew assembleDebug`
→ `app/build/outputs/apk/debug/app-debug.apk`.
