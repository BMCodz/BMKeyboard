# Egyptian sticker packs v1 for BM Keyboard Store

Three ready-to-install packs, 12 stickers each, original artwork drawn for this store.

## What is in here

```
stickers/
  masry-reactions/     ردود مصرية      masry-reactions.wastickers + .json + preview.png
  sohba-memes/         ميمز الشلة      sohba-memes.wastickers + .json + preview.png
  kayata-w-dafa/       كياتة ودفا      kayata-w-dafa.wastickers + .json + preview.png
manifest-entries.json   the 3 entries to append to your manifest.json
```

## How to install (3 steps)

1. Copy the three folders from `stickers/` into the store's `stickers/` directory.
2. Open `manifest.json` and add the three paths below to the `"stickers"` array:

```json
"stickers": [
  "stickers/limmy/limmy.json",
  "stickers/baba/baba.json",
  "stickers/cuppy/cuppy.json",
  "stickers/cuppy2/cuppy2.json",
  "stickers/cuppy3/cuppy3.json",
  "stickers/masry-reactions/masry-reactions.json",
  "stickers/sohba-memes/sohba-memes.json",
  "stickers/kayata-w-dafa/kayata-w-dafa.json"
]
```

3. Bump `"version"` in `manifest.json` (for example `1.1.0` to `1.2.0`) and push.

`manifest-entries.json` holds the same three entries in full, if you would rather merge it
programmatically.

## Format, checked against what the store already uses

Each `<id>.json` uses the same fields as your existing pack files:
`id, name, author, version, sizeKb, license, tags, previewUrl, description, fileUrl, fileFormat`.
`previewUrl` and `fileUrl` are written relative to the repo root, which is how your
existing files do it and matches `manifest.json`'s `baseUrl`.

Inside each `.wastickers` archive:

- `1.webp` ... `12.webp`, 512x512, under 100 KB each
- `tray.png`, 96x96, under 50 KB
- `title.txt` (pack name in Arabic), `author.txt` (`BMCodz`)

That is the standard WhatsApp static sticker layout: 512x512, max 100 KB per sticker,
3 to 30 stickers per pack, tray 96x96 and max 50 KB.
(WhatsApp Help Center, "How to create and share custom stickers and sticker packs";
WhatsApp's own `Limits.swift` in github.com/WhatsApp/stickers.)

## Two things to check on your side

1. **Sticker file names.** `baba` and `limmy` use numbered `.webp` files; `cuppy`,
   `cuppy2` and `cuppy3` use `sticker_1.png`, `sticker_2.png`, and a 512x512 `tray.png`.
   These packs use the WhatsApp-standard numbered `.webp` plus a 96x96 tray. If your
   loader wants the `sticker_N` form, rename inside the archive:

   ```bash
   cd /tmp && rm -rf x && mkdir x && cd x
   unzip /path/to/masry-reactions.wastickers
   for f in *.webp; do mv "$f" "sticker_${f%.webp}.png"; done
   zip -r ../masry-reactions.wastickers .
   ```

2. **Preview size.** `preview.png` here is 512x512, like your `cuppy` packs. `baba` and
   `limmy` use 96x96. Resize down if the store grid expects 96:

   ```bash
   magick preview.png -resize 96x96 preview.png
   ```

## Licence

Artwork and captions were made for this store. The `.json` files say `CC-BY-4.0`;
change that field to whatever you want to publish under.
