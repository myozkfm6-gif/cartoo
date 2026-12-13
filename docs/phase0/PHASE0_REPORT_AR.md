# VELRO STUDIO — تقرير المرحلة 0 (فحص وحماية)

> هذا التقرير وصفي فقط. لم يُعدَّل أي كود وظيفي في هذه المرحلة. كل رقم هنا مأخوذ من فحص فعلي للأرشيفات داخل بيئة العمل.

## 1. الأرشيفات المستلمة

| الأرشيف | الحجم | عدد المدخلات في ZIP | SHA-256 (أول 16) | المجلد الجذر |
|---|---|---|---|---|
| `c1899ab5-tooncraft-main_1.zip` | 12,775,918 بايت (12.2 MB) | 1202 مدخل (1009 ملف) | `004293ef50d71884` | `tooncraft-main/` |
| `50fdaea5-private-agent-ibispaint-step7.zip` (Mosaic Studio) | 1,315,105 بايت (1.3 MB) | 318 مدخل (187 ملف) | `11615de4c7d02197` | `private-agent-main/` |
| `5a8d82b4-velro-studio-2.zip` (VELRO السابق) | 14,819,730 بايت (14.1 MB) | 1539 مدخل (1213 ملف) | `5f07162d0baf0dc9` | `velro-studio/` |
| `VELRO_STUDIO_MASTER_BRIEF_AR.md` | 48,750 بايت | — | — | وثيقة المتطلبات |

- نسخة `velro-studio-2.zip` الموجودة في المستودع `myozkfm6-gif/cartoo` مطابقة بايتاً ببايت للمرفوعة.
- **غير مستلم:** ملف `velro-errors.txt` المذكور في القسم 18 من الوثيقة. الأخطاء المذكورة هناك أخذتها من نص الوثيقة فقط. أحتاج الملف نفسه لتحليل الـ stack traces.
- المشاريع الثلاثة كاملة ومصدر ToonCraft الكامل موجود (Rust + Kotlin + سكربتات البناء)، فلا مانع من البدء.

## 2. ToonCraft (الأساس)

| البند | النتيجة |
|---|---|
| اللغات | Rust (محرك) + Kotlin/Jetpack Compose (Android) + egui (سطح المكتب) |
| حجم الكود | Rust: core ‏135,556 سطر، engine ‏102,800، gpu ‏11,597، plugin-host ‏8,491، desktop ‏35,007 · Kotlin: ‏21,024 سطر |
| نقطة الدخول | `android/app/.../MainActivity.kt` ← `CanvasViewModel` ← جلسة `tooncraft-core` عبر UniFFI 0.32.2 (JNA) |
| الوحدات | `crates/engine` (المستند، الطبقات، الفرش، العظام، الصوت، التصدير، صيغ الملفات) · `crates/gpu` (wgpu 30 / Vulkan) · `crates/core` (الجلسة وواجهة UniFFI: 369 كتلة `#[uniffi::export]`) · `craft-plugin-host` (إضافات) · `android/bindgen` |
| صيغة المشروع | `.tsproj` (ZIP + SQLite + JSON + PNG، الصوت داخل `Audio/`)، مع استيراد PSD ومشاريع أخرى، ونسخ احتياطي وحفظ تلقائي |
| العظام | موجودة فعلياً: hierarchy, IK, skin, pose, bind, vector (`engine/src/bones/`) |
| Spring Bones / فيزياء ثانوية | **غير موجودة** |
| مزامنة الفم (Lip Sync) | **غير موجودة** |
| الصوت | استيراد، تسجيل، قص، إزاحة، كتم، مسارات صوت |
| التصدير | فيديو (MP4 عبر MediaCodec)، GIF، صور، PNG/JPEG، PSD، ProRes، تسلسل إطارات |
| أدوات أخرى | فرش (48 + مكتبة)، محرر فرش، تحديد، تحويل، liquify، mesh، gradients، نص، أدلة، شبكة، ألوان ولوحات، تأثيرات، كاميرا، keyframes بمنحنيات easing، رموز (symbols)، onion skin |
| الأذونات | `INTERNET`, `RECORD_AUDIO` فقط |
| البناء | AGP 9.2.1، Gradle 9.5.1، Kotlin 2.3.21، Compose BOM 2026.09، minSdk 28، targetSdk 36، Rust ≥1.95 (CI يستعمل 1.99)، NDK 29، cargo-ndk 4 |
| الاختبارات | Rust: ‏1,283 دالة `#[test]` في core وحده · Kotlin: ‏18 ملف اختبار JUnit |
| الترخيص | MIT OR Apache-2.0، خط Inter (OFL 1.1)، كل الأصول موثقة في `ATTRIBUTION.md` |

**ملاحظة هندسية حاسمة لطبقة أوامر أدومي:** واجهة UniFFI الحالية مصممة للواجهة (tap/press/move/menu). مثلاً `pick_brush` و`set_colour_hex` و`select_layer` و`add_layer` موجودة، لكن **لا توجد دالة تستقبل ضربة بإحداثيات المستند مباشرة**. الإدخال الوحيد للرسم هو `pointer_now` و`pointer_moves`، وكلاهما بإحداثيات الشاشة. لذلك تحتاج طبقة الأوامر إضافة API صغير في `crates/core` يحوّل من إحداثيات المستند داخل المحرك نفسه، مع اختبارات Rust. هذا ما تطلبه الوثيقة في القسم 13.

## 3. Mosaic Studio (private-agent، Flutter)

| البند | النتيجة |
|---|---|
| اللغة | Dart/Flutter (SDK ^3.10) + Kotlin أصلي (1,108 سطر) |
| حجم الكود | Dart تقريباً 15,900 سطر |
| نقطة الدخول | `lib/main.dart`، وواجهة عائمة `lib/overlay_main.dart` |
| أدومي | `lib/adomi/`: الشخصية العراقية، الذاكرة بتصنيفات (add/update/delete/promptLines)، التشخيص، حارس الموارد، طابور المهام، موجّه الأدوات بتحقق وتأكيد، تحليل إطارات الفيديو |
| الأدوات (ToolRouter) | open_app, launch_package, make_call\*, send_sms\*, send_email, search_contact, set_alarm, set_timer, set_volume, set_brightness, run_adb_command, open_url, read_screen, click_element, type_on_screen, scroll_screen, press_back, execute_task, read_notifications, general_query, وأدوات إيبيس باينت (3)؛ \* تحتاج تأكيداً |
| التكاملات | Accessibility (`AgentAccessibilityService.kt`، 531 سطر)، Shizuku، Telegram (polling)، الصوت (STT/TTS)، الإشعارات، المنبهات، جهات الاتصال، نافذة عائمة (overlay)، مشاركة |
| النماذج المحلية | `lib/local_ai/` (6 ملفات) + `LlamaServer.kt` + `libllama_server.so` عبر jniLibs، وشاشة `model_manager_screen.dart` (841 سطر). **المطلوب إزالته** |
| مزودو API | `services/ai_service.dart` (824 سطر)، متوافق مع OpenAI |
| الأذونات | INTERNET, CALL_PHONE, SEND_SMS, READ_CONTACTS, READ_PHONE_STATE, RECORD_AUDIO, SET_ALARM, SYSTEM_ALERT_WINDOW, WRITE_SETTINGS, QUERY_ALL_PACKAGES, POST_NOTIFICATIONS, FOREGROUND_SERVICE, MODIFY_AUDIO_SETTINGS + خدمة Accessibility |
| الاختبارات | ملف واحد `test/ai_service_test.dart` (3 اختبارات) |
| الترخيص | **لا يوجد ملف LICENSE داخل الأرشيف**. انظر جدول المشاريع المرجعية للمستودع الأصلي. |

## 4. VELRO Studio 2 (المحاولة السابقة)

- هي نسخة ToonCraft نفسها. الفروق: حزمة `velro/` ‏(13 ملف Kotlin، 2,182 سطر)، `TrText.kt`، قاموس `ar_strings.tsv`، ألوان في `chrome.rs` و`projects.rs`، `applicationId=com.velro.studio`، `supportsRtl=true`، و`TaskService` (foreground dataSync).
- `legacy/mosaic-flutter/` **مطابق تماماً** لأرشيف Mosaic: نُسخ كما هو ولا يدخل في البناء، فهو كود ميت.
- آخر بناء في GitHub Actions (run 48607667276) نجح وأنتج APK بحجم 18.9 MB. البناء الذي قبله (48603892019) فشل في خطوة Release APK.

### الأجزاء المفيدة التي يمكن إعادة استخدامها (بعد مراجعة)
`ErrorCenter.kt` (إخفاء الأسرار، TXT/JSON)، `TaskCenter.kt` + `TaskService.kt` (هيكل مهام قابل للإيقاف)، `AdomiClient.kt` (بث SSE)، `AdomiData.kt` (التخزين؛ يحتاج تشفير المفتاح)، وألوان Rust للمشاريع.

### الأخطاء الجذرية
1. **الرسم بمحاكاة لمس الشاشة:** يستعمل `viewMap()` وPointer ID وهمياً، فيتأثر بالزوم واللوحات المفتوحة. هذا سبب منطقي لعدم تطابق «حالة المهمة» مع النتيجة الظاهرة.
2. **JSON واحد عملاق** (حتى 60 خطاً و40 تعبئة) من النموذج، بلا schema ولا إصلاح ولا إعادة محاولة. هذا يفسر «لم يُرجع النموذج خطة» و«JSON مكسور».
3. **إرسال الصور دون فحص دعم الرؤية**، فتظهر «endpoint لا يدعم الصور».
4. **المهمة تُعلَّم مكتملة بلا تحقق:** لا قراءة لحالة المستند بعد التنفيذ.
5. **لا تحكم بالطبقات أو العظام أو الخط الزمني أو اختيار الفرشاة.** الحجم 3 قيم ثابتة فقط.
6. **ميزات Mosaic في legacy:** Accessibility وTelegram وShizuku والمكالمات والرسائل والمنبهات والصوت والإشعارات وTask history وvideo analyzer وtool router كلها غير مُشغَّلة.
7. **التعريب بقاموس وقت الرسم** (يعترض `measure()` في EditorScreen)، وهذا هش.
8. **مفتاح API نص عادي** في SharedPreferences.
9. **المستودع يحوي ZIP فقط**: لا تاريخ ولا مقارنة ولا رجوع.
10. لم يُترجم Kotlin محلياً ولم تُشغَّل اختبارات ToonCraft بعد التعديلات (حسب تقريره نفسه).

## 5. نتائج الاختبارات في هذه المرحلة

انظر القسم 9 (يُحدَّث بنتيجة التشغيل الفعلي).

## 6. جدول الدمج المقترح

| # | الميزة | المصدر | الملف/الوحدة المصدر | مكانها في VELRO | الاختبار المطلوب | الحالة |
|---|---|---|---|---|---|---|
| 1 | محرك الرسم والتحريك كاملاً | ToonCraft | `crates/*`, `android/app` | الأساس كما هو | 1,283 اختبار Rust + 18 Kotlin + CI | موجود |
| 2 | API أوامر بإحداثيات المستند | جديد | — | `crates/core/src/agent_api.rs` | اختبارات Rust: ضربة/طبقة/مفتاح ثم قراءة الحالة | لم يبدأ |
| 3 | Tool Registry + Command Layer | جديد + ToolRouter من Mosaic | `lib/adomi/tool_router.dart` | `velro/command/` (Kotlin) | JVM unit tests للتحقق من schema والأذونات | لم يبدأ |
| 4 | محادثة أدومي + البث | VELRO + Mosaic | `AdomiClient.kt`, `ai_service.dart` | `velro/ai/` | اختبارات adapter بخادم وهمي (MockWebServer) | جزئي |
| 5 | الشخصية العراقية | Mosaic | `adomi_personality.dart` | `velro/adomi/Persona.kt` | unit | جزئي (VELRO) |
| 6 | الذاكرة المنظمة (10 أنواع) | Mosaic + جديد | `memory_store.dart` | Room DB `velro/memory/` | unit + migration | لم يبدأ |
| 7 | Character Bible / Turnaround | جديد | — | `velro/library/characters` | تكامل | لم يبدأ |
| 8 | مدير المزودين + «جلب النماذج» | جديد | `settings_screen.dart` | `velro/providers/` | MockWebServer: 401/404/timeout/no-/v1 | لم يبدأ |
| 9 | تخزين المفاتيح الآمن | جديد | — | Android Keystore (AES-GCM) | instrumented | لم يبدأ |
| 10 | Accessibility (قراءة الشاشة والنقر) | Mosaic | `AgentAccessibilityService.kt` (Kotlin أصلاً) | `velro/device/` اختياري بإذن صريح | instrumented على محاكي | legacy |
| 11 | المكالمات/SMS/البريد/جهات الاتصال | Mosaic | `communication_service.dart`, `contacts_service.dart` | `velro/device/` مع تأكيد | unit + يدوي | legacy |
| 12 | المنبهات/المؤقت/الصوت/السطوع | Mosaic | `alarm_service.dart`, `system_control_service.dart` | `velro/device/` | unit + يدوي | legacy |
| 13 | Telegram عن بعد | Mosaic | `telegram_service.dart` | `velro/remote/` (WorkManager) | MockWebServer | legacy |
| 14 | Shizuku / ADB | Mosaic | `shizuku_service.dart` | `velro/device/` اختياري | يدوي (يحتاج Shizuku) | legacy |
| 15 | الصوت STT/TTS | Mosaic | `voice_service.dart` | `velro/voice/` (SpeechRecognizer/TextToSpeech) | instrumented | legacy |
| 16 | النافذة العائمة | Mosaic | `overlay_main.dart` + plugin | `velro/overlay/` | instrumented | legacy |
| 17 | سجل المهام + طابور المهام | Mosaic + VELRO | `task_history_screen.dart`, `TaskCenter.kt` | `velro/tasks/` (Room + WorkManager) | unit + استعادة بعد القتل | جزئي |
| 18 | مركز الأخطاء | VELRO + Mosaic | `ErrorCenter.kt`, `diagnostics.dart` | `velro/errors/` | unit: لا أسرار في TXT/JSON | جزئي |
| 19 | حارس الموارد | Mosaic | `resource_guard.dart` | `velro/perf/` | unit | legacy |
| 20 | تحليل إطارات الفيديو | Mosaic | `video_frame_analyzer.dart` | `velro/vision/` (MediaMetadataRetriever) | unit | legacy |
| 21 | المرفقات (صور/ملفات) | Mosaic + VELRO | `attachment_service.dart` | `velro/attach/` | unit | جزئي |
| 22 | أتمتة إيبيس باينت | Mosaic | `ibispaint_flow_service.dart` | يُستبدل بالرسم داخل ToonCraft؛ يُوثَّق ولا يُحذف من المرجع | — | يحتاج قرارك |
| 23 | النماذج المحلية llama.cpp | Mosaic | `lib/local_ai/`, `LlamaServer.kt` | **إزالة** حسب الطلب (لا اعتماد مشترك: مستقلة) | التأكد من عدم وجود مراجع | مطلوب حذفه |
| 24 | Spring Bones | جديد | — | `crates/engine/src/bones/spring.rs` | اختبارات Rust حتمية | لم يبدأ |
| 25 | Lip Sync شبه آلي | جديد | — | `crates/engine` (تحليل طاقة الصوت) + Kotlin | Rust + يدوي | لم يبدأ |
| 26 | بنك الحركات | جديد (يبني على clips/symbols) | `clips_api.rs` | `velro/library/motions` | تكامل | لم يبدأ |
| 27 | المشاهد والحلقات | جديد | — | `velro/production/` | unit | لم يبدأ |
| 28 | مركز التصدير | ToonCraft + غلاف | `export_api.rs`, `ExportScreen.kt` | يبقى + واجهة ڤيلرو | يدوي + CI | موجود (أصلي) |
| 29 | الهوية والتصميم وRTL | جديد | `VelroTheme.kt` | Design System جديد + 3 اتجاهات | Compose previews + screenshot | يحتاج موافقتك |

## 7. خطة Git المقترحة (تنتظر موافقتك)

1. على الفرع `claude/clever-curie-rvmbut`، ثلاثة commits مرجعية بمحتوى الأرشيفات كما هي، تحت `reference/` خارج مسار البناء، مع tags:
   `original-tooncraft`, `original-mosaic`, `original-velro`.
2. commit يضع شجرة المصدر الحقيقية (أساسها ToonCraft) في جذر المستودع، وينقل `velro-studio-2.zip` إلى `reference/archives/`.
3. تعديل `build.yml` ليبني من المصدر مباشرة، ويشغّل `cargo test` واختبارات Kotlin، ويصدر APK موقّعاً بمفتاح debug.
4. كل مرحلة لاحقة في commits منفصلة مع tag لكل مرحلة، فالرجوع لأي نقطة ممكن.

**ملاحظة بيئة:** هذه البيئة السحابية لا تحوي Android SDK، وموقع تنزيله (dl.google.com) غير مسموح في الشبكة. لذلك يُبنى الـ APK في GitHub Actions (وهذا يعمل، آخر تشغيل نجح)، وأنزّله وأفحصه من هناك. اختبارات Rust تعمل هنا محلياً.

## 8. المخاطر والقيود الصريحة

- **جودة الرسم الحي** تعتمد على النموذج. سأبني خط إنتاج متعدد الخطوات مع تحقق، لكن لن أدّعي جودة رسام محترف قبل اختبار بصري.
- **RTL داخل لوحة الرسم:** هندسة لوحة ToonCraft يحسبها المحرك، فلن تُقلب. القوائم والنوافذ والإدارة التي أكتبها في Compose ستكون RTL كاملة. التعريب سيكون عبر موارد حقيقية بدل اعتراض `measure()`.
- **QUERY_ALL_PACKAGES وAccessibility وSMS وCALL_PHONE** حساسة. تُنقل اختيارية، معطلة افتراضياً، بأذونات تُطلب عند أول استعمال.
- **Spring Bones وLip Sync** إضافات Rust جديدة. أبدأها بنماذج بسيطة واختبارات حتمية.

## 9. المشاريع المرجعية على GitHub (فُحصت صفحاتها في 2026-12-11)

صفحات GitHub لم تعرض تواريخ آخر commit، فـ«النشاط» هنا هو عدد الـ commits المعروض.

| المشروع | الترخيص | النشاط | المنصة / Android | النضج | المفيد لڤيلرو | المخاطر | القرار المقترح |
|---|---|---|---|---|---|---|---|
| ToonCraft | MIT OR Apache-2.0 | 940 commit | Rust + Kotlin، Android نعم | beta | الأساس | beta | الأساس |
| KinetiFrame | Apache-2.0 | 327 | Kotlin/Compose، Android فقط | قبل الإصدار المستقر | Actor بعظام وIK، واجهات أمام/خلف/جانب، تسجيل الأداء، مكتبة أشكال الفم | تشوهات غير مكتملة، 23 نجمة | **مرجع تصميم** لمكتبة الشخصيات والاتجاهات (يمكن نقل أفكار، والكود متوافق ترخيصياً) |
| Fanimate | Apache-2.0 OR MIT | 136 | Rust، سطح مكتب ومتصفح، Android لا | alpha | Smart Bones، X-sheet، Lip sync | alpha، لا Android | مرجع خوارزميات Lip Sync وX-sheet (ترخيص متوافق) |
| LibreToon | MIT | 99 | Rust، سطح مكتب فقط | 1.0.2 | Turnaround بـ 8 اتجاهات، Lip sync بالفونيمات، rigs للعين والحاجب | سطح مكتب، مكتوب بالذكاء الاصطناعي حسب وصفه | مرجع Turnaround وphoneme keys |
| OpenBone | MIT | 247 | TS/Tauri؛ Android تشغيل فقط | غير محدد | قيد فيزياء للشعر والملابس (inertia/gravity/wind)، Lip sync من تسجيل، خادم MCP | Android للعرض فقط | **مرجع أساسي** لتصميم Spring Bones وأدوات MCP |
| OSATURA | AGPL-3.0 (CLI/GUI) + MPL-2.0 (core) | 267 | Rust، سطح مكتب وWASM | alpha | Springs وفيزياء سلاسل وشعر وملابس، IK، MCP | **AGPL**، نجمة واحدة | دراسة أفكار فقط. لا نسخ كود AGPL. MPL-2.0 يفرض نشر الملفات المعدّلة، فلا يُنسخ إلا بموافقتك |
| private-agent (أصل Mosaic) | **لا يوجد ترخيص** | 18 | Flutter، Android | غير محدد | أصل كود Mosaic | بدون ترخيص تبقى الحقوق لصاحبه | انظر ملاحظة الترخيص أدناه |
| llama.cpp | MIT | 13,190 | C/C++، Android ممكن | — | — | — | لا يُضاف (النماذج المحلية مطلوب إزالتها) |
| LiteLLM | MIT (عدا enterprise) | 59,141 | Python خادم | — | فكرة توحيد المزودين | خادم، لا يدخل APK | الفكرة فقط في Adapters بـ Kotlin، ولاحقاً على VPS |
| OpenCV | Apache-2.0 | 38,828 | C++ | — | تحليل صور وفيديو | حجم المكتبة | مؤجل؛ لا يُضاف إلا لحاجة محددة |

**ملاحظة ترخيص مهمة:** مستودع `orailnoor/private-agent` الأصلي ليس فيه ملف ترخيص. نص README يقول «open-source and available for modification»، لكن غياب الترخيص الرسمي يعني قانونياً أن الحقوق محفوظة لصاحبه. هذا ليس رأياً قانونياً. إذا كان التطبيق سيُوزَّع علناً، فالأسلم إما أخذ إذن صاحب المشروع، أو إعادة كتابة الأجزاء المنقولة إلى Kotlin كتنفيذ جديد (وهو ما سيحدث عملياً عند النقل من Dart). الأجزاء التي كتبتها أنت أو Claude سابقاً (أدومي، الذاكرة، الشخصية، التشخيص) تخصك.

## 10. نتائج الاختبارات الفعلية في المرحلة 0

### ToonCraft الأصلي (بدون أي تعديل): `cargo test -p tooncraft-core --lib`
- البيئة: Linux سحابي، 4 أنوية، بدون GPU، Rust 1.97، بناء debug.
- **النتيجة: 1268 نجح، 1 فشل، 14 مُتجاهَل (ignored من المصدر نفسه).** الوقت 43.85 ثانية بعد الترجمة.
- الاختبار الفاشل: `input_budget::tests::a_big_smudge_scrubbed_fast_catches_up_with_the_mouse`. هذا **اختبار سرعة (توقيت)** لأداة Smudge بأكبر حجم، يشترط أن يلحق الرسم بالقلم خلال حد زمني.
  - مع كل الاختبارات معاً: لحق بعد 1315 ms، وأبطأ حركة 1336 ms.
  - وحده: لحق بعد 664 ms، وأبطأ حركة 579 ms. الحد المسموح لأبطأ حركة 400 ms.
- **التفسير:** تعليق الاختبار نفسه يذكر أن القيم المتوقعة (حوالي 260 ms) مقاسة «على PC في بناء debug». هذه البيئة أبطأ، والنتيجة تتحسن كثيراً عند تشغيله وحده، فالأرجح أنه بسبب سرعة الجهاز لا خطأ وظيفي. **لم أثبت ذلك بعد**: الإثبات يحتاج تشغيله في بناء release أو على CI. والمهم أنه في كود ToonCraft الأصلي غير المعدّل، فليس من صنعنا.

### البناء على GitHub Actions بعد نقل الكود إلى المستودع (2026-12-11)

| التشغيل | المحتوى | اختبارات واجهة Kotlin | ملف التثبيت | اختبارات Rust (core) | باقي اختبارات Rust |
|---|---|---|---|---|---|
| 48793447182 | VELRO-2 كما هو | 42/43: فشل `ShareSheetTest` | لم يُبنَ (توقف بعد الفشل) | 1256 نجح، 13 فشل | كلها نجحت |
| 48795231650 | + إصلاح المشاركة | 43/43 ✅ | ✅ 18.9 MB | 1256 نجح، 13 فشل | كلها نجحت |
| **48796364812** | + إرجاع ألوان Rust الأصلية | **43/43 ✅** | **✅ 18.9 MB، موقّع، محاذاة 16KB ✅** | **1268 نجح، 1 فشل** | **كلها نجحت** (engine 994، و132، و76، وغيرها) |

**الأخطاء التي وجدتها الاختبارات في VELRO-2 وأُصلحت:**
1. زر «مشاركة التقرير» في مركز الأخطاء كان يبني قائمة مشاركة خاصة قد تعرض التطبيق على نفسه. صار يستعمل `ShareSheet` الموحدة.
2. تعديل ألوان المحرك في Rust (`chrome.rs`, `projects.rs`) كسر 12 اختباراً لأن الاختبارات لم تُحدَّث. أُرجعت ألوان Rust للأصل، وسيُعاد تصميم الهوية في مرحلة التصميم مع تحديث الاختبارات عمداً.

**الفشل الوحيد المتبقي:** اختبار سرعة Smudge نفسه الذي يفشل في ToonCraft الأصلي محلياً، ويفشل أيضاً على أجهزة GitHub (1.21 ثانية مقابل حد 0.4 ثانية في بناء debug). هذا **عيب أداء موروث** من ToonCraft، لا من الدمج. لم يُتجاهل ولم يُعطَّل، وسيُدرس في مرحلة الأداء.

**ملف التثبيت:** يُنزَّل من صفحة التشغيل 48796364812 في GitHub Actions (القسم Artifacts ← `velro-apk`). يحتاج تسجيل دخول GitHub. هذا الملف هو VELRO-2 بعد الإصلاحين فقط، ولا يحوي ميزات جديدة بعد.

### ما لم يُختبر في هذه المرحلة (بصدق)
- (تم لاحقاً على GitHub Actions: انظر الجدول أعلاه.)
- (تم: كل crates المستودع اختُبرت على GitHub Actions.)
- اختبارات Flutter لـ Mosaic (3 اختبارات): Flutter SDK غير مثبت هنا.
- لم يُشغَّل أي شيء على جهاز Android.
