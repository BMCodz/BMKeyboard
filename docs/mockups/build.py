#!/usr/bin/env python3
"""Build the six BM Keyboard screenshot mockups (HTML -> PNG).

These are mockups drawn from the app's own design language (iOS-like keys,
light palette, rounded cards), not real device captures. They are meant to be
replaced by real screenshots with the same six filenames.

Run from the mockups/ folder:   python3 build.py
Writes screen-N.html here and, when Google Chrome is installed, renders
preview/screen-N.png at 1080 x 2340. The page itself uses the real device
captures in ../assets/img/, which this script does not touch.
"""
import os, shutil, subprocess

HERE = os.path.dirname(os.path.abspath(__file__))
IMG = os.path.join(HERE, "preview")   # previews only: never touches ../assets/img

SB_ICONS = ('<svg width="52" height="34" viewBox="0 0 52 34" fill="#000">'
            '<rect x="0" y="22" width="8" height="12" rx="2"/><rect x="12" y="16" width="8" height="18" rx="2"/>'
            '<rect x="24" y="9" width="8" height="25" rx="2"/><rect x="36" y="0" width="8" height="34" rx="2"/></svg>'
            '<svg width="46" height="34" viewBox="0 0 46 34" fill="none" stroke="#000" stroke-width="4.5" stroke-linecap="round">'
            '<path d="M3 12a30 30 0 0 1 40 0"/><path d="M11 20a18 18 0 0 1 24 0"/>'
            '<circle cx="23" cy="28" r="3" fill="#000" stroke="none"/></svg>'
            '<svg width="68" height="32" viewBox="0 0 68 32"><rect x="1" y="1" width="58" height="30" rx="8" '
            'fill="none" stroke="#000" stroke-opacity=".38" stroke-width="2"/><rect x="5" y="5" width="42" height="22" rx="5" fill="#000"/>'
            '<path d="M64 11v10a6 6 0 0 0 0-10z" fill="#000" fill-opacity=".4"/></svg>')

def statusbar():
    return ('<div class="statusbar"><div class="sb-time">9:41</div>'
            '<div class="right">' + SB_ICONS + '</div></div>')

def page(title, body_class, extra_css, content, direction="rtl", lang="ar"):
    return ('<!doctype html><html lang="' + lang + '" dir="' + direction + '"><head><meta charset="utf-8">'
            '<title>' + title + '</title>'
            '<link rel="stylesheet" href="mock.css">'
            '<style>' + extra_css + '</style></head>'
            '<body class="' + body_class + '" dir="' + direction + '"><div class="screen">'
            + statusbar() + content + '</div></body></html>')

KEY_DEL = ('<svg width="56" height="42" viewBox="0 0 56 42" fill="none" stroke="#000" stroke-width="3.4" '
           'stroke-linecap="round" stroke-linejoin="round"><path d="M20 5h28a6 6 0 0 1 6 6v20a6 6 0 0 1-6 6H20L3 21z"/>'
           '<path d="M28 15l13 12M41 15L28 27"/></svg>')
KEY_SHIFT = ('<svg width="46" height="42" viewBox="0 0 46 42" fill="none" stroke="#000" stroke-width="3.4" '
             'stroke-linecap="round" stroke-linejoin="round"><path d="M23 4l18 19h-9v13H14V23H5z"/></svg>')
KEY_GLOBE = ('<svg width="46" height="42" viewBox="0 0 46 42" fill="none" stroke="#000" stroke-width="3.2">'
             '<circle cx="23" cy="21" r="17"/><ellipse cx="23" cy="21" rx="7.5" ry="17"/>'
             '<path d="M6 21h34M9 12h28M9 30h28"/></svg>')
KEY_EMOJI = ('<svg width="46" height="42" viewBox="0 0 46 42" fill="none" stroke="#000" stroke-width="3.2">'
             '<circle cx="23" cy="21" r="17"/><circle cx="16" cy="16" r="2.6" fill="#000" stroke="none"/>'
             '<circle cx="30" cy="16" r="2.6" fill="#000" stroke="none"/>'
             '<path d="M13 25a12 12 0 0 0 20 0" stroke-linecap="round"/></svg>')
KEY_STICKER = ('<svg width="46" height="44" viewBox="0 0 46 44" fill="none" stroke="#000" stroke-width="3.2" '
               'stroke-linejoin="round"><path d="M7 6h24l8 8v24H7z"/><path d="M31 6v8h8"/>'
               '<path d="M15 26a9 9 0 0 0 16 0" stroke-linecap="round"/></svg>')

AR_ROWS = ["ض ص ث ق ف غ ع ه خ ح ج", "ش س ي ب ل ا ت ن م ك", "ظ ط ذ د ز ر و ة ى"]

def ar_keyboard(sugg):
    out = ['<div class="keyboard">']
    out.append('<div class="sugg">' + ''.join('<span>' + s + '</span>' for s in sugg) + '</div>')
    for r in AR_ROWS:
        out.append('<div class="row">')
        for ch in r.split():
            out.append('<div class="key">' + ch + '</div>')
        out.append('</div>')
    out.append('<div class="row">')
    out.append('<div class="key special" style="flex-grow:1.4"><span class="lbl" style="font-size:46px">١٢٣</span></div>')
    out.append('<div class="key special">' + KEY_GLOBE + '</div>')
    out.append('<div class="key special">' + KEY_EMOJI + '</div>')
    out.append('<div class="key special">' + KEY_STICKER + '</div>')
    out.append('<div class="key space">مسافة</div>')
    out.append('<div class="key special">' + KEY_DEL + '</div>')
    out.append('</div></div>')
    return ''.join(out)

EN_ROWS = ["q w e r t y u i o p", "a s d f g h j k l"]

def en_keyboard(sugg):
    out = ['<div class="keyboard">']
    out.append('<div class="sugg">' + ''.join('<span>' + s + '</span>' for s in sugg) + '</div>')
    for r in EN_ROWS:
        out.append('<div class="row">')
        for ch in r.split():
            out.append('<div class="key" style="font-size:58px">' + ch + '</div>')
        out.append('</div>')
    out.append('<div class="row">')
    out.append('<div class="key special" style="flex-grow:1.45">' + KEY_SHIFT + '</div>')
    for ch in "z x c v b n m".split():
        out.append('<div class="key" style="font-size:58px">' + ch + '</div>')
    out.append('<div class="key special" style="flex-grow:1.45">' + KEY_DEL + '</div>')
    out.append('</div>')
    out.append('<div class="row">')
    out.append('<div class="key special"><span class="lbl">123</span></div>')
    out.append('<div class="key special">' + KEY_GLOBE + '</div>')
    out.append('<div class="key special">' + KEY_EMOJI + '</div>')
    out.append('<div class="key special">' + KEY_STICKER + '</div>')
    out.append('<div class="key space" style="font-size:40px">space</div>')
    out.append('<div class="key special"><span class="lbl" style="font-size:34px">return</span></div>')
    out.append('</div></div>')
    return ''.join(out)

NOTES_CSS = """
.notes{flex:1;background:#fff;padding:0 44px 26px;display:flex;flex-direction:column}
.nav{height:132px;display:flex;align-items:center;justify-content:space-between;margin:0 -44px 0;padding:0 40px;
  background:#F9F9FB;border-bottom:2px solid var(--hair)}
.nav .t{font-size:46px;font-weight:600}
.nav .b{font-size:44px;color:#0A84FF}
.note-h{font-size:64px;font-weight:700;margin:34px 0 18px}
.note-p{font-size:52px;line-height:1.85;color:#1C1C1E}
.cursor{display:inline-block;width:5px;height:52px;background:#0A84FF;vertical-align:-9px;margin-inline-start:4px}
body.en .note-h,body.en .note-p,body.en .nav .t,body.en .nav .b{font-family:var(--font-en)}
body.en .note-p{text-align:left}
body.en .cursor{margin-left:4px;margin-right:0}
"""

def notes_app(title_ar, body_ar, en=False):
    if en:
        nav = '<div class="nav"><div class="b">&#8249; Notes</div><div class="b">Done</div></div>'
        h, p = 'Quick note', body_ar
    else:
        nav = ('<div class="nav"><div class="b">&#8249;</div><div class="t">' + title_ar + '</div>'
               '<div class="b">تم</div></div>')
        h, p = 'أفكار سريعة', body_ar
    return ('<div class="app"><div class="notes">' + nav + '<div class="note-h">' + h + '</div>'
            '<div class="note-p">' + p + '<span class="cursor"></span></div></div></div>')

def screen1():
    app = notes_app("ملاحظة جديدة",
                    "الاجتماع يوم الأحد الساعة العاشرة، ومحتاج أجهّز الأرقام قبلها. "
                    "وكمان أرتّب العرض على اللابتوب.")
    return page("BM Keyboard - Arabic", "ar", NOTES_CSS, app + ar_keyboard(["الأحد", "العاشرة", "قبلها"]))

def screen2():
    app = notes_app("", "The build is done, see you tomorrow at nine. I will send the notes after the standup.", en=True)
    return page("BM Keyboard - English", "en", NOTES_CSS,
                app + en_keyboard(["tomorrow", "at nine", "The build"]), direction="ltr", lang="en")

# ---------------------------------------------------------------- screen 3: Writing Tools
WT_CSS = NOTES_CSS + """
.sheet-wt{position:absolute;inset-inline:0;bottom:0;background:#F2F2F7;border-radius:44px 44px 0 0;
  padding:22px 36px 40px;box-shadow:0 -14px 60px rgba(0,0,0,.22)}
.hdr{display:flex;align-items:center;justify-content:space-between;margin-bottom:6px}
.hdr h2{font-size:56px;font-weight:700;letter-spacing:-.5px}
.badge{font-family:var(--font-en);font-size:32px;font-weight:600;color:#0A84FF;background:rgba(10,132,255,.12);
  padding:10px 22px;border-radius:100px;letter-spacing:.3px}
.sheet-wt .sub{font-size:36px;color:var(--ink-2);margin-bottom:24px}
.lbl2{font-size:32px;color:var(--ink-2);margin:0 6px 10px}
.box{background:#fff;border-radius:26px;padding:28px 30px;font-size:44px;line-height:1.7;color:#1C1C1E}
.box.out{background:rgba(10,132,255,.08);border:2px solid rgba(10,132,255,.28)}
.box .fix{color:#0A84FF;font-weight:600}
.chips{display:flex;gap:16px;margin:26px 0 22px;flex-wrap:nowrap}
.chip{flex:1;text-align:center;font-size:36px;padding:20px 10px;border-radius:100px;background:#fff;color:#1C1C1E;
  border:2px solid rgba(60,60,67,.12);white-space:nowrap}
.chip.on{background:#0A84FF;color:#fff;border-color:#0A84FF}
.field{background:#fff;border-radius:24px;padding:26px 30px;font-size:40px;color:var(--ink-2);margin-bottom:26px}
.btns{display:flex;gap:18px}
.btn{flex:1;text-align:center;font-size:44px;font-weight:600;padding:28px 0;border-radius:26px}
.btn.p{background:#0A84FF;color:#fff}
.btn.g{background:rgba(120,120,128,.14);color:#0A84FF}
"""

def screen3():
    app = notes_app("ملاحظة جديدة",
                    "الاجتماع يوم الاحد الساعة العاشرة ومحتاج اجهز الارقام قبلها")
    sheet = ('<div class="dim"></div><div class="sheet-wt">'
             '<div class="grabber"></div>'
             '<div class="hdr"><h2>الأدوات الذكية</h2><div class="badge">Gemini</div></div>'
             '<div class="sub">تصحيح وإعادة صياغة بمفتاحك الخاص</div>'
             '<div class="lbl2">النص</div>'
             '<div class="box">الاجتماع يوم الاحد الساعة العاشرة ومحتاج اجهز الارقام قبلها</div>'
             '<div class="lbl2" style="margin-top:22px">النسخة المقترحة</div>'
             '<div class="box out">الاجتماع يوم <span class="fix">الأحد</span> الساعة العاشرة، ومحتاج '
             '<span class="fix">أجهّز الأرقام</span> قبلها.</div>'
             '<div class="chips"><div class="chip on">تصحيح</div><div class="chip">إعادة صياغة</div>'
             '<div class="chip">Concise</div><div class="chip">Friendly</div></div>'
             '<div class="field">اكتب التغيير المطلوب…</div>'
             '<div class="btns"><div class="btn g">نسخ</div><div class="btn p">تطبيق</div></div>'
             '</div>')
    return page("BM Keyboard - Writing Tools", "ar", WT_CSS, app + sheet)

# ---------------------------------------------------------------- screen 4: Translate
TR_CSS = NOTES_CSS + """
.panel{flex:0 0 auto;background:#fff;border-radius:40px 40px 0 0;padding:30px 40px 44px;
  box-shadow:0 -14px 60px rgba(0,0,0,.14)}
.hdr{display:flex;align-items:center;justify-content:space-between;margin-bottom:26px}
.hdr h2{font-size:56px;font-weight:700;letter-spacing:-.5px}
.pill{font-size:32px;color:#34C759;background:rgba(52,199,89,.14);padding:12px 24px;border-radius:100px}
.tcard{background:#F2F2F7;border-radius:26px;padding:24px 28px}
.tcard .lang{font-size:30px;color:var(--ink-2);margin-bottom:8px;display:flex;justify-content:space-between}
.tcard .txt{font-size:44px;line-height:1.6;color:#1C1C1E}
.tcard .txt.en{font-family:var(--font-en);text-align:left;direction:ltr}
.swap{width:88px;height:88px;border-radius:50%;background:#0A84FF;display:flex;align-items:center;
  justify-content:center;margin:-14px auto;position:relative;z-index:2;box-shadow:0 6px 18px rgba(10,132,255,.35)}
.btns{display:flex;gap:18px;margin-top:30px}
.btn{flex:1;text-align:center;font-size:44px;font-weight:600;padding:28px 0;border-radius:26px}
.btn.p{background:#0A84FF;color:#fff}
.btn.g{background:rgba(120,120,128,.14);color:#0A84FF}
"""
SWAP_ICON = ('<svg width="46" height="46" viewBox="0 0 46 46" fill="none" stroke="#fff" stroke-width="4" '
             'stroke-linecap="round" stroke-linejoin="round"><path d="M13 8v30M13 8L6 15M13 8l7 7"/>'
             '<path d="M33 38V8M33 38l-7-7M33 38l7-7"/></svg>')

def screen4():
    app = notes_app("ملاحظة جديدة", "صباح الخير، هكون عندك الساعة عشرة. لو فيه أي حاجة ناقصة قولي قبلها.")
    panel = ('<div class="panel">'
             '<div class="hdr"><h2>الترجمة</h2><div class="pill">على الجهاز</div></div>'
             '<div class="tcard"><div class="lang"><span>العربية</span></div>'
             '<div class="txt">صباح الخير، هكون عندك الساعة عشرة.</div></div>'
             '<div class="swap">' + SWAP_ICON + '</div>'
             '<div class="tcard"><div class="lang"><span>English</span></div>'
             '<div class="txt en">Good morning, I will be with you at ten.</div></div>'
             '<div class="btns"><div class="btn g">نسخ</div><div class="btn p">إدراج</div></div>'
             '</div>')
    return page("BM Keyboard - Translate", "ar", TR_CSS, app + panel)

# ---------------------------------------------------------------- screen 5: stickers
ST_CSS = NOTES_CSS + """
.panel{flex:0 0 auto;background:#fff;border-radius:40px 40px 0 0;padding:22px 0 0;
  box-shadow:0 -14px 60px rgba(0,0,0,.14)}
.names{display:flex;gap:44px;padding:8px 40px 0;overflow:hidden}
.names div{font-size:38px;color:var(--ink-2);padding-bottom:18px;white-space:nowrap;position:relative}
.names div.on{color:#000;font-weight:700}
.names div.on::after{content:"";position:absolute;inset-inline:0;bottom:0;height:5px;background:#000;border-radius:3px}
.grid{display:grid;grid-template-columns:repeat(4,1fr);gap:22px;padding:26px 40px 24px}
.st{background:#F2F2F7;border-radius:28px;aspect-ratio:1/1;display:flex;align-items:center;justify-content:center}
.st svg{width:150px;height:150px}
.tools{display:flex;gap:18px;padding:0 40px 44px}
.tool{flex:1;text-align:center;font-size:36px;padding:24px 0;border-radius:24px;background:#F2F2F7;color:#0A84FF}
.tool.solid{background:#0A84FF;color:#fff}
"""

def st(kind):
    s = '<svg viewBox="0 0 100 100" fill="none" stroke="#111" stroke-width="5.5" stroke-linecap="round">'
    if kind == "happy":
        s += '<circle cx="50" cy="50" r="36"/><circle cx="38" cy="42" r="4.5" fill="#111"/><circle cx="62" cy="42" r="4.5" fill="#111"/><path d="M33 60a20 20 0 0 0 34 0"/>'
    elif kind == "laugh":
        s += '<circle cx="50" cy="50" r="36"/><path d="M30 44a9 9 0 0 1 16 0M54 44a9 9 0 0 1 16 0"/><path d="M32 58h36a18 18 0 0 1-36 0z" fill="#111"/>'
    elif kind == "wink":
        s += '<circle cx="50" cy="50" r="36"/><circle cx="38" cy="42" r="4.5" fill="#111"/><path d="M55 42a9 9 0 0 1 16 0"/><path d="M34 61a19 19 0 0 0 32 0"/>'
    elif kind == "sad":
        s += '<circle cx="50" cy="50" r="36"/><circle cx="38" cy="42" r="4.5" fill="#111"/><circle cx="62" cy="42" r="4.5" fill="#111"/><path d="M35 68a18 18 0 0 1 30 0"/>'
    elif kind == "surprised":
        s += '<circle cx="50" cy="50" r="36"/><circle cx="38" cy="41" r="5" fill="#111"/><circle cx="62" cy="41" r="5" fill="#111"/><ellipse cx="50" cy="65" rx="9" ry="11"/>'
    elif kind == "heart":
        s = ('<svg viewBox="0 0 100 100"><path d="M50 84C24 66 12 54 12 39a19 19 0 0 1 38-7 19 19 0 0 1 38 7c0 15-12 27-38 45z" '
             'fill="#FF3B5C"/></svg>')
    elif kind == "star":
        s = ('<svg viewBox="0 0 100 100"><path d="M50 10l12 26 28 3-21 19 6 28-25-14-25 14 6-28L10 39l28-3z" '
             'fill="#FFB300"/></svg>')
    elif kind == "thumb":
        s += '<path d="M34 46v36H22a6 6 0 0 1-6-6V52a6 6 0 0 1 6-6z" fill="#111"/><path d="M34 46l14-30a10 10 0 0 1 12 8v16h18a8 8 0 0 1 8 10l-6 24a10 10 0 0 1-10 8H34z"/>'
    elif kind == "moon":
        s = ('<svg viewBox="0 0 100 100"><path d="M62 12a38 38 0 1 0 26 58A32 32 0 0 1 62 12z" fill="#5E5CE6"/></svg>')
    elif kind == "fire":
        s = ('<svg viewBox="0 0 100 100"><path d="M50 10c14 18 6 24 12 34 4-4 6-10 6-16 10 12 16 24 16 34a34 34 0 0 1-68 0c0-16 10-26 18-38 2 6 6 10 10 12 0-10-2-18 6-26z" '
             'fill="#FF7A00"/></svg>')
    elif kind == "flower":
        s = ('<svg viewBox="0 0 100 100"><g fill="#FF5E8A">'
             '<circle cx="50" cy="26" r="16"/><circle cx="74" cy="42" r="16"/><circle cx="65" cy="70" r="16"/>'
             '<circle cx="35" cy="70" r="16"/><circle cx="26" cy="42" r="16"/></g>'
             '<circle cx="50" cy="50" r="13" fill="#FFC61A"/></svg>')
    elif kind == "cool":
        s += ('<circle cx="50" cy="50" r="36"/><rect x="22" y="36" width="24" height="14" rx="5" fill="#111"/>'
              '<rect x="54" y="36" width="24" height="14" rx="5" fill="#111"/><path d="M46 42h8"/>'
              '<path d="M34 63a20 20 0 0 0 32 0"/>')
    return s + '</svg>'

def screen5():
    app = notes_app("ملاحظة جديدة", "الاجتماع يوم الأحد الساعة العاشرة. هبعت الأجندة قبلها بيوم.")
    kinds = ["happy", "laugh", "heart", "wink", "sad", "star", "thumb", "surprised",
             "cool", "moon", "fire", "flower"]
    grid = ''.join('<div class="st">' + st(k) + '</div>' for k in kinds)
    panel = ('<div class="panel">'
             '<div class="names"><div class="on">مصر</div><div>المفضلة</div><div>الأخيرة</div>'
             '<div>حزمي</div><div>أساسي</div></div>'
             '<div class="grid">' + grid + '</div>'
             '<div class="tools"><div class="tool solid">استيراد حزمة</div>'
             '<div class="tool">من فولدر واتساب</div></div>'
             '</div>')
    return page("BM Keyboard - Stickers", "ar", ST_CSS, app + panel)

# ---------------------------------------------------------------- screen 6: settings
SET_CSS = """
.app{background:#F2F2F7}
.top{padding:6px 0 2px;text-align:center}
.icon{width:158px;height:158px;border-radius:40px;margin:0 auto 16px;background:#fff;
  box-shadow:0 10px 30px rgba(0,0,0,.10);display:flex;align-items:center;justify-content:center;
  font-family:var(--font-en);font-size:68px;font-weight:700;letter-spacing:-2px;color:#0A84FF}
.top .name{font-size:54px;font-weight:700}
.top .ver{font-size:30px;color:var(--ink-2);margin-top:6px}
.gtitle{font-size:29px;color:var(--ink-2);padding:15px 54px 7px}
.group{background:#fff;margin:0 32px;border-radius:28px;overflow:hidden}
.r{display:flex;align-items:center;gap:24px;padding:10px 30px;position:relative;font-size:42px}
.r + .r::before{content:"";position:absolute;inset-inline-start:110px;top:0;height:2px;background:var(--hair);width:calc(100% - 110px)}
.tile{width:66px;height:66px;border-radius:16px;display:flex;align-items:center;justify-content:center;flex:0 0 66px}
.tile svg{width:38px;height:38px}
.r .ch{margin-inline-start:auto;color:#C4C4C8;font-family:var(--font-en);font-size:40px;line-height:1}
"""

def row(label, color, glyph):
    return ('<div class="r"><div class="tile" style="background:' + color + '">' + glyph +
            '</div><div>' + label + '</div><div class="ch">&#8250;</div></div>')

G = {
 "theme": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2"><circle cx="14" cy="14" r="10"/><path d="M14 4a10 10 0 0 0 0 20z" fill="#fff" stroke="none"/></svg>',
 "sound": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linejoin="round"><path d="M4 11h5l6-5v16l-6-5H4z"/><path d="M19 10a6 6 0 0 1 0 8" stroke-linecap="round"/></svg>',
 "height": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 4v20M9 9l5-5 5 5M9 19l5 5 5-5"/></svg>',
 "photo": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linejoin="round"><rect x="3" y="5" width="22" height="18" rx="3"/><circle cx="10" cy="12" r="2"/><path d="M5 21l7-7 4 4 3-3 4 4"/></svg>',
 "spark": '<svg viewBox="0 0 28 28" fill="#fff"><path d="M14 2l2.9 7.1L24 12l-7.1 2.9L14 22l-2.9-7.1L4 12l7.1-2.9z"/></svg>',
 "globe": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2"><circle cx="14" cy="14" r="10"/><ellipse cx="14" cy="14" rx="4.4" ry="10"/><path d="M4 14h20"/></svg>',
 "mic": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round"><rect x="10" y="3" width="8" height="13" rx="4"/><path d="M6 13a8 8 0 0 0 16 0M14 21v4"/></svg>',
 "sticker": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linejoin="round"><path d="M5 4h14l5 5v15H5z"/><path d="M19 4v5h5"/><path d="M10 16a5 5 0 0 0 9 0" stroke-linecap="round"/></svg>',
 "book": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linejoin="round"><path d="M4 5h7a3 3 0 0 1 3 3v14a3 3 0 0 0-3-3H4z"/><path d="M24 5h-7a3 3 0 0 0-3 3v14a3 3 0 0 1 3-3h7z"/></svg>',
 "swap": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 10h14a4 4 0 0 1 4 4"/><path d="M22 18H8a4 4 0 0 1-4-4"/><path d="M9 7l-3 3 3 3M19 15l3 3-3 3"/></svg>',
 "down": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M14 4v12M9 11l5 5 5-5M4 21v3h20v-3"/></svg>',
 "info": '<svg viewBox="0 0 28 28" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round"><circle cx="14" cy="14" r="10"/><path d="M14 12v7M14 9v.5"/></svg>',
}

def screen6():
    g1 = (row("المظهر والخطوط", "#FF2D55", G["theme"]) + row("الأصوات والاهتزاز", "#FF3B30", G["sound"]) +
          row("ارتفاع الكيبورد", "#FF9500", G["height"]) + row("خلفية الكيبورد", "#34C759", G["photo"]))
    g2 = (row("الأدوات الذكية", "#5856D6", G["spark"]) + row("الترجمة", "#007AFF", G["globe"]) +
          row("الإملاء الصوتي", "#AF52DE", G["mic"]))
    g3 = (row("الاستيكرز والإيموجي", "#FFCC00", G["sticker"]) + row("القاموس", "#5AC8FA", G["book"]) +
          row("اختصارات النص", "#8E8E93", G["swap"]))
    g4 = (row("التحديثات", "#34C759", G["down"]) + row("عن التطبيق", "#8E8E93", G["info"]))
    content = ('<div class="app">'
               '<div class="top"><div class="icon">BM</div><div class="name">BM Keyboard</div>'
               '<div class="ver">الإصدار 7.12</div></div>'
               '<div class="gtitle">الكيبورد</div><div class="group">' + g1 + '</div>'
               '<div class="gtitle">الذكاء الاصطناعي</div><div class="group">' + g2 + '</div>'
               '<div class="gtitle">المحتوى</div><div class="group">' + g3 + '</div>'
               '<div class="gtitle">عام</div><div class="group">' + g4 + '</div>'
               '</div>')
    return page("BM Keyboard - Settings", "ar", SET_CSS, content)

BUILDERS = [screen1, screen2, screen3, screen4, screen5, screen6]

def main():
    for i, fn in enumerate(BUILDERS, start=1):
        p = os.path.join(HERE, "screen-%d.html" % i)
        open(p, "w", encoding="utf-8").write(fn())
        print("wrote", p)
    chrome = shutil.which("google-chrome") or shutil.which("chromium")
    if not chrome:
        print("no Chrome found; HTML written, PNGs not rendered")
        return
    os.makedirs(IMG, exist_ok=True)
    for i in range(1, len(BUILDERS) + 1):
        out = os.path.join(IMG, "screen-%d.png" % i)
        subprocess.run([chrome, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                        "--force-device-scale-factor=1", "--window-size=1080,2340",
                        "--virtual-time-budget=3000", "--default-background-color=FFFFFFFF",
                        "--screenshot=" + out, "file://" + os.path.join(HERE, "screen-%d.html" % i)],
                       check=False, capture_output=True)
        print("rendered", out, os.path.getsize(out) if os.path.exists(out) else "MISSING")

if __name__ == "__main__":
    main()
