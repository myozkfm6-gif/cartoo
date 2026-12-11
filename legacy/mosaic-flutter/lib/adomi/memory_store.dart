import 'dart:convert';
import 'dart:io';
import 'package:path_provider/path_provider.dart';

class MemoryEntry {
  final String id;
  final String category;
  final String text;
  final int createdAt;

  const MemoryEntry({
    required this.id,
    required this.category,
    required this.text,
    required this.createdAt,
  });

  Map<String, dynamic> toJson() => {
        'id': id,
        'category': category,
        'text': text,
        'createdAt': createdAt,
      };

  factory MemoryEntry.fromJson(Map<String, dynamic> json) => MemoryEntry(
        id: json['id'] as String,
        category: json['category'] as String,
        text: json['text'] as String,
        createdAt: (json['createdAt'] as num?)?.toInt() ?? 0,
      );
}

/// ذاكرة Adomi المحلية (ملف JSON صغير). لا تُحفظ الرسائل تلقائياً:
/// فقط ما يطلب المستخدم حفظه.
class MemoryStore {
  static const Map<String, String> categories = {
    'preferences': 'تفضيلات المستخدم',
    'art_style': 'أسلوب الرسم',
    'projects': 'الشخصيات والمشاريع',
    'summaries': 'ملخصات مهمة',
    'tasks': 'سجل المهام',
    'models': 'إعدادات النماذج',
  };

  static const int maxTextLength = 400;

  static final List<RegExp> _sensitive = [
    RegExp(r'sk-[A-Za-z0-9_\-]{10,}'),
    RegExp(r'gsk_[A-Za-z0-9]{10,}'),
    RegExp(r'AIza[0-9A-Za-z_\-]{20,}'),
    RegExp(r'AQ\.[A-Za-z0-9_\-]{20,}'),
    RegExp(r'[A-Fa-f0-9]{40,}'),
    RegExp(r'password|passwd', caseSensitive: false),
    RegExp(r'كلمة\s*(ال)?(مرور|سر)'),
    RegExp(r'api[\s_\-]*key', caseSensitive: false),
  ];

  static bool looksSensitive(String text) =>
      _sensitive.any((r) => r.hasMatch(text));

  static Future<File> _file() async {
    final base = await getApplicationSupportDirectory();
    final dir = Directory('${base.path}/adomi');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return File('${dir.path}/memory.json');
  }

  static Future<List<MemoryEntry>> all() async {
    try {
      final f = await _file();
      if (!await f.exists()) return <MemoryEntry>[];
      final data = jsonDecode(await f.readAsString());
      if (data is! List) return <MemoryEntry>[];
      return data
          .whereType<Map>()
          .map((e) => MemoryEntry.fromJson(Map<String, dynamic>.from(e)))
          .toList();
    } catch (_) {
      return <MemoryEntry>[];
    }
  }

  static Future<void> _save(List<MemoryEntry> entries) async {
    final f = await _file();
    await f.writeAsString(jsonEncode(entries.map((e) => e.toJson()).toList()));
  }

  /// يضيف عنصراً. يعيد رسالة خطأ أو null عند النجاح.
  static Future<String?> add(String category, String text) async {
    final clean = text.trim();
    if (clean.isEmpty) return 'النص فارغ.';
    if (clean.length > maxTextLength) {
      return 'النص طويل (الحد $maxTextLength حرفاً).';
    }
    if (looksSensitive(clean)) {
      return 'لا أحفظ كلمات المرور أو مفاتيح API أو البيانات الحساسة.';
    }
    final entries = await all();
    entries.add(
      MemoryEntry(
        id: DateTime.now().microsecondsSinceEpoch.toString(),
        category: categories.containsKey(category) ? category : 'preferences',
        text: clean,
        createdAt: DateTime.now().millisecondsSinceEpoch,
      ),
    );
    // نمنع تضخم الذاكرة.
    if (entries.length > 200) {
      entries.removeRange(0, entries.length - 200);
    }
    await _save(entries);
    return null;
  }

  static Future<String?> update(String id, String text) async {
    final clean = text.trim();
    if (clean.isEmpty) return 'النص فارغ.';
    if (clean.length > maxTextLength) {
      return 'النص طويل (الحد $maxTextLength حرفاً).';
    }
    if (looksSensitive(clean)) {
      return 'لا أحفظ كلمات المرور أو مفاتيح API أو البيانات الحساسة.';
    }
    final entries = await all();
    final index = entries.indexWhere((e) => e.id == id);
    if (index < 0) return 'العنصر غير موجود.';
    final old = entries[index];
    entries[index] = MemoryEntry(
      id: old.id,
      category: old.category,
      text: clean,
      createdAt: old.createdAt,
    );
    await _save(entries);
    return null;
  }

  static Future<void> delete(String id) async {
    final entries = await all();
    entries.removeWhere((e) => e.id == id);
    await _save(entries);
  }

  static Future<void> clearAll() async {
    final f = await _file();
    if (await f.exists()) {
      await f.delete();
    }
  }

  /// أسطر الذاكرة التي تُضاف لتعليمات النظام (بحد أقصى صغير).
  static Future<List<String>> promptLines({int max = 8}) async {
    final entries = await all();
    final useful = entries
        .where((e) => const ['preferences', 'art_style', 'projects', 'summaries']
            .contains(e.category))
        .toList();
    final start = useful.length > max ? useful.length - max : 0;
    return useful.sublist(start).map((e) => e.text).toList();
  }

  /// سجل مهام مختصر (آخر 30).
  static Future<void> logTask(String text) async {
    final clean = text.trim();
    if (clean.isEmpty || looksSensitive(clean)) return;
    final entries = await all();
    entries.add(
      MemoryEntry(
        id: DateTime.now().microsecondsSinceEpoch.toString(),
        category: 'tasks',
        text: clean.length > 160 ? clean.substring(0, 160) : clean,
        createdAt: DateTime.now().millisecondsSinceEpoch,
      ),
    );
    final tasks = entries.where((e) => e.category == 'tasks').toList();
    if (tasks.length > 30) {
      final remove = tasks.sublist(0, tasks.length - 30).map((e) => e.id).toSet();
      entries.removeWhere((e) => remove.contains(e.id));
    }
    await _save(entries);
  }

  /// أمر «تذكّر: ...» داخل المحادثة.
  static String? extractRememberCommand(String text) {
    final m = RegExp(
      r'^\s*(?:تذكر|تذكّر|احفظ(?:\s+في\s+الذاكرة)?)\s*[:：،-]?\s*(.+)$',
      dotAll: true,
    ).firstMatch(text);
    return m?.group(1)?.trim();
  }
}
