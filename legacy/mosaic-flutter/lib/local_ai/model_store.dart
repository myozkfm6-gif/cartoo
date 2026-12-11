import 'dart:io';
import 'package:path_provider/path_provider.dart';

/// مكان حفظ النماذج داخل مساحة التطبيق (لا تدخل ضمن ملف APK).
class ModelStore {
  static Directory? _root;

  static Future<Directory> root() async {
    final cached = _root;
    if (cached != null) return cached;
    final base = await getApplicationSupportDirectory();
    final dir = Directory('${base.path}/models');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    _root = dir;
    return dir;
  }

  static String _safeRepo(String repo) => repo.replaceAll('/', '__');

  /// اسم الملف على القرص (بدون مجلدات فرعية).
  static String localName(String fileName) => fileName.replaceAll('/', '__');

  static Future<Directory> repoDir(String repo) async {
    final r = await root();
    final dir = Directory('${r.path}/${_safeRepo(repo)}');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return dir;
  }

  static Future<String> filePath(String repo, String fileName) async {
    final dir = await repoDir(repo);
    return '${dir.path}/${localName(fileName)}';
  }

  static Future<int> _dirBytes(Directory dir) async {
    var total = 0;
    if (!await dir.exists()) return 0;
    await for (final entity in dir.list(recursive: true, followLinks: false)) {
      if (entity is File) {
        try {
          total += await entity.length();
        } catch (_) {
          // تجاهل الملفات التي اختفت أثناء الحساب.
        }
      }
    }
    return total;
  }

  /// مجموع حجم كل النماذج (مع الملفات غير المكتملة).
  static Future<int> totalBytes() async => _dirBytes(await root());

  static Future<int> repoBytes(String repo) async =>
      _dirBytes(await repoDir(repo));

  static Future<void> deleteFile(String repo, String fileName) async {
    final path = await filePath(repo, fileName);
    for (final p in [path, '$path.part', '$path.verified']) {
      final f = File(p);
      if (await f.exists()) {
        await f.delete();
      }
    }
  }

  static Future<void> deleteRepo(String repo) async {
    final dir = await repoDir(repo);
    if (await dir.exists()) {
      await dir.delete(recursive: true);
    }
  }

  /// يحذف كل النماذج المنزّلة (والملفات غير المكتملة) ويعيد الحجم المحرَّر.
  static Future<int> purgeAll() async {
    final dir = await root();
    final bytes = await _dirBytes(dir);
    if (await dir.exists()) {
      await dir.delete(recursive: true);
    }
    _root = null;
    await root();
    return bytes;
  }
}
