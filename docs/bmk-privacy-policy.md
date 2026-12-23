# BM Keyboard Privacy Policy

**Effective date:** December 23, 2026
**App:** BM Keyboard (`com.bmcodz.keyboard`) for Android
**Developer:** Basem Mohamed (bmcodz)

---

## 1. Who we are

BM Keyboard is an Android keyboard made by Basem Mohamed, an independent developer. This policy explains what the app does with your information, both on your phone and on the small server the app uses for accounts and cloud backup.

## 2. The short version

- The keyboard works without an account. Everything it learns stays on your phone.
- **What you type is never sent anywhere.**
- If you create an account and turn on cloud backup, your settings, words, clipboard history, add-on list and files are copied to a server so you can get them back on another phone.
- There are no ads, no analytics and no tracking. The only company involved in the backup is Cloudflare, which hosts the server and the storage.

## 3. What stays on your phone

The app keeps this on your device only:

1. **Your settings** — every preference in the app, and how the keyboard looks (theme, glass and blur effects, per-key appearance).
2. **Your personal dictionary** — words the keyboard learns from what you type, and how often you use each one. This is how suggestions improve. It is learned on the phone and never leaves it unless you turn on cloud backup.
3. **Your ignored words** — words you told the keyboard not to suggest.
4. **Your clipboard history** — text you copy while the keyboard is in use, so you can paste it again later. You can clear it at any time from the clipboard page in Settings.
5. **Add-ons and files** — sticker packs, themes, fonts, key images, imported dictionaries and sound packs you install or import.
6. **Your account details on the phone** — the email you signed in with and the sign-in token, so the app does not ask you again.

The keyboard does not send your keystrokes, what you type, your messages, your contacts, your photos or your location anywhere. Learning and predictions happen on the device.

## 4. What is sent to the server, and when

Cloud backup is **off until you turn it on**. When it is on, the app sends the following to its server so that a lost or new phone can get your setup back:

| What | Why |
| --- | --- |
| Account email, password, display name, chosen avatar | To create and sign in to your account |
| All app settings | To restore your setup |
| Appearance settings (theme, glass, blur, per-key look) | To restore how the keyboard looks |
| Clipboard history entries (the text you copied) | To restore your clipboard history |
| Personal dictionary words with their counts | To restore what the keyboard has learned |
| Ignored words | To restore your dictionary exceptions |
| The list of add-ons you have installed | To restore your add-on list |
| Your files: stickers, key images, key fonts, imported dictionaries, theme and sound packs | To restore your packs and stickers |

The app compares what it has with what the server already holds before uploading, so it only sends what is new or changed.

You can also restore a copy with an **8-character recovery code** instead of an account. Anyone who has that code can read that copy, so keep it private.

## 5. Your password

- Your password is sent over HTTPS and is stored on the server as a **salted hash** (PBKDF2-HMAC-SHA256, 100,000 rounds, with a random 16-byte salt). Sign-in is checked against that hash.
- Separately, the server keeps a **sealed copy of your password** — encrypted with AES-GCM under a key held only on the server — so that the developer can read it back if you ask for help getting into your account.

This second part is unusual, and you should know it plainly: **your password is recoverable by the developer.** Do not reuse a password here that you use for your email, your bank or anything else important. A password manager and a password unique to this app is the safe way to use it.

## 6. The copy on the server is not end-to-end encrypted

The copy is protected in transit by HTTPS and at rest by Cloudflare's storage. It is **not** encrypted with a key that only you hold, so the developer can open it if you ask for support or if the law requires it. The same is true for anyone who has your account password or your recovery code.

Please do not use cloud backup for anything you would not want read.

## 7. Other companies involved

1. **Cloudflare** — hosts the server (Cloudflare Workers) and stores the copies (Cloudflare KV). Nothing else.
2. **GitHub** — serves the public add-on store and the app's update notice file. These are ordinary file downloads; no information about you is sent with them.
3. **Translation, if you turn it on** — the app can translate text through a translation service whose address you enter yourself. The text you choose to translate is sent to that address, and that service's own privacy policy applies.
4. **Voice typing** — voice input uses the speech recognition service installed on your phone (usually Google's). Depending on your phone and its settings, that service may process your audio off the device. The app itself does not store your recordings.

There are no advertising networks, no analytics services, no crash-reporting services and no tracking SDKs in the app.

## 8. Permissions the app asks for

| Permission | Why |
| --- | --- |
| Vibration | Haptic feedback when you type |
| Internet | Account, cloud backup, the add-on store and optional translation |
| Network state | Checks whether you are online before trying to upload |
| Microphone | Voice typing, only while you hold the microphone key |
| Notifications | Tells you when a backup finishes or an update is ready |
| Run at startup | Keeps the periodic update check scheduled |
| Reorder tasks | Brings Settings back to the front after you switch the keyboard on |
| All files access | Reads WhatsApp's sticker folder directly when you import or share sticker packs. Without it, the app asks you to pick the folder instead |

## 9. What we never do

1. We do not sell your data.
2. We do not share it with advertisers, data brokers or anyone else, except the services named in section 7.
3. We do not read what you type.
4. We do not collect your contacts, messages, call history, photos or location. A photo you pick for your avatar is saved on your phone only; the server receives only the name of the avatar you chose, never the picture.

## 10. Keeping and deleting your data

In the app, under **Settings → Account**:

1. **Sign out** — stops cloud backup on this phone. The copy on the server stays.
2. **Delete My Cloud Copy** — removes the copy from the server. Nothing is uploaded again until you turn cloud backup back on.
3. **Delete Account** — deletes your account and the copy of your data on the server. The keyboard on this phone keeps working as it is.

Uninstalling the app removes everything it stored on your phone.

For anything else — a copy you cannot reach, a request to confirm your data is gone, or a question about this policy — write to **bmbzns@gmail.com** and we will answer within 30 days.

## 11. Children

BM Keyboard is not directed at children under 13, and accounts are not offered to them. If you believe a child has created an account, write to the address above and it will be deleted.

## 12. Changes to this policy

If this policy changes, the new version will be published at this address with a new effective date. If a change is significant, the app will say so.

## 13. Contact

Basem Mohamed
Email: **bmbzns@gmail.com**

---

<div dir="rtl" lang="ar">

# سياسة الخصوصية — BM Keyboard

**تاريخ السريان:** 23 ديسمبر 2026
**التطبيق:** BM Keyboard (`com.bmcodz.keyboard`) لأندرويد
**المطوّر:** باسم محمد (bmcodz)

## 1. من نحن

BM Keyboard كيبورد أندرويد من تطوير باسم محمد، مطوّر مستقل. توضّح هذه السياسة ما يفعله التطبيق ببياناتك، على هاتفك وعلى السيرفر الصغير الذي يستخدمه التطبيق للحساب والنسخ الاحتياطي السحابي.

## 2. باختصار

- الكيبورد يعمل بدون حساب، وكل ما يتعلمه يبقى على هاتفك.
- **الذي تكتبه لا يُرسل إلى أي مكان.**
- إذا أنشأت حساباً وشغّلت النسخ الاحتياطي السحابي، تُنسخ إعداداتك وكلماتك وسجل الحافظة وقائمة الإضافات وملفاتك إلى سيرفر، حتى تستعيدها على هاتف آخر.
- لا إعلانات، ولا تحليلات، ولا تتبّع. الشركة الوحيدة المشاركة في النسخ الاحتياطي هي Cloudflare، وهي التي تستضيف السيرفر والتخزين.

## 3. ما يبقى على هاتفك

يحتفظ التطبيق بهذا على جهازك فقط:

1. **إعداداتك** — كل تفضيلات التطبيق، وشكل الكيبورد (الثيم، تأثيرات الزجاج والضبابية، شكل كل مفتاح).
2. **قاموسك الشخصي** — الكلمات التي يتعلمها الكيبورد من كتابتك، وعدد مرات استخدامك لكل كلمة. هذا هو مصدر تحسّن الاقتراحات، ويتعلّمه على الهاتف ولا يغادره إلا إذا شغّلت النسخ الاحتياطي.
3. **الكلمات المستثناة** — الكلمات التي طلبت من الكيبورد ألا يقترحها.
4. **سجل الحافظة** — النص الذي تنسخه أثناء استخدام الكيبورد، حتى تلصقه مرة أخرى لاحقاً. يمكنك مسحه في أي وقت من صفحة الحافظة في الإعدادات.
5. **الإضافات والملفات** — حزم الستيكر والثيمات والخطوط وصور المفاتيح والقواميس المستوردة وحزم الأصوات التي تثبّتها أو تستوردها.
6. **بيانات حسابك على الهاتف** — البريد الذي سجّلت به ورمز الدخول، حتى لا يطلبها التطبيق منك كل مرة.

الكيبورد لا يرسل ضغطات المفاتيح، ولا ما تكتبه، ولا رسائلك، ولا جهات اتصالك، ولا صورك، ولا موقعك إلى أي مكان. التعلّم والاقتراحات تحدث على الجهاز.

## 4. ما يُرسل إلى السيرفر ومتى

النسخ الاحتياطي السحابي **متوقف حتى تشغّله أنت**. وعند تشغيله يرسل التطبيق ما يلي إلى سيرفره، حتى تستعيد إعدادك على هاتف جديد أو بعد فقدان هاتفك:

| ما يُرسل | لماذا |
| --- | --- |
| بريد الحساب وكلمة المرور والاسم المختار والصورة الرمزية المختارة | لإنشاء حسابك والدخول إليه |
| كل إعدادات التطبيق | لاستعادة إعدادك |
| إعدادات الشكل (الثيم، الزجاج، الضبابية، شكل كل مفتاح) | لاستعادة شكل الكيبورد |
| مدخلات سجل الحافظة (النص الذي نسخته) | لاستعادة سجل الحافظة |
| كلمات القاموس الشخصي مع عدد مرات استخدامها | لاستعادة ما تعلّمه الكيبورد |
| الكلمات المستثناة | لاستعادة استثناءات قاموسك |
| قائمة الإضافات المثبّتة | لاستعادة قائمة إضافاتك |
| ملفاتك: الستيكر وصور المفاتيح والخطوط والقواميس المستوردة وحزم الثيمات والأصوات | لاستعادة حزمك وستيكرك |

يقارن التطبيق ما لديه بما على السيرفر قبل الرفع، فلا يرسل إلا الجديد أو المتغيّر.

ويمكنك أيضاً استعادة النسخة بـ **كود استعادة من 8 أحرف** بدل الحساب. أي شخص يملك هذا الكود يستطيع قراءة تلك النسخة، فاحتفظ به بعيداً عن الآخرين.

## 5. كلمة المرور

- تُرسل كلمة المرور عبر اتصال مشفّر (HTTPS)، وتُخزَّن على السيرفر كـ **بصمة مملّحة** (PBKDF2-HMAC-SHA256 بعدد 100,000 دورة، مع ملح عشوائي بطول 16 بايت). تسجيل الدخول يُطابق مع هذه البصمة.
- وبشكل منفصل، يحتفظ السيرفر **بنسخة مختومة من كلمة المرور**، مشفّرة بـ AES-GCM بمفتاح موجود على السيرفر وحده، حتى يستطيع المطوّر قراءتها إذا طلبت مساعدة في الدخول إلى حسابك.

هذا الجزء الثاني غير معتاد، ويجب أن تعرفه بوضوح: **كلمة مرورك يمكن للمطوّر استعادتها.** لا تستخدم هنا كلمة مرور تستخدمها في بريدك أو بنكك أو أي شيء مهم آخر. الأسلم كلمة مرور خاصة بهذا التطبيق وحدها، محفوظة في مدير كلمات مرور.

## 6. النسخة على السيرفر ليست مشفّرة من طرف إلى طرف

النسخة محمية أثناء النقل بـ HTTPS، وفي التخزين بتشفير Cloudflare. لكنها **ليست** مشفّرة بمفتاح تملكه أنت وحدك، لذلك يستطيع المطوّر فتحها إذا طلبت دعماً أو إذا ألزمه القانون. والشيء نفسه ينطبق على أي شخص يملك كلمة مرور حسابك أو كود الاستعادة.

من فضلك لا تستخدم النسخ الاحتياطي لأي شيء لا تقبل أن يُقرأ.

## 7. الشركات الأخرى المشاركة

1. **Cloudflare** — تستضيف السيرفر (Cloudflare Workers) وتخزّن النسخ (Cloudflare KV). لا شيء غير ذلك.
2. **GitHub** — يقدّم متجر الإضافات العام وملف إشعار التحديث. هذه تنزيلات ملفات عادية، ولا تُرسل معها أي معلومات عنك.
3. **الترجمة، إذا شغّلتها** — يستطيع التطبيق ترجمة النص عبر خدمة ترجمة تكتب عنوانها بنفسك. النص الذي تختار ترجمته يُرسل إلى ذلك العنوان، وتنطبق عليه سياسة خصوصية تلك الخدمة.
4. **الكتابة بالصوت** — الإدخال الصوتي يستخدم خدمة التعرّف على الكلام المثبّتة على هاتفك (غالباً خدمة جوجل). وبحسب هاتفك وإعداداته، قد تعالج تلك الخدمة الصوت خارج الجهاز. التطبيق نفسه لا يحفظ تسجيلاتك.

لا توجد شبكات إعلانية، ولا خدمات تحليلات، ولا خدمات تقارير أعطال، ولا أي أدوات تتبّع داخل التطبيق.

## 8. الأذونات التي يطلبها التطبيق

| الإذن | السبب |
| --- | --- |
| الاهتزاز | رد فعل لمسي عند الكتابة |
| الإنترنت | الحساب والنسخ الاحتياطي ومتجر الإضافات والترجمة الاختيارية |
| حالة الشبكة | التأكد من وجود اتصال قبل محاولة الرفع |
| الميكروفون | الكتابة بالصوت، فقط أثناء ضغطك على مفتاح الميكروفون |
| الإشعارات | إخبارك عند انتهاء النسخ الاحتياطي أو توفّر تحديث |
| العمل عند بدء التشغيل | الحفاظ على موعد فحص التحديثات |
| إعادة ترتيب المهام | إرجاعك إلى الإعدادات بعد تفعيل الكيبورد |
| الوصول لكل الملفات | قراءة مجلد ستيكر واتساب مباشرة عند استيراد أو مشاركة حزم الستيكر. وبدونه يطلب منك التطبيق اختيار المجلد بنفسك |

## 9. ما لا نفعله أبداً

1. لا نبيع بياناتك.
2. لا نشاركها مع معلنين أو وسطاء بيانات أو أي جهة أخرى، إلا الخدمات المذكورة في القسم 7.
3. لا نقرأ ما تكتبه.
4. لا نجمع جهات اتصالك أو رسائلك أو سجل مكالماتك أو صورك أو موقعك. الصورة التي تختارها كصورة رمزية تُحفظ على هاتفك فقط، ولا يصل إلى السيرفر إلا اسم الصورة الرمزية التي اخترتها، لا الصورة نفسها.

## 10. الاحتفاظ ببياناتك وحذفها

داخل التطبيق، في **الإعدادات ← الحساب**:

1. **تسجيل الخروج** — يوقف النسخ الاحتياطي على هذا الهاتف، وتبقى النسخة على السيرفر.
2. **حذف نسختي السحابية** — يزيل النسخة من السيرفر، ولا يُرفع شيء مرة أخرى حتى تعيد تشغيل النسخ الاحتياطي.
3. **حذف الحساب** — يحذف حسابك ونسخة بياناتك على السيرفر. ويستمر الكيبورد على هذا الهاتف كما هو.

إزالة التطبيق من الهاتف تحذف كل ما خزّنه على جهازك.

ولأي شيء آخر — نسخة لا تستطيع الوصول إليها، أو طلب تأكيد أن بياناتك حُذفت، أو سؤال عن هذه السياسة — اكتب إلى **bmbzns@gmail.com** وسنجيب خلال 30 يوماً.

## 11. الأطفال

BM Keyboard غير موجّه للأطفال تحت 13 عاماً، ولا تُقدَّم لهم حسابات. وإذا كنت تعتقد أن طفلاً أنشأ حساباً، اكتب إلى العنوان أعلاه وسيُحذف.

## 12. تغييرات هذه السياسة

إذا تغيّرت هذه السياسة، تُنشر النسخة الجديدة على هذا العنوان بتاريخ سريان جديد. وإذا كان التغيير جوهرياً، سيخبرك التطبيق بذلك.

## 13. التواصل

باسم محمد
البريد: **bmbzns@gmail.com**

</div>
