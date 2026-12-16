# Card design guide (HTML) — ناسینەوەی پێشمەرگە

The person card (the call popup and the card inside the app) is an HTML page shown in a WebView.
The default design is `app/src/main/assets/card_template.html`. You can load your own design in the
app: **⚙️ ڕێکخستن → 🎨 دیزاین → 📂 دانانی دیزاینی نوێ (HTML)**. You can return to the default
with **↩️ گەڕاندنەوەی دیزاینی بنەڕەت**.

If your design fails (it shows nothing, or it does not finish loading within 2.5 seconds), the app uses the default design automatically.

## Placeholders

Write `{{name}}` and so on anywhere in the HTML. Every value is already HTML-escaped. An empty value
becomes an empty string.

| Placeholder | Value |
|---|---|
| `{{name}}` | ناو (full name) |
| `{{phone}}` | ژمارەی مۆبایل — all numbers, comma separated |
| `{{rank}}` | پلە |
| `{{z}}` | زنجیرە (Kurdish digits) |
| `{{sariya}}` | سریە |
| `{{workplace}}` | شوێنکار |
| `{{unit}}` | یەکە |
| `{{residence}}` | شوێنی نیشتەجێبوون |
| `{{group}}` | گروپ |
| `{{wife}}` | هاوسەر (Kurdish digits) |
| `{{children}}` | منداڵ (Kurdish digits) |
| `{{salary}}` | مووچە, formatted: `1,234,000 د.ع` |
| `{{subscription_amount}}` | ئابوونە, formatted: `25,000 د.ع` |
| `{{subscription_status}}` | the status text as written in the data (دراوە / نەدراوە / …) |
| `{{subscription_paid}}` | `true` = دراوە, `false` = نەدراوە, empty = unknown |
| `{{subscription_month}}` | مانگی کۆتایی ئابوونە |
| `{{note}}` | تێبینی |
| `{{photo}}` | the photo as a `data:image/jpeg;base64,…` URI (for `<img src>`), empty when there is no photo |
| `{{direction}}` | `📞 پەیوەندیی هاتوو` / `📤 پەیوەندیی دەرچوو` / empty inside the app |

## JavaScript

- `window.P` holds every field above as JSON. It is set before your own scripts run. It also has:
  `P.phones` (array), `P.upn`, `P.salary_raw` (unformatted),
  `P.subscription_paid` (`true` / `false` / `null`), `P.direction_code` (`"in"` / `"out"` / `""`),
  and `P.others` (names of other people with the same number).
- `Android.close()` closes the card (the popup or the in-app dialog).
- The card height is measured automatically from `document.body`. Do not give `body` a fixed
  `100vh` height. Keep `html, body { background: transparent }` so the rounded corners show.
- The phone is offline. Do not load fonts, images or scripts from the internet; put everything in the one file.
- Dragging the popup works on the whole card. Taps still reach your buttons.

## Display rules (the default design follows these)

1. Show ئابوونە and مووچە at the very top, in the largest text: `ئابوونە: 25,000 د.ع — ✓ دراوە` in green,
   or `✗ نەدراوە` in red, plus `مانگی کۆتایی ئابوونە: …`. Then `مووچە: 1,234,000 د.ع`. Show «—» when either is empty.
2. Then the photo, name and پلە; then سریە and شوێنکار in bold; then the rest.
3. Write full labels, never abbreviations: زنجیرە، پلە، سریە، شوێنکار، یەکە، شوێنی نیشتەجێبوون، گروپ،
   هاوسەر، منداڵ، مووچە، ئابوونە، مانگی کۆتایی ئابوونە، ژمارەی مۆبایل، تێبینی. Hide empty rows.
4. Keep the call direction (`{{direction}}`) and a ✕ button that calls `Android.close()`.

## Sample template (light, compact)

```html
<!DOCTYPE html>
<html dir="rtl"><head><meta charset="utf-8">
<style>
  html,body{margin:0;background:transparent;font-family:sans-serif}
  .c{background:#fff;color:#111;border-radius:18px;padding:12px;border:2px solid #0ea5e9}
  .top{display:flex;justify-content:space-between;font-size:13px;color:#0369a1}
  .x{border:0;background:#eee;border-radius:50%;width:32px;height:32px;font-size:18px}
  .sub{font-size:24px;font-weight:bold;text-align:center;border-radius:12px;padding:6px;margin-top:6px}
  .ok{background:#dcfce7;color:#15803d}.no{background:#fee2e2;color:#b91c1c}.na{background:#f1f5f9;color:#64748b}
  .sal{font-size:21px;font-weight:bold;text-align:center;margin:6px 0}
  .p{display:flex;gap:10px;align-items:center}
  .p img{width:76px;height:76px;border-radius:50%;object-fit:cover}
  .n{font-size:19px;font-weight:bold}.r{color:#0369a1}
  .row{font-size:14px;margin-top:4px}.row b{color:#64748b;font-weight:normal}
</style></head>
<body><div class="c">
  <div class="top"><span>{{direction}}</span><button class="x" onclick="Android.close()">✕</button></div>
  <div id="sub" class="sub na">ئابوونە: —</div>
  <div class="row" style="text-align:center">مانگی کۆتایی ئابوونە: {{subscription_month}}</div>
  <div class="sal">مووچە: <span id="sal">{{salary}}</span></div>
  <div class="p"><img id="ph" src="{{photo}}"><div><div class="n">{{name}}</div><div class="r">پلە: {{rank}}</div></div></div>
  <div class="row"><b>سریە:</b> <strong>{{sariya}}</strong></div>
  <div class="row"><b>شوێنکار:</b> <strong>{{workplace}}</strong></div>
  <div class="row"><b>زنجیرە:</b> {{z}} · <b>هاوسەر:</b> {{wife}} · <b>منداڵ:</b> {{children}}</div>
  <div class="row"><b>ژمارەی مۆبایل:</b> {{phone}}</div>
</div>
<script>
  var s = document.getElementById('sub');
  if (P.subscription_paid === true) { s.className = 'sub ok'; s.textContent = 'ئابوونە: ' + (P.subscription_amount || '') + ' — ✓ دراوە'; }
  else if (P.subscription_paid === false) { s.className = 'sub no'; s.textContent = 'ئابوونە: ' + (P.subscription_amount || '') + ' — ✗ نەدراوە'; }
  else if (P.subscription_amount) s.textContent = 'ئابوونە: ' + P.subscription_amount;
  if (!P.salary) document.getElementById('sal').textContent = '—';
  if (!P.photo) document.getElementById('ph').style.display = 'none';
</script>
</body></html>
```

To ask Claude for a new design: copy the list from **📋 لیستی خانەکان** in the app, describe the look
you want, and ask for one self-contained `.html` file that follows the rules above.
