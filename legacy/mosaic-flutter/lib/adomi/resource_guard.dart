import '../services/device_info_service.dart';
import 'adomi_settings.dart';

class GuardVerdict {
  final bool ok;
  final String? message;
  final bool forceEconomy;
  const GuardVerdict({required this.ok, this.message, this.forceEconomy = false});
}

/// حارس الموارد: يفحص الذاكرة والحرارة ووضع توفير الطاقة قبل المهام الثقيلة.
class ResourceGuard {
  static Future<GuardVerdict> checkBeforeHeavyTask({
    int minAvailableRamMb = 600,
  }) async {
    final s = await DeviceInfoService().getStats();
    if (s == null) return const GuardVerdict(ok: true);

    if (s.thermalStatus >= 3) {
      return const GuardVerdict(
        ok: false,
        message: 'حرارة الجهاز مرتفعة. اتركه يبرد دقائق ثم حاول مرة ثانية.',
      );
    }
    if (s.lowMemory) {
      return const GuardVerdict(
        ok: false,
        message: 'ذاكرة الجهاز منخفضة جداً. أغلق بعض التطبيقات ثم حاول مرة ثانية.',
      );
    }
    if (s.ramAvailable < minAvailableRamMb * 1024 * 1024) {
      return GuardVerdict(
        ok: false,
        message:
            'الذاكرة المتاحة (${DeviceInfoService.formatBytes(s.ramAvailable)}) قليلة لتحميل النموذج. أغلق تطبيقات الخلفية ثم أعد المحاولة.',
      );
    }
    final force = s.powerSave || s.thermalStatus == 2;
    return GuardVerdict(
      ok: true,
      forceEconomy: force,
      message: force
          ? 'وضع توفير الطاقة أو حرارة متوسطة: سأستخدم المستوى الاقتصادي.'
          : null,
    );
  }

  /// المستوى الفعلي بعد تطبيق حدود الأمان (الجودة الأعلى لا تتجاوز الحماية).
  static Future<PerformanceProfile> effectiveProfile() async {
    var level = await AdomiSettings.getLevel();
    final s = await DeviceInfoService().getStats();
    if (s != null) {
      final ramGb = s.ramTotal / 1073741824.0;
      if (level == PerformanceLevel.high && ramGb < 6) {
        level = PerformanceLevel.balanced;
      }
      if (s.powerSave || s.thermalStatus >= 2) {
        level = PerformanceLevel.economy;
      }
    }
    return PerformanceProfile.of(level);
  }

  /// هل يُسمح بخيار «جودة أعلى» على هذا الجهاز؟
  static Future<bool> highAllowed() async {
    final s = await DeviceInfoService().getStats();
    if (s == null) return false;
    return s.ramTotal / 1073741824.0 >= 6;
  }
}
