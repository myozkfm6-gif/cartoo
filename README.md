# VELRO STUDIO / استوديو ڤيلرو

استوديو إنتاج كرتوني على Android. أساسه محرك **ToonCraft** (Rust + Kotlin/Jetpack Compose)، ومعه مساعد الذكاء الاصطناعي **أدومي** المنقول من Mosaic Studio.

> الحالة: **قيد التطوير، المرحلة 0 منتهية والمرحلة 1 لم تبدأ.** ما يعمل وما لا يعمل موثق بصدق في `docs/`.

| المسار | المحتوى |
|---|---|
| `crates/` | محرك ToonCraft بلغة Rust (engine, gpu, core, plugin-host) |
| `android/` | تطبيق Android (Kotlin/Compose). كود ڤيلرو في `android/app/src/main/java/io/github/artcraftandroid/tooncraft/velro/` |
| `desktop/` | نسخة سطح المكتب من ToonCraft (لم تُمس) |
| `docs/phase0/` | تقرير الفحص: جدول الدمج، التراخيص، نتائج الاختبارات |
| `docs/VELRO_STUDIO_MASTER_BRIEF_AR.md` | وثيقة المتطلبات |
| `docs/BUILDING_AR.md` | طريقة البناء |
| `reference/` | الأرشيفات الأصلية، وشرح الـ tags `original-tooncraft`, `original-mosaic`, `original-velro` |
| `TOONCRAFT_README.md` | README مشروع ToonCraft الأصلي |

## الترخيص
كود ToonCraft تحت MIT OR Apache-2.0 (`LICENSE-MIT`, `LICENSE-APACHE`, `NOTICE`, `ATTRIBUTION.md`). انظر ملاحظة ترخيص Mosaic في `docs/phase0/PHASE0_REPORT_AR.md`، القسم 9.
