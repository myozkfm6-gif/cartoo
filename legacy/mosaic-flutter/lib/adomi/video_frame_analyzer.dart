import 'dart:io';
import 'package:flutter/services.dart';
import '../services/ai_service.dart';

class VideoAnalysisResult {
  final String? summary;
  final String? error;
  const VideoAnalysisResult({this.summary, this.error});
}

/// تحليل فيديو بأخذ بضعة إطارات فقط (وليس الفيديو كاملاً) وتحليلها واحداً بعد الآخر.
class VideoFrameAnalyzer {
  static const MethodChannel _channel = MethodChannel(
    'com.privateagent/accessibility',
  );
  static const int maxVideoBytes = 300 * 1024 * 1024;

  final AiService ai;
  VideoFrameAnalyzer(this.ai);

  Future<VideoAnalysisResult> analyze(
    String videoPath, {
    required int frames,
    required int maxSide,
    void Function(String message)? onProgress,
    bool Function()? isCancelled,
  }) async {
    final file = File(videoPath);
    if (!await file.exists()) {
      return const VideoAnalysisResult(error: 'ملف الفيديو غير موجود.');
    }
    if (await file.length() > maxVideoBytes) {
      return const VideoAnalysisResult(
        error: 'الفيديو كبير جداً (الحد 300 MB). اختر مقطعاً أقصر.',
      );
    }

    onProgress?.call('جارٍ استخراج $frames إطارات من الفيديو...');
    Map<String, dynamic>? extracted;
    try {
      extracted = await _channel.invokeMapMethod<String, dynamic>(
        'extractVideoFrames',
        {'path': videoPath, 'count': frames, 'maxSide': maxSide},
      );
    } catch (e) {
      return VideoAnalysisResult(error: 'تعذّر قراءة الفيديو: $e');
    }
    final list = (extracted?['frames'] as List<dynamic>?) ?? const <dynamic>[];
    if (list.isEmpty) {
      return const VideoAnalysisResult(error: 'لم أستطع استخراج إطارات من هذا الفيديو.');
    }
    final durationMs = (extracted?['durationMs'] as num?)?.toInt() ?? 0;

    final notes = <String>[];
    var index = 0;
    for (final item in list) {
      index++;
      if (isCancelled?.call() == true) {
        return const VideoAnalysisResult(error: 'تم إلغاء تحليل الفيديو.');
      }
      final path = (item as Map)['path'] as String;
      final seconds = (((item['timeMs'] as num?) ?? 0) / 1000).round();
      onProgress?.call('تحليل الإطار $index من ${list.length}...');
      try {
        final desc = await ai.completeOnce(
          system:
              'You describe ONE video frame. Reply in Arabic, 2 short lines: '
              'characters, action, setting, main colors. Describe only what is visible.',
          user: 'صف هذا الإطار (الثانية $seconds).',
          imagePaths: [path],
          maxTokens: 160,
          temperature: 0.2,
        );
        notes.add('الثانية $seconds: ${desc.trim()}');
      } catch (e) {
        notes.add('الثانية $seconds: تعذّر تحليل الإطار.');
      } finally {
        try {
          await File(path).delete();
        } catch (_) {}
      }
    }

    onProgress?.call('جارٍ تلخيص الفيديو...');
    String summary;
    try {
      summary = await ai.completeOnce(
        system:
            'You summarize a video using ONLY the per-frame notes provided. '
            'Reply in Arabic in a few short lines. Do not invent events between frames.',
        user: notes.join('\n'),
        maxTokens: 300,
        temperature: 0.3,
      );
    } catch (_) {
      summary = notes.join('\n');
    }
    final totalSec = (durationMs / 1000).round();
    return VideoAnalysisResult(
      summary:
          '$summary\n\nملاحظة: حلّلتُ ${list.length} إطارات مختارة فقط من فيديو مدته ~$totalSec ثانية، وليس الفيديو كاملاً.',
    );
  }
}
