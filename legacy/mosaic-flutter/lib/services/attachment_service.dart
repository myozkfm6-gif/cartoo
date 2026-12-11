import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;
import 'package:flutter/services.dart';
import 'package:image_picker/image_picker.dart';
import 'package:path_provider/path_provider.dart';
import 'screen_automation_service.dart';

/// نتيجة اختيار ملف: صورة، أو نص ملف، أو رسالة خطأ.
class FileAttachmentResult {
  final String? imagePath;
  final String? text;
  final String? error;
  const FileAttachmentResult({this.imagePath, this.text, this.error});
}

/// المرفقات: المعرض، الكاميرا، الملفات، ولقطة الشاشة.
class AttachmentService {
  static int maxSide = 1024;
  static const int maxTextChars = 12000;
  static const List<String> _imageExt = ['png', 'jpg', 'jpeg', 'webp', 'bmp'];
  static const List<String> _textExt = [
    'txt', 'md', 'json', 'csv', 'xml', 'html', 'log', 'yaml', 'yml',
  ];

  final ImagePicker _picker = ImagePicker();

  Future<Directory> _dir() async {
    final base = await getApplicationSupportDirectory();
    final dir = Directory('${base.path}/attachments');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return dir;
  }

  String _stamp() => DateTime.now().microsecondsSinceEpoch.toString();

  /// يصغّر الصورة إن لزم (أطول ضلع <= maxSide) ويحفظها بصيغة PNG.
  Future<String?> _saveResized(Uint8List bytes, {String ext = 'png'}) async {
    try {
      final probe = await ui.instantiateImageCodec(bytes);
      final frame = await probe.getNextFrame();
      final w = frame.image.width;
      final h = frame.image.height;
      frame.image.dispose();
      probe.dispose();

      final dir = await _dir();
      if (w <= maxSide && h <= maxSide) {
        final file = File('${dir.path}/img_${_stamp()}.$ext');
        await file.writeAsBytes(bytes);
        return file.path;
      }
      final scale = maxSide / (w > h ? w : h);
      final codec = await ui.instantiateImageCodec(
        bytes,
        targetWidth: (w * scale).round(),
        targetHeight: (h * scale).round(),
      );
      final resized = await codec.getNextFrame();
      final data = await resized.image.toByteData(
        format: ui.ImageByteFormat.png,
      );
      resized.image.dispose();
      codec.dispose();
      if (data == null) return null;
      final file = File('${dir.path}/img_${_stamp()}.png');
      await file.writeAsBytes(data.buffer.asUint8List());
      return file.path;
    } catch (_) {
      return null;
    }
  }

  Future<String?> _fromPicker(ImageSource source) async {
    final x = await _picker.pickImage(
      source: source,
      maxWidth: maxSide.toDouble(),
      maxHeight: maxSide.toDouble(),
      imageQuality: 88,
    );
    if (x == null) return null;
    final bytes = await File(x.path).readAsBytes();
    final lower = x.path.toLowerCase();
    final ext = lower.endsWith('.png') ? 'png' : 'jpg';
    return _saveResized(bytes, ext: ext);
  }

  Future<String?> fromGallery() => _fromPicker(ImageSource.gallery);

  Future<String?> fromCamera() => _fromPicker(ImageSource.camera);

  /// اختيار فيديو من المعرض (يعيد المسار فقط، دون نسخ إضافي).
  Future<String?> pickVideo() async {
    final x = await _picker.pickVideo(source: ImageSource.gallery);
    return x?.path;
  }

  static const MethodChannel _filesChannel = MethodChannel(
    'com.privateagent/files',
  );

  Future<FileAttachmentResult> fromFile() async {
    Map<String, dynamic>? picked;
    try {
      picked = await _filesChannel.invokeMapMethod<String, dynamic>('pickFile');
    } catch (_) {
      return const FileAttachmentResult(error: 'تعذّر فتح مختار الملفات.');
    }
    if (picked == null) {
      return const FileAttachmentResult();
    }
    final path = picked['path'] as String?;
    final displayName = (picked['name'] as String?) ?? path ?? '';
    if (path == null) {
      return const FileAttachmentResult(error: 'تعذّر قراءة الملف.');
    }
    final dot = displayName.lastIndexOf('.');
    final ext = dot < 0 ? '' : displayName.substring(dot + 1).toLowerCase();

    if (_imageExt.contains(ext)) {
      final saved = await _saveResized(await File(path).readAsBytes());
      return saved == null
          ? const FileAttachmentResult(error: 'تعذّر فتح الصورة.')
          : FileAttachmentResult(imagePath: saved);
    }
    if (_textExt.contains(ext)) {
      var text = utf8.decode(
        await File(path).readAsBytes(),
        allowMalformed: true,
      );
      if (text.length > maxTextChars) {
        text = '${text.substring(0, maxTextChars)}\n...(تم اقتطاع باقي الملف)';
      }
      return FileAttachmentResult(text: text);
    }
    return const FileAttachmentResult(
      error: 'نوع الملف غير مدعوم. المدعوم: الصور وملفات النص (txt, md, json, csv ...).',
    );
  }

  /// لقطة للشاشة الحالية عبر خدمة إمكانية الوصول (أندرويد 11 فأعلى).
  Future<String?> screenshot() async {
    final raw = await ScreenAutomationService().takeScreenshot();
    if (raw == null || raw.isEmpty) return null;
    final comma = raw.indexOf('base64,');
    final b64 = comma >= 0 ? raw.substring(comma + 7) : raw;
    try {
      return _saveResized(base64Decode(b64.trim()));
    } catch (_) {
      return null;
    }
  }
}
