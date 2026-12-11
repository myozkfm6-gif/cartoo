import 'package:shared_preferences/shared_preferences.dart';

enum PerformanceLevel { economy, balanced, high }

/// حدود التشغيل لكل مستوى أداء.
class PerformanceProfile {
  final PerformanceLevel level;
  final String title;
  final String description;
  final int contextSize;
  final int maxOutputTokens;
  final int historyMessages;
  final int imageMaxSide;
  final int videoFrames;
  final int idleMinutes;
  final int maxThreads;

  const PerformanceProfile({
    required this.level,
    required this.title,
    required this.description,
    required this.contextSize,
    required this.maxOutputTokens,
    required this.historyMessages,
    required this.imageMaxSide,
    required this.videoFrames,
    required this.idleMinutes,
    required this.maxThreads,
  });

  static const PerformanceProfile economy = PerformanceProfile(
    level: PerformanceLevel.economy,
    title: 'اقتصادي (الافتراضي)',
    description: 'أخف استهلاك: سياق قصير، صور صغيرة، صورة واحدة كل مرة، وإفراغ النموذج بسرعة.',
    contextSize: 2048,
    maxOutputTokens: 256,
    historyMessages: 6,
    imageMaxSide: 512,
    videoFrames: 4,
    idleMinutes: 3,
    maxThreads: 2,
  );

  static const PerformanceProfile balanced = PerformanceProfile(
    level: PerformanceLevel.balanced,
    title: 'متوازن',
    description: 'سياق أكبر قليلاً ودقة صورة أعلى ضمن حدود الجهاز.',
    contextSize: 3072,
    maxOutputTokens: 384,
    historyMessages: 10,
    imageMaxSide: 768,
    videoFrames: 6,
    idleMinutes: 6,
    maxThreads: 3,
  );

  static const PerformanceProfile high = PerformanceProfile(
    level: PerformanceLevel.high,
    title: 'جودة أعلى',
    description: 'يحتاج جهازاً بذاكرة كافية. الاستجابة أبطأ واستهلاك الطاقة أعلى.',
    contextSize: 4096,
    maxOutputTokens: 512,
    historyMessages: 14,
    imageMaxSide: 1024,
    videoFrames: 8,
    idleMinutes: 10,
    maxThreads: 4,
  );

  static PerformanceProfile of(PerformanceLevel level) {
    switch (level) {
      case PerformanceLevel.economy:
        return economy;
      case PerformanceLevel.balanced:
        return balanced;
      case PerformanceLevel.high:
        return high;
    }
  }
}

/// إعدادات Adomi المحفوظة محلياً.
class AdomiSettings {
  static const String _levelKey = 'adomi_perf_level';
  static const String _wifiOnlyKey = 'adomi_wifi_only';
  static const String _onlineImagesKey = 'adomi_allow_online_images';

  static Future<PerformanceLevel> getLevel() async {
    final prefs = await SharedPreferences.getInstance();
    final name = prefs.getString(_levelKey);
    for (final l in PerformanceLevel.values) {
      if (l.name == name) return l;
    }
    return PerformanceLevel.economy;
  }

  static Future<void> setLevel(PerformanceLevel level) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_levelKey, level.name);
  }

  static Future<bool> getWifiOnly() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getBool(_wifiOnlyKey) ?? false;
  }

  static Future<void> setWifiOnly(bool value) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_wifiOnlyKey, value);
  }

  /// موافقة المستخدم الدائمة على إرسال الصور إلى مزود خارجي.
  static Future<bool> getAllowOnlineImages() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getBool(_onlineImagesKey) ?? false;
  }

  static Future<void> setAllowOnlineImages(bool value) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_onlineImagesKey, value);
  }
}
