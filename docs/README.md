# BM Keyboard — موقع التحميل / Landing page

سورس موقع ستاتيك لتحميل تطبيق **BM Keyboard** (كيبورد أندرويد بشكل الآيفون).
Static source for the BM Keyboard download page. No framework, no build step, no external requests.

---

## ١) عربي

### إيه اللي في الفولدر

```
index.html              الصفحة كلها (عربي، RTL)
assets/css/style.css    التنسيق + الوضع الليلي
assets/js/main.js       سطر لينك التحميل + تبديل الوضع + السكرينات الناقصة
assets/img/screen-1..6.png   سكرينات التطبيق (٦ صور حقيقية من الموبايل)
                            1 عربي · 2 إنجليزي · 3 الأدوات الذكية · 4 الإعدادات · 5 متجر الاستيكرز · 6 متجر الثيمات
assets/img/logo.svg     أيقونة/فافيكون
mockups/                ملفات الموك-أب الأصلية (اختياري، مش محتاجها للنشر)
```

الصفحة مش بتحمّل أي حاجة من الإنترنت: الخطوط من الجهاز نفسه، ومفيش CDN ولا خطوط جوجل.

### تغيير لينك التحميل (سطر واحد)

افتح `assets/js/main.js` وغيّر أول سطر:

```js
const DOWNLOAD_URL = "https://github.com/BMCodz/bm-keyboard-store";
```

كل أزرار التحميل في الصفحة بتاخد اللينك من السطر ده.
(نفس اللينك موجود كمان في `href` جوه `index.html` كخطة بديلة لو الجافاسكريبت متوقف عند الزائر — لو غيّرت اللينك بشكل دائم، غيّره في المكانين.)

### السكرينات

الصور في `assets/img/` بأسماء ثابتة. عشان تحط سكرينات حقيقية من جهازك، بدّل نفس الست ملفات بنفس الأسماء ومش محتاج تلمس أي كود:

| الملف | المفروض يبان فيه | الـ alt اللي في الصفحة |
|---|---|---|
| `screen-1.png` | الكيبورد بالعربي، شريط الأدوات فوق الحروف | الكيبورد العربي |
| `screen-2.png` | الكيبورد بالإنجليزي بمفاتيح بيضا بستايل الآيفون | الكيبورد الإنجليزي |
| `screen-3.png` | لوحة الأدوات الذكية وخانة «اكتب التغيير المطلوب» | الأدوات الذكية |
| `screen-4.png` | صفحة الإعدادات | الإعدادات |
| `screen-5.png` | متجر الاستيكرز (تاب Stickers) | متجر الاستيكرز |
| `screen-6.png` | متجر الخطوط (تاب Fonts) | متجر الخطوط |

- المقاس الحالي: ٥٧٦ × ١٢٠٢ بكسل (نسبة ٩:١٩ تقريبًا)، مقصوصة عشان تشيل شريط الحالة والنافيجيشن. أي سكرين شوت بنفس النسبة هتطلع مظبوطة.
- لو ملف ناقص، الصفحة بتعرض مكانه بشكل هادي مع اسم الملف بدل ما تبان صورة مكسورة.
- الصور الست الحالية سكرينات حقيقية من الموبايل. لو غيّرت شكل التطبيق، بدّلها بسكرينات جديدة بنفس الأسماء.

### إعادة توليد الموك-أب (اختياري)

فولدر `mockups/` فيه موك-أب قديم للتصميم (من غير ما يلمس `assets/img/`). `mockups/build.py` بيكتب HTML لكل شاشة وبعدين يصوّرها بـ Chrome في `mockups/preview/`:

```bash
cd mockups
python3 build.py      # بيكتب screen-N.html + preview/screen-N.png
```

الملفات دي للمعاينة بس، ومش بتتحط في الصفحة.

لو عدّلت التصميم في التطبيق، تقدر تعدّل الملف ده وتعيد التصدير بدل ما ترسم من الأول.

### النشر على GitHub Pages

1. اعمل ريبو جديد (أو استخدم ريبو موجود) وارفع محتويات الفولدر ده في الجذر — يعني `index.html` يكون في أول الريبو.
2. من الريبو: **Settings → Pages**.
3. تحت **Build and deployment** اختار **Source: Deploy from a branch**.
4. اختار **Branch: main** و **Folder: / (root)** واضغط **Save**.
5. استنى دقيقة، واللينك هيبقى `https://<اسم-اليوزر>.github.io/<اسم-الريبو>/`.

ملاحظات:
- لو رفعته على ريبو `<اسم-اليوزر>.github.io` هيشتغل على `https://<اسم-اليوزر>.github.io/` على طول.
- كل اللينكات في الصفحة نسبية (`assets/...`)، فمفيش أي إعداد زيادة.
- عايز دومين خاص؟ **Settings → Pages → Custom domain**، وبعدها ضيف `CNAME` في الريبو.

### النشر على أي استضافة تانية

ارفع محتويات الفولدر زي ما هي على Netlify / Cloudflare Pages / أي هوستنج ستاتيك. مفيش build command ولا output directory — الجذر هو `index.html`.

### حاجات صغيرة

- الوضع الليلي: زرار الشمس/القمر في الشريط فوق، وبيتبع إعداد الجهاز أول مرة، وبيتفتكر اختيار الزائر.
- بيانات التواصل كلها في سكشن `<section id="contact">` جوه `index.html`:
  - فيسبوك: `https://www.facebook.com/dr.dasem/`
  - واتساب: `01070150251` — ولينك `wa.me` مكتوب جنبه في نفس المكان
  - إيميل: `bmbzns@gmail.com`
- حقوق النشر في الفوتر: `© bmcodz`.

---

## ٢) English

### What's inside

```
index.html              the whole page (Arabic, RTL)
assets/css/style.css    styles + light/dark theme
assets/js/main.js       the download link constant, theme toggle, missing-screenshot fallback
assets/img/screen-1..6.png   the six screenshots
assets/img/logo.svg     icon / favicon
mockups/                the mockup sources (optional, not needed to deploy)
```

Nothing is loaded from the internet: system fonts only, no framework, no CDN, no build step.

### Change the download link (one line)

Open `assets/js/main.js` and edit the first line:

```js
const DOWNLOAD_URL = "https://github.com/BMCodz/bm-keyboard-store";
```

Every download button on the page takes its `href` from that constant.
The same URL also sits in the `href` attributes in `index.html` as a no-JavaScript fallback, so if you change it permanently, change both places.

### Screenshots

Replace the six files in `assets/img/` keeping the same names; no code change needed:

| File | What it should show | Caption on the page |
|---|---|---|
| `screen-1.png` | Arabic keyboard with the toolbar row | الكيبورد العربي |
| `screen-2.png` | English keyboard, light iOS-style keys | الكيبورد الإنجليزي |
| `screen-3.png` | Writing Tools panel and its "Describe your change" field | الأدوات الذكية |
| `screen-4.png` | Settings | الإعدادات |
| `screen-5.png` | Sticker store (Stickers tab) | متجر الاستيكرز |
| `screen-6.png` | Font store (Fonts tab) | متجر الخطوط |

- Current size: 576 x 1202 px (about 9:19), cropped to drop the status and navigation bars. Any capture with that ratio drops in cleanly.
- If a file is missing the page shows a quiet placeholder with the file name instead of a broken image.
- The six images shipped here are real device captures. When the app's look changes, replace them with new captures using the same file names.

### Regenerating the mockups (optional)

`mockups/` keeps an older design mockup set. `mockups/build.py` writes one HTML file per screen and renders each with headless Chrome into `mockups/preview/`, so it never overwrites the real captures in `assets/img/`:

```bash
cd mockups
python3 build.py
```

Those files are for previewing the design only; the page does not use them.

### Hosting on GitHub Pages

1. Create a repo and upload the contents of this folder to its root (`index.html` at the top level).
2. In the repo: **Settings → Pages**.
3. Under **Build and deployment**, set **Source: Deploy from a branch**.
4. Pick **Branch: main** and **Folder: / (root)**, then **Save**.
5. After a minute the site is at `https://<user>.github.io/<repo>/`.

If the repo is named `<user>.github.io`, the site is served at `https://<user>.github.io/`.
All paths are relative, so there is nothing else to configure. For a custom domain use **Settings → Pages → Custom domain**.

### Hosting anywhere else

Upload the folder as-is to Netlify, Cloudflare Pages or any static host. No build command, no output directory: the root is `index.html`.

### Small notes

- Theme: the sun/moon button in the header; it follows the device setting on first visit and remembers the visitor's choice.
- Contact details live in `<section id="contact">` in `index.html`: Facebook `https://www.facebook.com/dr.dasem/`, WhatsApp `01070150251` (with its `wa.me` link next to it), email `bmbzns@gmail.com`.
- Footer copyright: `© bmcodz`.
