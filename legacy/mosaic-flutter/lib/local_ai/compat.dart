import '../services/device_info_service.dart';
import 'catalog.dart';

enum CompatStatus { tested, likely, notRecommended }

class CompatResult {
  final CompatStatus status;
  final String label;
  final String reason;
  const CompatResult(this.status, this.label, this.reason);
}

/// يقيّم توافق نموذج مع هذا الجهاز. «مختبر» فقط إذا أجاب النموذج فعلاً هنا.
class CompatChecker {
  static CompatResult assess(
    CatalogModel model,
    DeviceStats? stats,
    Set<String> answeredRepos,
  ) {
    if (stats != null) {
      if (stats.abis.isNotEmpty && !stats.supportsArm64) {
        return const CompatResult(
          CompatStatus.notRecommended,
          'غير موصى به على هذا الجهاز',
          'المحرك المضمّن يدعم معمارية arm64 فقط.',
        );
      }
      final ramGb = stats.ramTotal / 1073741824.0;
      if (ramGb < model.minRamGb) {
        return CompatResult(
          CompatStatus.notRecommended,
          'غير موصى به على هذا الجهاز',
          'ذاكرتك ${ramGb.toStringAsFixed(1)} GB أقل من المقدّر (${model.minRamGb.toStringAsFixed(1)} GB).',
        );
      }
    }
    if (answeredRepos.contains(model.repo)) {
      return const CompatResult(
        CompatStatus.tested,
        'متوافق ومختبر على هذا الجهاز',
        'سبق أن حُمّل وأجاب هنا.',
      );
    }
    return const CompatResult(
      CompatStatus.likely,
      'يحتمل أن يعمل لكنه غير مختبر',
      'سيُختبر عند أول تشغيل.',
    );
  }
}
