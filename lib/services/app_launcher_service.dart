import 'package:installed_apps/installed_apps.dart';
import 'package:installed_apps/app_info.dart';
import 'package:url_launcher/url_launcher.dart';

class AppLauncherService {
  /// ibisPaint X (Play Store id from the user's link).
  static const String ibisPaintPackage = 'jp.ne.ibis.ibispaintx.app';
  static const String ibisPaintStoreUrl =
      'https://play.google.com/store/apps/details?id=$ibisPaintPackage';

  List<AppInfo>? _cachedApps;

  /// True when the message is just a request to open ibisPaint
  /// (Arabic or English) and does not ask to draw anything yet.
  static bool isIbisPaintOpenRequest(String text) {
    final t = text.toLowerCase().trim();
    if (t.isEmpty) return false;

    // طلب رسم فعلي ليس مجرد فتح للبرنامج.
    final wantsDraw = RegExp(r'(ارسم|ارسمي|ترسم|draw)').hasMatch(t);
    if (wantsDraw) return false;

    final mentionsIbis = RegExp(r'(ايبيس|إيبيس|ايبس|ايبز|ibis)').hasMatch(t);
    final wantsOpen = RegExp(
      r'(افتح|فتح|شغل|شغّل|open|launch|start)',
    ).hasMatch(t);
    if (mentionsIbis && wantsOpen) return true;

    // «افتح» أو «افتحه» أو «شغله» وحدها تعني فتح إيبيس باينت مباشرة.
    final bareOpen = RegExp(
      r'^(?:افتحه|افتحها|افتح|شغله|شغلها|شغل|شغّله|فتح|open|launch|start)'
      r'(?:\s+(?:لي|البرنامج|التطبيق|برنامج الرسم|الرسم|it|app))*[\s.!؟?]*$',
    );
    return bareOpen.hasMatch(t);
  }

  /// Open ibisPaint directly by package name. If it is not installed,
  /// open its Play Store page instead.
  Future<String> openIbisPaint() async {
    try {
      final ok = await InstalledApps.startApp(ibisPaintPackage);
      if (ok == false) {
        await openUrl(ibisPaintStoreUrl);
        return 'إيبيس باينت غير مثبّت، تم فتح صفحته في متجر Play.';
      }
      return 'تم فتح إيبيس باينت';
    } catch (e) {
      await openUrl(ibisPaintStoreUrl);
      return 'تعذّر فتح إيبيس باينت ($e). تم فتح صفحته في متجر Play.';
    }
  }

  /// Get all installed apps (cached), including system apps!
  Future<List<AppInfo>> getInstalledApps() async {
    _cachedApps ??= await InstalledApps.getInstalledApps(false, false);
    return _cachedApps!;
  }

  /// Clear app cache
  void clearCache() {
    _cachedApps = null;
  }

  /// Find apps matching a query
  Future<List<AppInfo>> searchApps(String query) async {
    final apps = await getInstalledApps();
    final lowerQuery = query.toLowerCase();
    return apps.where((app) {
      return app.name.toLowerCase().contains(lowerQuery);
    }).toList();
  }

  /// Open an app by name (fuzzy match)
  Future<String> openApp(String appName) async {
    // أي اسم لإيبيس باينت يفتح البرنامج مباشرة بدون بحث.
    if (RegExp(r'(ايبيس|إيبيس|ايبس|ibis)', caseSensitive: false)
        .hasMatch(appName)) {
      return openIbisPaint();
    }
    final matches = await searchApps(appName);

    if (matches.isEmpty) {
      return 'تعذّر العثور على تطبيق «$appName». حاول تحديد الاسم بدقة أكبر.';
    }

    // Try exact match first
    AppInfo? target;
    for (final app in matches) {
      if (app.name.toLowerCase() == appName.toLowerCase()) {
        target = app;
        break;
      }
    }
    target ??= matches.first;

    try {
      await InstalledApps.startApp(target.packageName);
      return 'تم فتح ${target.name}';
    } catch (e) {
      return 'خطأ أثناء فتح ${target.name}: $e';
    }
  }

  /// Open an app by exact package name
  Future<String> openPackage(String packageName) async {
    try {
      await InstalledApps.startApp(packageName);
      return 'تم فتح $packageName';
    } catch (e) {
      return 'خطأ أثناء تشغيل $packageName: $e';
    }
  }

  /// Open a URL
  Future<String> openUrl(String url) async {
    try {
      final uri = Uri.parse(url);
      if (await canLaunchUrl(uri)) {
        await launchUrl(uri, mode: LaunchMode.externalApplication);
        return 'تم فتح $url';
      }
      return 'لا يمكن فتح $url';
    } catch (e) {
      return 'خطأ أثناء فتح الرابط: $e';
    }
  }
}
