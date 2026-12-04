# البنية

Clean Architecture مع MVVM. الواجهة تعتمد على النطاق (`core`)، والنطاق لا يعرف أندرويد.

## الوحدات

| الوحدة | المسؤولية |
|---|---|
| `app` | نقطة الدخول، التنقل، ربط Hilt |
| `core` | Kotlin خالص: النماذج، محرك الخط الزمني، التراجع، خطة العرض، حسابات التصدير، SRT، ترميز المشروع، واجهات المستودعات وحالات الاستخدام |
| `core-ui` | نظام التصميم، الأيقونات، الخطوط، كل نصوص الواجهة |
| `core-media` | فحص الملفات، مكتبة الجهاز، الصور المصغرة، الحفظ في المعرض |
| `core-rendering` | بناء تركيب Media3، رسم النص، محرك التصدير |
| `core-audio` | مغلف مستوى الصوت والتلاشي، استخراج الموجات |
| `core-data` | Room وDataStore |
| `feature-home` / `-import` / `-editor` / `-timeline` / `-text` / `-audio` / `-export` / `-settings` | الشاشات |
| `feature-effects` | لوحة المؤثرات والفلاتر والألوان والحركة والانتقالات |
| `core-ai`، `feature-templates` | محجوزة لمراحل لاحقة (وثيقة فقط) |

## قرارات التصميم

| القرار | السبب |
|---|---|
| المعاينة (`CompositionPlayer`) والتصدير (`Transformer`) يُبنيان من `RenderPlan` واحد عبر `CompositionFactory` | ما تراه هو ما يُصدَّر |
| كل زمن عدد صحيح `Long` بالميكروثانية | لا انحراف من الأعداد العشرية |
| المسار الرئيسي «مغناطيسي» بلا فجوات؛ المسارات الأخرى حرة ولا تتداخل مقاطعها | سلوك متوقع وبسيط على الهاتف |
| محرك التحرير دوال خالصة تُرجع مشروعاً جديداً | تراجع وإعادة موثوقان وقابلان للاختبار |
| النص يُرسم بـ `StaticLayout` في صورة تُركَّب فوق الفيديو | تشكيل عربي واتجاه صحيحان من أندرويد نفسه |
| بلا FFmpeg | مشروع FFmpegKit توقف، وبناء FFmpeg يحمل التزامات LGPL/GPL؛ Media3 تكفي للمرحلة الأولى |
| فيديو HDR يُحوَّل إلى SDR | توافق التصدير والمشاركة |
| معدل الإطارات المختار حد أقصى | Media3 تخفض الإطارات ولا تولّد إطارات جديدة |
| التصدير في `WorkManager` بخدمة أمامية، تصدير واحد في كل مرة | يستمر عند مغادرة الشاشة |
| تغيير الأبعاد من شاشة التصدير لا يعدل المشروع | تصدير نسخ لمنصات مختلفة بأمان |
| المعاينة تُحرَّر عند مغادرة المحرر | إفساح مفككات الفيديو للتصدير |
| `values-ar` نسخة من `values` | حتى لا يرى من لغته الثانية الإنجليزية واجهة إنجليزية |
| أيقونات الخط الزمني والتشغيل من اليسار لليمين دائماً | عُرف برامج المونتاج ومشغلات الوسائط |
| `INTERNET` محذوف من المانيفست، و`allowBackup=false` | الخصوصية |
| تصغير الكود (R8) معطّل | إلى أن تمر النسخة المصغرة بالاختبارات |

## المؤثرات والحركة

ترتيب المعالجة لكل إطار، في المعاينة والتصدير معاً:

```
MaxFrameRate → Presentation → الألوان → المؤثرات (بترتيب التعداد) → الحركة → الانتقال → النص
```

- ملفات التظليل (GLSL) وقيمها في `core/effects`، وحسابات الحركة في `core/motion`، وتوقيتها على الفيلم كله في `core/render/StageTimeline`.
- `core-rendering/LookEffects` يشغّلها في Media3، ولا يضيف إلا ما يستعمله المشروع.
- `ShaderThumbnailer` يرسم صور معاينة اللوحة بالملفات نفسها.
- أسماء عناصر التعداد تُحفظ في المشاريع: تُضاف عناصر ولا يُعاد تسمية القديمة.
- `tools/shaders/run.sh` يرسم المؤثرات على الحاسب للمراجعة دون Android.

## تدفق البيانات

```
Compose  →  ViewModel  →  TimelineEditor (خالص)  →  History
                │                                     │
                │                              Project (غير قابل للتغيير)
                │                                     │
                ├─ RenderPlanner → CompositionFactory → معاينة / تصدير
                └─ ProjectRepository (Room)  ← حفظ تلقائي
```

## قاعدة البيانات (الإصدار 1)

المشروع يُخزَّن وثيقة JSON ذات إصدار (`schemaVersion`)، مع أعمدة ملخصة للشاشة الرئيسية.

**`projects`**

| العمود | النوع |
|---|---|
| `id` (مفتاح) | TEXT |
| `name` | TEXT |
| `createdAtMs`, `updatedAtMs`, `durationUs` | INTEGER |
| `coverUri` | TEXT? |
| `coverIsImage`, `schemaVersion` | INTEGER |
| `document` | TEXT (JSON) |

**`project_backups`**: `backupId` (مفتاح تلقائي)، `projectId` (مفتاح أجنبي مع حذف متسلسل)، `savedAtMs`، `document`. تُحفظ آخر 10 نسخ لكل مشروع.

مخططات Room تُصدَّر إلى `core-data/schemas/` عند البناء ويجب حفظها في المستودع. أي تغيير لاحق في الجداول يحتاج Migration واختباراً له.

الإعدادات في DataStore (`settings`).

## بنية وثيقة المشروع

`Project { id, name, aspect, tracks[], createdAtMs, updatedAtMs }`
`Track { id, type: VIDEO|TEXT|MUSIC|SFX|VOICE, muted, locked, clips[] }`
`Clip { id, startUs, sourceInUs, sourceOutUs, media?, text?, textStyle?, volumePercent, fadeInUs, fadeOutUs, rotationDegrees, mirrored, effects[], color, motion, transition }`

`schemaVersion` الحالي 2. وثائق الإصدار 1 تُقرأ بقيم افتراضية للحقول الجديدة. جداول Room لم تتغير.

الوسائط تُشار إليها بعناوين `content://` ولا تُنسخ. إذا حُذف الملف الأصلي ينبّه المحرر باسمه.
