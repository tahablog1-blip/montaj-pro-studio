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
| `feature-home` / `-import` / `-editor` / `-timeline` / `-text` / `-audio` / `-export` / `-settings` / `-football` / `-templates` / `-quran` | الشاشات |
| `core-ai`، `feature-effects` | محجوزة لمراحل لاحقة (وثيقة فقط) |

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
| `INTERNET` للمكتبة المجانية وتلاوات القرآن فقط، و`usesCleartextTraffic=false`، و`allowBackup=false` | لا اتصال قبل موافقة المستخدم، ولا رفع، ولا http |
| الشبكة بـ `HttpURLConnection` ومحلّل JSON في `core`، دون مكتبات جديدة | طلبات قراءة قليلة؛ لا حاجة إلى اعتماديات |
| تصغير الكود (R8) معطّل | إلى أن تمر النسخة المصغرة بالاختبارات |

## تدفق البيانات

```
Compose  →  ViewModel  →  TimelineEditor (خالص)  →  History
                │                                     │
                │                              Project (غير قابل للتغيير)
                │                                     │
                ├─ RenderPlanner → CompositionFactory → معاينة / تصدير
                └─ ProjectRepository (Room)  ← حفظ تلقائي
```

## المؤثرات والانتقالات والفلاتر

- كل مؤثر وانتقال برنامج GLSL ES 1.0 في `core/effects`: ‏`Shaders` و`MoreEffects` و`TransitionShaders`. قيمها من `ShaderUniforms`.
- الفلتر مجموعة قيم (`ColorGrade`) لبرنامج تلوين واحد.
- المعاينة والتصدير وصور القوائم المصغرة تستعمل المصادر نفسها (`core-rendering`).
- أسماء قيم `VisualEffect` و`TransitionKind` و`ColorFilter` تُحفظ في المشاريع: تُضاف ولا يُعاد تسميتها.
- الانتقالات نوعان. «الخافتة» تغيّر مقطعاً واحداً في كل لحظة وتمتد على جانبي القص. و«الدمج» (`kind.mixes`) تُرسم على بداية المقطع التالي فوق آخر إطار من السابق: `StageTimeline.held` يحدد الإطارات التي تُحفظ، و`MixEffect` يحفظ آخرها في الذاكرة العادية (لأن المشغّل يعيد بناء برامج OpenGL بين المقاطع)، و`StageTimeline.mix` يحدد التقدم. لا يُفك مقطعان معاً، لذلك تبقى الصورة السابقة ثابتة أثناء الانتقال.
- إضافة مؤثر: القيمة في `model/Effects.kt` مع الإعدادات التي يقرؤها فقط، وبرنامجه، واسمه في `LookLabels.kt` و`tools/gen_strings.py`، ثم `tools/shaders/run.sh`.

## المكتبة المجانية

- `core/library`: عناوين البحث، وقراءة إجابات Openverse وNASA، والتراخيص، وأسماء الملفات، ونص الحقوق (Kotlin خالص ومُختبر).
- `core-media/stock`: ‏`StockHttp` هو المكان الوحيد الذي يفتح اتصالاً (https فقط، والتحويلات تُتبع يدوياً). `StockDownloader` يحفظ في MediaStore ويحذف ما لم يكتمل. `CreditStore` يحفظ التراخيص في مساحة التطبيق.
- `feature-import`: ‏`StockViewModel` و`StockTab`. الملف المنزَّل يدخل المشروع كأي ملف من المعرض.
- `feature-export`: يعرض الحقوق المطلوبة لملفات المشروع.
- Freesound لا يصنّف أصواته، لذلك يطلب قسم المؤثرات المصدر `source=freesound` لا الفئة `sound_effect`.
- إضافة مصدر: قيمة في `StockProvider` وقارئ في `core/library` وفرع في `StockCatalog`. المصادر التي تحتاج مفتاحاً لا يُحفظ مفتاحها في Git.

## القوالب

- `core/templates`: ‏`TemplateCatalog` (24 قالباً بيانات خالصة) و`TemplateBuilder` الذي يبني المشروع بعمليات `TimelineEditor` نفسها، فلا يصنع القالب شيئاً لا يستطيع المحرر تعديله.
- `feature-templates`: المعرض وشاشة القالب. صور البطاقات والرسوم التجريبية يرسمها `TemplateScenes` بالكود، والنصوص بـ `TextRenderer` المستعمل في التصدير.
- `feature-editor`: ‏`ProjectPreview` يعرض مشروعاً متكرراً بمحرك المعاينة نفسه. يمرره `app` إلى شاشة القالب فلا تعتمد القوالب على وحدة المحرر.
- ملء الإطار: `Clip.fillFrame` ← `VideoSegment.fillFrame` ← قص `Presentation` لكل مقطع بنسبة الإطار بعد تدويره، قبل تحجيم التركيب.

## القرآن الكريم

- `core/quran`: النص (`QuranText`، من ملف Tanzil غير معدَّل)، أسماء السور، القراء، الأشكال والخطوط، تقسيم الآية الطويلة (`VersePages`)، و`QuranVideoBuilder` الذي يبني المشروع بعمليات `TimelineEditor` نفسها (Kotlin خالص ومُختبر).
- مقطع الآية نص عادي يحمل `Clip.verse`. `TimelineEditor.updateText` يرفض تغيير كلماته (`RejectReason.SCRIPTURE`)، ولوحة النص تعرضها للقراءة فقط وبخطوط المصحف.
- `core-media/quran`: ‏`RecitationStore`، ملف لكل آية في `filesDir/recitations/<القارئ>/<رقمها>.mp3`، لا يأخذ اسمه إلا كاملاً. مدة الملف تُحسب إطاراً إطاراً حتى لا يتراكم فرق بين الصوت والكلمات.
- `feature-quran`: شاشة القوالب، وشاشة التلاوات، و`RecitationDownloadWorker` (خدمة أمامية من نوع `dataSync`)، ورسم الخلفيات (`QuranArt`).

## رسوم كرة القدم

- `core/graphics` (‏Kotlin خالص): كل تصميم دالة ترسم **مشهداً** (أشكال ونصوص وصور) للحظة معينة بوحدات مستقلة عن الدقة (أقصر ضلع = 1000)، و`Motion` يطبق حركات الدخول والبقاء والخروج على أجزائه.
- `core-rendering`: ‏`GraphicRenderer` يرسم المشهد على Canvas برمجي، وهو نفسه للمعاينة والتصدير وصور الاستوديو المتحركة وصورة PNG، و`GraphicTrackOverlay` يضعه فوق الفيديو عبر Media3.
- المقطع على مسار `GRAPHIC` يحمل `GraphicSpec` (التصميم وما غُيّر فيه فقط)، والمشروع يحمل `MatchIdentity`.
- `feature-football`: شاشات الاستوديو وبيانات المباراة والملخص ومحرر الرسم. المفضلة و«تصاميمي» في DataStore، والصور تُنسخ إلى `files/graphics`.
- إضافة تصميم: دالة في ملف قوالب قسمه، واسمه في `Labels.kt` و`tools/gen_strings.py`، ثم `tools/graphics/run.sh` لمعاينته.
- معرّفات التصاميم وأسماء قيم `model` تُحفظ في المشاريع: تُضاف ولا يُعاد تسميتها.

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
`Clip { id, startUs, sourceInUs, sourceOutUs, media?, text?, textStyle?, volumePercent, fadeInUs, fadeOutUs, rotationDegrees, mirrored, fillFrame }`

الوسائط تُشار إليها بعناوين `content://` ولا تُنسخ. إذا حُذف الملف الأصلي ينبّه المحرر باسمه.
