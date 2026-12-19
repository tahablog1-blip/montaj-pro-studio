# دليل البناء

## المتطلبات

- JDK 17 أو أحدث.
- Android SDK: منصة `compileSdk 37.1`. أدنى إصدار للتشغيل Android 8 (API 26)، والهدف API 36.
- Android Studio يدعم AGP 9.4، أو سطر الأوامر. Gradle 9.6.0 عبر `./gradlew`.
- اتصال بالإنترنت في أول بناء لتنزيل المكتبات.

كل الإصدارات في `gradle/libs.versions.toml`.

## الأوامر

```bash
./gradlew :core:test                 # اختبارات المحرك
./gradlew :app:assembleDebug         # APK تجريبي لكل نوع معالج
./gradlew lintDebug                  # الفحص الساكن
adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

مكتبة تشغيل نموذج التتبع كبيرة، فيُبنى ملف لكل نوع معالج: `arm64-v8a` (هواتف السنوات الأخيرة)، و`armeabi-v7a` (القديمة)، و`x86_64` (المحاكي). المكتبات مضغوطة داخل APK ليصغر التنزيل، فيأخذ التثبيت مساحة أكبر.

## البناء السحابي (GitHub Actions)

الملف `.github/workflows/android.yml` يعمل عند الدفع إلى `main` أو يدوياً. يبني التطبيق (وينشر APK الخاص بـ arm64)، ويتأكد أن الـ APK يرفض الاتصال غير المشفّر، ويشغل اختبارات القبول على محاكي API 34 بالعربية، ثم ينشر النتائج:

- ملف مرفق باسم `montaj-results` في صفحة التشغيل.
- فرع `ci-results` (يُستبدل كل مرة): الـ APK، السجلات، لقطات الشاشة، والفيديو المصدَّر.

مفتاح توقيع نسخة التجربة يُحفظ في ذاكرة GitHub Actions خارج Git ليبقى التوقيع ثابتاً. إن حُذفت الذاكرة (بعد سبعة أيام دون استعمال) تغيّر التوقيع ولزم حذف التطبيق قبل تثبيت النسخة الجديدة.

## نسخة الإصدار (Release)

التوقيع يُقرأ من `keystore.properties` (غير متتبَّع) أو من متغيرات البيئة. **لا تضف المفتاح أو كلمات المرور إلى Git.**

```bash
keytool -genkeypair -v -keystore montaj-release.jks -alias montaj -keyalg RSA -keysize 4096 -validity 10000
```

`keystore.properties`:

```properties
storeFile=montaj-release.jks
storePassword=...
keyAlias=montaj
keyPassword=...
```

أو المتغيرات: `MONTAJ_KEYSTORE`، `MONTAJ_KEYSTORE_PASSWORD`، `MONTAJ_KEY_ALIAS`، `MONTAJ_KEY_PASSWORD`.

```bash
./gradlew :app:assembleRelease      # APK
./gradlew :app:bundleRelease        # AAB لمتجر Google Play
```

احتفظ بنسخة احتياطية من المفتاح خارج الجهاز؛ فقدانه يمنع تحديث التطبيق إن كنت توقّع بنفسك.

## أدوات مساعدة

| الأداة | الغرض |
|---|---|
| `tools/gen_strings.py` | مصدر نصوص الواجهة؛ عدّله ثم شغّله |
| `tools/check_resources.py` | يتأكد أن كل نص مستعمل معرَّف |
| `tools/test-core.sh` | اختبار `core` دون Android SDK |
| `tools/check_generated.py` | بعد البناء: يتأكد أن Hilt ولّد كود كل صنف محقون |
| `tools/make_test_media.sh` | يولد وسائط الاختبار (يحتاج ffmpeg) |
| `tools/ci-acceptance.sh` | يشغل اختبارات المحاكي ويجمع الأدلة |
