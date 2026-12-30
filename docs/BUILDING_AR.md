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

## خريطة الكود (للتطوير)
كل كود ڤيلرو الجديد في `android/app/src/main/java/io/github/artcraftandroid/tooncraft/velro/`. محرك ToonCraft الأصلي في `crates/` لم يُستبدل؛ أُضيفت إليه ملفات فقط.

| المسار | الوظيفة |
|---|---|
| `crates/core/src/agent_api.rs` | واجهة أدومي داخل المحرك: الحالة، ضربة بإحداثيات اللوحة، الطبقات، حجم الفرشاة، فيزياء العظام |
| `crates/engine/src/bones/spring.rs` | محاكاة النوابض (شعر وملابس) وخبزها مفاتيح دوران |
| `crates/core/src/editor/spring_bones.rs` | ربط النوابض بالمحرر مع خطوة تراجع واحدة |
| `velro/draw/` | خطة الرسم بصيغة أسطر (PlanText)، تشكيل الضربات، المخطِّط على خطوات |
| `velro/draw/art/` | **مكتبة الرسم بدون مزود:** `Composer` يفهم الطلب ويرتب المشهد، `Backgrounds` الخلفيات الـ15 والطقس، `Characters` الشخصيات، `Props` العناصر، `Pen` القلم مع الحجب، `FillResolver` فحص التلوين قبل تنفيذه، `ArtKnowledge` قاعدة المعرفة الفنية. معاينات الاختبار تُكتب في `android/app/build/art-previews/` |
| `velro/tools/OfflineCommands.kt` | أوامر الاستوديو المفهومة بدون مزود (تراجع، لون، حجم، أداة، طبقات، تشغيل، حفظ) |
| `velro/DrawingBridge.kt` | تنفيذ الخطة داخل المحرك (طبقة خطوط + طبقة ألوان) |
| `velro/StudioCommands.kt` و`AdomiTools.kt` و`tools/ToolCommands.kt` | طبقة الأوامر: تحقق، تأكيد للحساس، تسجيل، تراجع |
| `velro/AdomiEngine.kt` و`AdomiClient.kt` | المحادثة والرسم كمهام مستمرة عبر الأقسام |
| `velro/ai/` | تنظيف عنوان المزود، جلب النماذج، فحص القدرات، تشفير المفاتيح |
| `velro/device/` | أدوات الهاتف (اتصال، رسائل، منبه، سطوع…)، التحكم بالشاشة، النطق، الصلاحيات، النافذة العائمة (`FloatingAdomi`)، Shizuku (`ShizukuBridge`) |
| `velro/remote/TelegramBridge.kt` | التحكم عن بعد عبر تيليغرام (اقتران برمز، أوامر الاستوديو فقط) |
| `velro/production/` | الشخصيات والمشاهد والحلقات، بنك الحركات، مزامنة الفم، النوابض، التصدير |
| `velro/ErrorCenter.kt` و`TaskCenter.kt` | مركز الأخطاء وسجل المهام |
| `velro/home/` و`VelroNav.kt` و`VelroTheme.kt` | الهوية والتنقل والحركات |

الاختبارات: `crates/**/tests.rs` للمحرك، و`android/app/src/test/.../velro/` لكوتلن.

### إضافات 2026-12-12
- `velro/draw/art/KnowledgeBase.kt` و`assets/knowledge/art_kb.json`: قاعدة المعرفة من الكتب (بحث TF-IDF بلا إنترنت).
- `velro/draw/art/DrawOptions.kt`: خيارات بطاقة الرسم (الأسلوب، والاتجاه، والطريقة، والتحريك، والمقاس) وتطبيقها على المشهد.
- `velro/DrawCardView.kt`: واجهة البطاقة في المحادثة.
- `Composer.composeLayered`: فصل الشخصيات عن الخلفية للتحريك. `DrawingBridge.runAnimated`: التحريك إطاراً بإطار.
- `AdomiEngine.editProject`: فتح مشروع محفوظ للتعديل مع نسخة احتياطية.
- `crates/core/src/editor.rs` (`duplicate_drawing_held`) و`editor/transform.rs` (`move_drawing_layer`) و`agent_api.rs`: دوال المحرك الجديدة.
- `VelroTheme.kt`: اتجاه «شفق بنفسجي» الافتراضي.
- مجلد المعرض: `crates/core/src/export_api.rs` (`GALLERY_FOLDER`).
