import 'dart:math' as math;
import '../adomi/task_queue.dart';
import 'app_launcher_service.dart';
import 'device_info_service.dart';
import 'drawing_service.dart';
import 'screen_automation_service.dart';

/// نتيجة تنفيذ سيناريو داخل إيبيس باينت.
class FlowResult {
  final bool ok;
  final String message;
  const FlowResult(this.ok, this.message);
}

/// سيناريو تجريبي ثابت: فتح إيبيس باينت ← معرضي ← زر + ← لوحة 1:1 (2048)
/// ← رسم دائرة. الإحداثيات مأخوذة من لقطات شاشة بحجم 720×1612.
class IbisPaintFlowService {
  final AppLauncherService _launcher;
  final ScreenAutomationService _screen;
  final DeviceInfoService _device = DeviceInfoService();

  IbisPaintFlowService(this._launcher, this._screen);

  static const double _refW = 720;
  static const double _refH = 1612;

  /// هل الرسالة طلب إنشاء لوحة جديدة في إيبيس باينت؟
  static bool isNewCanvasRequest(String text) {
    final t = text.toLowerCase();
    final mentionsIbis = RegExp(r'(ايبيس|إيبيس|ايبس|ibis)').hasMatch(t);
    final mentionsCanvas = RegExp(r'(لوحة|لوحه|canvas)').hasMatch(t);
    final wantsNew = RegExp(
      r'(جديدة|جديده|جديد|new|انشئ|أنشئ|انشاء|إنشاء|سوي|سوّي)',
    ).hasMatch(t);
    return mentionsIbis && mentionsCanvas && wantsNew;
  }

  static bool wantsCircle(String text) {
    return RegExp(r'(دائرة|دائره|دايرة|دايره|circle)')
        .hasMatch(text.toLowerCase());
  }

  Future<FlowResult> createCanvas({
    required bool drawCircle,
    void Function(String message)? onProgress,
  }) async {
    void report(String m) => onProgress?.call(m);

    if (!await _screen.isServiceRunning()) {
      return const FlowResult(
        false,
        'خدمة إمكانية الوصول غير مفعّلة. فعّل «استوديو موزاييك - التحكم بالشاشة» من الإعدادات.',
      );
    }

    final stats = await _device.getStats();
    final double w = (stats != null && stats.screenWidth > 0)
        ? stats.screenWidth.toDouble()
        : _refW;
    final double h = (stats != null && stats.screenHeight > 0)
        ? stats.screenHeight.toDouble()
        : _refH;
    final double scale = w / _refW;

    // نقطة من الأعلى، ونقطة ملتصقة بالأسفل (الأشرطة السفلية).
    List<double> top(double x, double y) => [x * scale, y * scale];
    List<double> bottom(double x, double y) =>
        [x * scale, h - (_refH - y) * scale];

    // 1) فتح البرنامج
    const cancelledMessage = 'تم إلغاء المهمة.';
    report('جارٍ فتح إيبيس باينت...');
    final openResult = await _launcher.openIbisPaint();
    if (!openResult.startsWith('تم فتح')) {
      return FlowResult(false, openResult);
    }

    // 2) انتظار ظهور البرنامج في المقدمة
    var foreground = false;
    for (var i = 0; i < 20; i++) {
      await Future.delayed(const Duration(seconds: 1));
      if (TaskQueue.instance.isCancelledNow) {
        return const FlowResult(false, cancelledMessage);
      }
      final pkg = await _screen.getCurrentPackage();
      if (pkg == AppLauncherService.ibisPaintPackage) {
        foreground = true;
        break;
      }
    }
    if (!foreground) {
      return const FlowResult(
        false,
        'لم يظهر إيبيس باينت في المقدمة خلال 20 ثانية.',
      );
    }

    // 3) انتظار تحميل الواجهة (10 ثوانٍ أو أكثر)
    report('بانتظار ظهور واجهة إيبيس باينت (قد يستغرق 10 ثوانٍ أو أكثر)...');
    var waited = 0;
    while (waited < 24) {
      await Future.delayed(const Duration(seconds: 2));
      if (TaskQueue.instance.isCancelledNow) {
        return const FlowResult(false, cancelledMessage);
      }
      waited += 2;
      if (waited >= 10) {
        final desc = await _screen.getScreenDescription();
        if (desc.contains('معرضي') || waited >= 14) break;
      }
    }

    // 4) معرضي (زر القلم)
    report('الضغط على «معرضي»...');
    var p = top(216, 756);
    if (!await _screen.clickAt(p[0], p[1])) {
      return const FlowResult(false, 'تعذّر الضغط على «معرضي».');
    }
    await Future.delayed(const Duration(milliseconds: 2500));

    // 5) زر + (أسفل يسار شاشة المعرض)
    report('الضغط على زر + لإنشاء لوحة جديدة...');
    p = bottom(44, 1472);
    if (!await _screen.clickAt(p[0], p[1])) {
      return const FlowResult(false, 'تعذّر الضغط على زر +.');
    }
    await Future.delayed(const Duration(milliseconds: 2500));

    // 6) اختيار 1:1 (2048 × 2048)
    report('اختيار الحجم 1:1 (2048×2048)...');
    p = top(266, 790);
    if (!await _screen.clickAt(p[0], p[1])) {
      return const FlowResult(false, 'تعذّر اختيار حجم اللوحة.');
    }
    await Future.delayed(const Duration(seconds: 4));

    // إغلاق نافذة الشرح إن ظهرت (زر OK).
    await _screen.clickByText('OK');
    await Future.delayed(const Duration(milliseconds: 800));

    if (!drawCircle) {
      return const FlowResult(
        true,
        'تم إنشاء لوحة جديدة بحجم 2048×2048 (تحقق من الشاشة).',
      );
    }

    // 7) رسم دائرة بالفرشاة الافتراضية
    report('جارٍ رسم دائرة...');
    final center = top(360, 800);
    final radius = 180 * scale;
    final points = <double>[];
    const steps = 72;
    for (var i = 0; i <= steps; i++) {
      final angle = -math.pi / 2 + (2 * math.pi * i / steps);
      points.add(center[0] + radius * math.cos(angle));
      points.add(center[1] + radius * math.sin(angle));
    }
    final drew = await _screen.drawPath(points, durationMs: 1800);
    if (!drew) {
      return const FlowResult(false, 'تعذّر تنفيذ حركة رسم الدائرة.');
    }
    await Future.delayed(const Duration(seconds: 2));
    return const FlowResult(
      true,
      'تم فتح إيبيس باينت وإنشاء لوحة 2048×2048 ورسم دائرة. تحقق من الشاشة.',
    );
  }

  /// ينشئ لوحة جديدة ثم ينفّذ خطة الرسم (خطوط خارجية) خطوة بخطوة.
  Future<FlowResult> drawPlan(
    DrawingPlan plan, {
    void Function(String message)? onProgress,
  }) async {
    void report(String m) => onProgress?.call(m);

    final canvas = await createCanvas(drawCircle: false, onProgress: onProgress);
    if (!canvas.ok) return canvas;

    final stats = await _device.getStats();
    final double w = (stats != null && stats.screenWidth > 0)
        ? stats.screenWidth.toDouble()
        : _refW;
    final double scale = w / _refW;

    // مربع اللوحة على الشاشة (بإحداثيات مرجعية 720×1612).
    const double left = 10;
    const double topY = 448;
    const double side = 700;

    var index = 0;
    for (final shape in plan.shapes) {
      index++;
      if (TaskQueue.instance.isCancelledNow) {
        return const FlowResult(false, 'تم إلغاء المهمة.');
      }
      final label = shape.name.isEmpty ? 'عنصر' : shape.name;
      report('جارٍ رسم $label ($index/${plan.shapes.length})...');

      final flat = <double>[];
      for (final p in shape.points) {
        flat.add((left + p[0] / 1000 * side) * scale);
        flat.add((topY + p[1] / 1000 * side) * scale);
      }
      final lengthPx = shape.length / 1000 * side * scale;
      final duration = math.max(600, math.min(4000, (lengthPx * 2.5).round()));
      final ok = await _screen.drawPath(flat, durationMs: duration);
      if (!ok) {
        return FlowResult(false, 'تعذّر رسم العنصر رقم $index ($label).');
      }
      await Future.delayed(Duration(milliseconds: duration + 350));
    }
    return FlowResult(
      true,
      'اكتمل رسم «${plan.title}» (${plan.shapes.length} عنصر). راجع اللوحة في إيبيس باينت.',
    );
  }
}
