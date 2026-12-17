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

## The banner (call popup)

On a call, the card is a **heads-up banner** at the top of the screen, not a full-screen page:

- Its width is the screen width minus 12dp on each side. It sits just under the status bar.
- **Its height follows your page.** The app measures `document.body` automatically after load,
  after images load and on every size change, then sets the window to that height, up to
  **45 % of the screen**. Content taller than that scrolls inside the banner. You may also call
  `Android.resize(h)` yourself, where `h` is the height in CSS pixels.
- Keep the design short: a collapsed view of about 150–200 px, with details that expand.
- The app does the slide-in, slide-out and swipe-up-to-dismiss. The window itself is transparent, so give your
  card its own `border-radius` (24px), `box-shadow`, and a little `body` padding (e.g. `3px 3px 14px`) so
  the shadow is not cut off. Keep `html, body { background: transparent }`.
- Touches outside the banner go to the phone's call screen, so the call can still be answered or rejected.

## JavaScript

- `window.P` holds every field above as JSON. It is set before your own scripts run. It also has:
  `P.phones` (array), `P.upn`, `P.salary_raw` (unformatted),
  `P.subscription_paid` (`true` / `false` / `null`), `P.direction_code` (`"in"` / `"out"` / `""`),
  `P.others` (names of other people with the same number),
  and `P.mode` (`"popup"` = the call banner, `"app"` = the card inside the app, which should start expanded).
- `Android.close()` closes the card: the banner slides up, or the in-app dialog closes.
- `Android.resize(h)` is optional, because the height is measured automatically.
- **Hooks**: optional functions the app calls if your page defines them:
  - `window.cardEnter()`: the banner starts sliding in. Use it to start your own animations, e.g. fading the
    ئابوونە / مووچە numbers in one after the other.
  - `window.cardToggle()`: the user tapped the banner. Expand or collapse your details; animate with a CSS
    transition and the window height follows frame by frame.
  - `window.cardExit()`: the banner starts sliding out.
- A swipe up on the banner dismisses it. A tap is passed to your buttons (✕) **and** to `cardToggle`.
- The phone is offline. Do not load fonts, images or scripts from the internet; put everything in the one file.
- Older designs without hooks still work: they are measured automatically and simply do not expand.

## Display rules (the default design follows these)

1. Collapsed banner: photo (round, 48px), name + پلە, then ئابوونە and مووچە in the largest text: `ئابوونە: 25,000 د.ع — ✓ دراوە` in green,
   or `✗ نەدراوە` in red, plus `مانگی کۆتایی ئابوونە: …`. Then `مووچە: 1,234,000 د.ع`. Show «—» when either is empty.
2. Expanded: سریە and شوێنکار in bold, then the rest. Show subscription status as a green / red edge strip.
3. Write full labels, never abbreviations: زنجیرە، پلە، سریە، شوێنکار، یەکە، شوێنی نیشتەجێبوون، گروپ،
   هاوسەر، منداڵ، مووچە، ئابوونە، مانگی کۆتایی ئابوونە، ژمارەی مۆبایل، تێبینی. Hide empty rows.
4. Keep the call direction (`{{direction}}`) and a ✕ button that calls `Android.close()`.

## Sample template (light banner, expands on tap)

```html
<!DOCTYPE html>
<html dir="rtl"><head><meta charset="utf-8">
<style>
  html,body{margin:0;background:transparent;font-family:sans-serif}
  body{padding:3px 3px 14px}
  .c{position:relative;overflow:hidden;background:#fff;color:#111;border-radius:24px;padding:10px 14px;
     box-shadow:0 8px 22px rgba(0,0,0,.35)}
  .edge{position:absolute;top:0;bottom:0;right:0;width:6px;background:#94a3b8}
  .ok .edge{background:#16a34a}.no .edge{background:#dc2626}
  .top{display:flex;justify-content:space-between;font-size:12px;color:#0369a1}
  .x{border:0;background:#eee;border-radius:50%;width:28px;height:28px}
  .p{display:flex;gap:10px;align-items:center}
  .p img{width:48px;height:48px;border-radius:50%;object-fit:cover}
  .n{font-size:18px;font-weight:bold}.r{color:#0369a1}
  .sub{font-size:21px;font-weight:bold;margin-top:6px}.ok .sub{color:#15803d}.no .sub{color:#b91c1c}
  .sal{font-size:19px;font-weight:bold}
  .num{opacity:0;transition:opacity .35s}.in .num{opacity:1}.in .sal{transition-delay:.08s}
  .more{max-height:0;overflow:hidden;transition:max-height .25s}
  .row{font-size:14px;margin-top:4px}.row b{color:#64748b;font-weight:normal}
</style></head>
<body><div class="c" id="c"><div class="edge"></div>
  <div class="top"><span>{{direction}}</span><button class="x" onclick="Android.close()">✕</button></div>
  <div class="p"><img id="ph" src="{{photo}}"><div><div class="n">{{name}}</div><div class="r">پلە: {{rank}}</div></div></div>
  <div id="sub" class="sub num">ئابوونە: —</div>
  <div class="sal num">مووچە: <span id="sal">{{salary}}</span></div>
  <div class="more" id="more">
    <div class="row"><b>مانگی کۆتایی ئابوونە:</b> {{subscription_month}}</div>
    <div class="row"><b>سریە:</b> <strong>{{sariya}}</strong></div>
    <div class="row"><b>شوێنکار:</b> <strong>{{workplace}}</strong></div>
    <div class="row"><b>زنجیرە:</b> {{z}} · <b>هاوسەر:</b> {{wife}} · <b>منداڵ:</b> {{children}}</div>
    <div class="row"><b>ژمارەی مۆبایل:</b> {{phone}}</div>
  </div>
</div>
<script>
  var c = document.getElementById('c'), s = document.getElementById('sub'), m = document.getElementById('more');
  if (P.subscription_paid === true) { c.classList.add('ok'); s.textContent = 'ئابوونە: ' + (P.subscription_amount || '') + ' ✓ دراوە'; }
  else if (P.subscription_paid === false) { c.classList.add('no'); s.textContent = 'ئابوونە: ' + (P.subscription_amount || '') + ' ✗ نەدراوە'; }
  else if (P.subscription_amount) s.textContent = 'ئابوونە: ' + P.subscription_amount;
  if (!P.salary) document.getElementById('sal').textContent = '—';
  if (!P.photo) document.getElementById('ph').style.display = 'none';
  window.cardEnter = function () { document.body.classList.add('in'); };
  window.cardToggle = function () { m.style.maxHeight = m.style.maxHeight && m.style.maxHeight !== '0px' ? '0px' : m.scrollHeight + 'px'; };
  if (P.mode === 'app') { m.style.maxHeight = 'none'; document.body.classList.add('in'); }
</script>
</body></html>
```

To ask Claude for a new design: copy the list from **📋 لیستی خانەکان** in the app, describe the look
you want, and ask for one self-contained `.html` file that follows the rules above.
