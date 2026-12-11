# بناء VELRO STUDIO

## عبر GitHub Actions (الطريقة الأساسية)
- يعمل `.github/workflows/build.yml` تلقائياً مع كل push إلى `main` أو أي فرع `claude/**` (ما عدا تغييرات `docs/` و`reference/` وملفات `.md`)، ويمكن تشغيله يدوياً: Actions › VELRO build and tests › Run workflow.
- **مهمتان:**
  1. `Rust tests`: يشغّل `cargo test --workspace` ويرفع السجل `rust-test-logs`.
  2. `Android`: يشغّل اختبارات Kotlin، ثم يبني APK للمعمارية arm64 ويفحص محاذاة 16KB والتوقيع.
- **الناتج:** artifact باسم `velro-apk`. نزّله من صفحة التشغيل.

## التوقيع
- الـ APK موقّع بمفتاح **debug ثابت**: `android/velro-debug.keystore`، وكلمات السر القياسية `android`.
- الهدف: كل نسخة جديدة تُثبَّت فوق السابقة بدون حذف. هذا للاختبار فقط ولا يصلح للنشر في المتجر.
- **مهم:** النسخ القديمة المبنية من ملف ZIP موقّعة بمفاتيح عشوائية، فاحذفها مرة واحدة قبل تثبيت أول نسخة جديدة. هذا يمسح بياناتها، فصدّر مشاريعك أولاً.
- مفتاح Release يُضاف لاحقاً فقط إذا قدّمته أنت، عبر GitHub Secrets (`TOONCRAFT_KEYSTORE`، …)، ولا يُكتب في المستودع.

## محلياً
| الأداة | الإصدار |
|---|---|
| JDK | 17 |
| Android SDK | API 36 |
| NDK | 29.0.14206865 |
| Rust | ≥ 1.95 (CI: 1.99) مع الهدف `aarch64-linux-android` |
| cargo-ndk | 4 |

```bash
cargo test -p tooncraft-core --lib          # اختبارات المحرك
cd android
./gradlew :app:testDebugUnitTest -Ptooncraft.abis=x86_64 -Ptooncraft.buildNumber=1000
./gradlew :app:assembleRelease  -Ptooncraft.abis=arm64-v8a -Ptooncraft.buildNumber=1000
```

`-Ptooncraft.buildNumber` مطلوب خارج نسخة Git كاملة. انظر الشرح في `android/app/build.gradle.kts`.
