# Mockups (معاينة التصميم)

> الصور الست اللي الموقع بيستخدمها في `../assets/img/` هي **سكرين شوت حقيقية من الموبايل**، مش من هنا.
> الفولدر ده فيه موك-أب للتصميم اتعمل قبل كده، للمعاينة بس.
> The six images the site uses in `../assets/img/` are **real device captures**. This folder holds an older design mockup, for preview only.

- `mock.css` — الشكل المشترك (ستايل الآيفون: مفاتيح، شريط اقتراحات، كروت).
- `build.py` — بيكتب `screen-N.html` هنا، ولو لقى Chrome بيصدّر `preview/screen-N.png`. **مش بيكتب في `../assets/img/`**، فتشغيله مش بيلمس سكرينات الموقع.
- `screen-N.html` — ناتج التوليد، تقدر تفتحه في المتصفح.

It writes `screen-N.html` here and, when Chrome is present, `preview/screen-N.png`. It never writes to `../assets/img/`, so running it cannot overwrite the site's real screenshots.

```bash
cd mockups && python3 build.py
```
