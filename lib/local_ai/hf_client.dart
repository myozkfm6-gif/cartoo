import 'dart:async';
import 'dart:convert';
import 'package:http/http.dart' as http;

/// ملف GGUF موجود في مستودع Hugging Face.
class RemoteFile {
  final String name;
  final int size;
  final String? sha256;

  const RemoteFile({required this.name, required this.size, this.sha256});

  bool get isMmproj => name.toLowerCase().contains('mmproj');
}

/// عميل بسيط للقراءة من Hugging Face (مستودعات عامة، بدون أي مفاتيح).
class HfClient {
  static final RegExp repoPattern = RegExp(r'^[A-Za-z0-9_.\-]+/[A-Za-z0-9_.\-]+$');

  final http.Client _http;
  HfClient({http.Client? client}) : _http = client ?? http.Client();

  Future<List<RemoteFile>> listGgufFiles(String repo) async {
    final uri = Uri.parse('https://huggingface.co/api/models/$repo/tree/main');
    final response = await _http.get(uri).timeout(const Duration(seconds: 30));
    if (response.statusCode == 404) {
      throw Exception('المستودع غير موجود أو غير عام.');
    }
    if (response.statusCode != 200) {
      throw Exception('تعذّر جلب قائمة الملفات (${response.statusCode}).');
    }
    final data = jsonDecode(utf8.decode(response.bodyBytes));
    if (data is! List) {
      throw Exception('رد غير متوقع من Hugging Face.');
    }
    final files = <RemoteFile>[];
    for (final item in data) {
      if (item is! Map) continue;
      if (item['type'] != 'file') continue;
      final path = item['path'] as String? ?? '';
      if (!path.toLowerCase().endsWith('.gguf')) continue;
      final lfs = item['lfs'];
      int size = (item['size'] as num?)?.toInt() ?? 0;
      String? sha;
      if (lfs is Map) {
        size = (lfs['size'] as num?)?.toInt() ?? size;
        sha = lfs['oid'] as String?;
      }
      files.add(RemoteFile(name: path, size: size, sha256: sha));
    }
    files.sort((a, b) => a.name.compareTo(b.name));
    return files;
  }

  static Uri resolveUri(String repo, String fileName) {
    final encoded = fileName.split('/').map(Uri.encodeComponent).join('/');
    return Uri.parse('https://huggingface.co/$repo/resolve/main/$encoded');
  }

  void close() => _http.close();
}

/// خطة تنزيل نموذج: خيارات الكمّية للنموذج اللغوي + ملف mmproj المتوافق.
class ModelPlan {
  final List<RemoteFile> modelFiles;
  final List<RemoteFile> mmprojFiles;

  const ModelPlan({required this.modelFiles, required this.mmprojFiles});

  factory ModelPlan.fromFiles(List<RemoteFile> files) {
    return ModelPlan(
      modelFiles: files.where((f) => !f.isMmproj).toList(),
      mmprojFiles: files.where((f) => f.isMmproj).toList(),
    );
  }

  static final RegExp _quantSuffix = RegExp(
    r'[-_.](q\d[a-z0-9_]*|iq\d[a-z0-9_]*|f16|f32|bf16)$',
  );

  /// اسم النموذج بدون الكمّية وبدون بادئة mmproj وامتداد gguf.
  static String baseName(String fileName) {
    var n = fileName.toLowerCase();
    if (n.endsWith('.gguf')) n = n.substring(0, n.length - 5);
    n = n.replaceFirst(RegExp(r'^mmproj[-_.]?'), '');
    var previous = '';
    while (previous != n) {
      previous = n;
      n = n.replaceFirst(_quantSuffix, '');
    }
    return n;
  }

  /// ملف mmproj المتوافق مع [model]، أو null إن لم يوجد تطابق مؤكد.
  RemoteFile? mmprojFor(RemoteFile model) {
    final base = baseName(model.name);
    final matches =
        mmprojFiles.where((f) => baseName(f.name) == base).toList();
    if (matches.isEmpty) {
      return null;
    }
    // نفضّل نفس الكمّية، ثم f16 أو q8_0.
    final quant = quantOf(model.name);
    for (final f in matches) {
      if (quantOf(f.name) == quant) return f;
    }
    for (final pref in ['f16', 'q8_0']) {
      for (final f in matches) {
        if (quantOf(f.name) == pref) return f;
      }
    }
    return matches.first;
  }

  static String quantOf(String fileName) {
    var n = fileName.toLowerCase();
    if (n.endsWith('.gguf')) n = n.substring(0, n.length - 5);
    final m = _quantSuffix.firstMatch(n);
    if (m == null) return 'default';
    return m.group(1) ?? 'default';
  }

  /// الكمّية الافتراضية المقترحة للهاتف.
  RemoteFile? defaultModel() {
    if (modelFiles.isEmpty) return null;
    for (final pref in ['q4_k_m', 'q4_0', 'q5_k_m', 'q8_0', 'f16']) {
      for (final f in modelFiles) {
        if (quantOf(f.name) == pref) return f;
      }
    }
    return modelFiles.first;
  }
}
