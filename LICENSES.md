# المكتبات والأصول وتراخيصها

## داخل التطبيق

| المكوّن | الإصدار | الترخيص |
|---|---|---|
| Kotlin | 2.3.21 | Apache 2.0 |
| kotlinx.coroutines | 1.10.2 | Apache 2.0 |
| Jetpack Compose (BOM) وMaterial 3 | 2026.12.00 | Apache 2.0 |
| AndroidX Activity | 1.13.0 | Apache 2.0 |
| AndroidX AppCompat | 1.8.0 | Apache 2.0 |
| AndroidX CameraX (camera2, lifecycle, video, view) | 1.4.2 | Apache 2.0 |
| AndroidX Core | 1.19.1 | Apache 2.0 |
| AndroidX Lifecycle | 2.11.1 | Apache 2.0 |
| AndroidX Navigation | 2.10.2 | Apache 2.0 |
| AndroidX Room | 2.8.5 | Apache 2.0 |
| AndroidX DataStore | 1.3.0 | Apache 2.0 |
| AndroidX WorkManager | 2.12.0 | Apache 2.0 |
| AndroidX Hilt | 1.4.0 | Apache 2.0 |
| Dagger Hilt | 2.60.1 | Apache 2.0 |
| AndroidX Media3 (common, exoplayer, effect, transformer, ui-compose) | 1.11.1 | Apache 2.0 |
| ONNX Runtime (Android) | 1.32.0 | MIT |

## نموذج كشف اللاعبين

`core-ai/src/main/assets/models/yolox_tiny.onnx`: نموذج [YOLOX](https://github.com/Megvii-BaseDetection/YOLOX) ‏(Megvii) بحجم Tiny، من الإصدار `0.1.1rc0` دون تعديل، برخصة Apache 2.0. درّبه أصحابه على مجموعة صور COCO. حجمه 20,219,662 بايت وبصمته:
`sha256: 427cc366d34e27ff7a03e2899b5e3671425c262ea2291f88bb942bc1cc70b0f7`
يعمل على الجهاز، ولا يُقرأ منه إلا صنف «شخص». طريقة التتبع (على نهج ByteTrack) مكتوبة لهذا المشروع.

## أدوات البناء والاختبار (لا تُوزَّع مع التطبيق)

| المكوّن | الإصدار | الترخيص |
|---|---|---|
| Android Gradle Plugin | 9.4.1 | Apache 2.0 |
| Gradle Wrapper | 9.6.0 | Apache 2.0 |
| KSP | 2.3.13 | Apache 2.0 |
| JUnit 4 | 4.13.2 | EPL 1.0 |
| AndroidX Test | 1.7.0 / 1.3.0 | Apache 2.0 |

## الخطوط

Cairo (خط الواجهة)، وTajawal وAmiri وReem Kufi وLalezar (للنص على الفيديو): ‏SIL Open Font License 1.1. نصوص الرخص في `core-ui/src/main/assets/licenses/` وتظهر داخل التطبيق.

47 عائلة عربية أخرى من [google/fonts](https://github.com/google/fonts) عند الالتزام `968634d4d33dfa242e85beec3f738fbe5db237c4`، كلها برخصة OFL 1.1، منسوخة دون تعديل بواسطة `tools/import_fonts.py`. رخصة كل عائلة في `core-ui/src/main/assets/fontlicenses/`، وحقوقها مجمَّعة مع نص الرخصة في `licenses/OFL-more-fonts.txt`. أسماؤها في `core-ui/src/main/kotlin/com/montajpro/ui/BundledFonts.kt`.

## القرآن الكريم

- **النص:** [Tanzil Uthmani 1.1](https://tanzil.net)، حقوق مشروع Tanzil 2007-2024، برخصة Creative Commons Attribution 3.0. منسوخ دون أي تغيير في `core/src/main/resources/quran/quran-uthmani.xml` مع إشعار الحقوق كاملاً. شرطه: ذكر المصدر ورابطه، وعدم تغيير النص. يظهر ذلك في شاشة قوالب القرآن وفي «التراخيص».
- **الخطوط:** Amiri Quran وAmiri وScheherazade New وNoto Naskh Arabic وLateef وHarmattan، برخصة OFL 1.1.
- **التلاوات (لا تُوزَّع مع التطبيق):** تُنزَّل بطلب المستخدم من خادم Islamic Network ‏(`cdn.islamic.network`، انظر [alquran.cloud/cdn](https://alquran.cloud/cdn)). حقوق كل تلاوة لقارئها أو ناشرها، ولا يمنح التطبيق ترخيصاً تجارياً لها. على الناشر مراجعة [شروط الخدمة](https://alquran.cloud/terms-and-conditions) قبل النشر في المتجر.
- **خلفيات القوالب:** مرسومة بكود المشروع.

## المؤثرات والانتقالات والفلاتر

برامج الرسم (GLSL) وإعدادات الألوان مكتوبة لهذا المشروع، وليست منسوخة من مكتبات خارجية.

## الأصول

- الأيقونات: مرسومة خصيصاً للمشروع.
- الشعار: قدّمه صاحب المشروع.
- وسائط الاختبار: مولَّدة بالكود (ألوان ونغمات)، ولا تُوزَّع مع التطبيق. إلا `montaj_walk.mp4` (أربع ثوانٍ لأشخاص يمشون) فهو مقتطع من `samples/data/vtest.avi` في مستودع [OpenCV](https://github.com/opencv/opencv) ‏(Apache 2.0)، لاختبار التتبع فقط. ومنه `montaj_walk_photo.jpg`، وهو أول إطار منه صورةً ثابتة.
- لا موسيقى ولا قوالب ولا ملفات LUT مرفقة.

## محتوى المكتبة المجانية (لا يُوزَّع مع التطبيق)

الملفات تُنزَّل بطلب المستخدم من أصحابها، ولكل ملف ترخيصه الذي يحفظه التطبيق ويعرضه:

- [Openverse](https://openverse.org): أعمال برخص Creative Commons أو ملكية عامة. التطبيق لا يعرض ما يمنع التعديل (ND)، ويخفي افتراضياً ما يمنع الاستخدام التجاري (NC). بيانات Openverse تُجمع آلياً؛ تحقق من الترخيص في صفحة المصدر.
- [NASA](https://www.nasa.gov/nasa-brand-center/images-and-media/): تُذكر NASA مصدراً، ولا يُستعمل شعارها ولا يُوحى برعايتها، وبعض الأعمال يملكها غيرها، والأشخاص الظاهرون قد يلزم إذنهم للإعلانات.

## أصوات المدرجات

`feature-editor/src/main/assets/crowd/` (53 ملف MP3): أصوات جمهور ملعب صنعها صاحب المشروع بالذكاء الاصطناعي في [ElevenLabs](https://elevenlabs.io) بنموذج المؤثرات الصوتية، من حسابه المدفوع، لهذا التطبيق. ليست تسجيلات لجمهور حقيقي، ولا فيها أناشيد أندية أو أغانٍ محفوظة الحقوق. حق استخدامها تحدده شروط ElevenLabs لخطة صاحب الحساب.

## نموذج قص الشخص

`core-rendering/src/main/assets/models/u2netp.onnx` (4,574,861 بايت، sha256 `309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8`): نموذج U²-Net الصغير (u2netp) بصيغة ONNX من إصدارات مشروع [rembg](https://github.com/danielgatis/rembg/releases)، والنموذج الأصلي من [U-2-Net](https://github.com/xuebinqin/U-2-Net)، برخصة Apache 2.0. منسوخ دون تعديل.

## ملاحظة عن الترميزات

H.264 وH.265 وAAC تُستخدم عبر مرمّزات الجهاز التي يوفرها النظام؛ التطبيق لا يوزع أي مرمّز.
