# المراجع الأصلية / Original references

لا شيء في هذا المجلد يدخل في البناء. هو نسخ احتياطية للمشاريع كما استُلمت.

## Git tags (المصدر الأصلي كاملاً، غير معدّل)

| Tag | المحتوى | الأرشيف | SHA-256 |
|---|---|---|---|
| `original-tooncraft` | ToonCraft (Rust + Kotlin/Compose) | `archives/tooncraft-main.zip` | `004293ef50d71884c411a97cb29ed73a690118470b3e9e94ea83c5bde3463874` |
| `original-mosaic` | Mosaic Studio / private-agent (Flutter) | `archives/mosaic-private-agent-ibispaint-step7.zip` | `11615de4c7d021971151dee53a1bb98680e83c841e8a743aba16980d954320f7` |
| `original-velro` | محاولة VELRO Studio 2 السابقة | `archives/velro-studio-2.zip` | `5f07162d0baf0dc94a5d7ffaf9e391f7ba51dbba6de8a2f8db187ed3fb721d1f` |

كل tag هو commit مستقل بلا أب، فيه شجرة المشروع كما هي. استعراضها:

```bash
git fetch --tags
git checkout original-mosaic        # أو: git worktree add ../mosaic original-mosaic
```

ملاحظة: نسخة `original-velro` لا تحوي `legacy/mosaic-flutter/android/build/reports/problems/problems-report.html`، لأن `.gitignore` الخاص بها يستثني مجلدات `build/`. الملف تقرير بناء مولَّد، وموجود كاملاً في `original-mosaic` وفي الأرشيف.

## تاريخ الفرع
1. `Import ToonCraft source as the engine base`: مطابق لـ `original-tooncraft` (عدا workflows).
2. `Apply previous VELRO Studio 2 changes`: الفرق بين `original-velro` و`original-tooncraft`، بدون `legacy/`.
3. ما بعدها: عمل مراحل VELRO الموثق في `docs/`.
