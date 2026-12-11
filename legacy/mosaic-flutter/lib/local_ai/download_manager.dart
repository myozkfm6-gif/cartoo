import 'dart:async';
import 'dart:io';
import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import '../adomi/adomi_settings.dart';
import '../services/device_info_service.dart';
import 'hf_client.dart';
import 'model_store.dart';

enum DlState {
  idle,
  downloading,
  paused,
  interrupted,
  verifying,
  completed,
  failed,
}

class DlTask {
  final String repo;
  final RemoteFile file;
  DlState state = DlState.idle;
  int received = 0;
  double speedBps = 0;
  String? error;
  bool verified = false;

  bool _stop = false;
  http.Client? _client;

  DlTask(this.repo, this.file);

  String get key => '$repo|${file.name}';

  double get progress =>
      file.size <= 0 ? 0.0 : (received / file.size).clamp(0.0, 1.0).toDouble();

  bool get isBusy =>
      state == DlState.downloading || state == DlState.verifying;
}

class _FatalDownloadError implements Exception {
  final String message;
  _FatalDownloadError(this.message);
  @override
  String toString() => message;
}

/// مدير تنزيل مباشر من Hugging Face إلى مساحة التطبيق:
/// استكمال بعد الإيقاف أو الانقطاع (Range)، نسبة التقدم، والتحقق بـ SHA-256.
class DownloadManager extends ChangeNotifier {
  DownloadManager._();
  static final DownloadManager instance = DownloadManager._();

  final Map<String, DlTask> _tasks = {};

  DlTask? taskFor(String repo, RemoteFile file) => _tasks['$repo|${file.name}'];

  /// ينشئ المهمة ويقرأ حالتها من القرص (مكتمل / غير مكتمل / جديد).
  Future<DlTask> prepare(String repo, RemoteFile file) async {
    final key = '$repo|${file.name}';
    final existing = _tasks[key];
    if (existing != null) return existing;

    final task = DlTask(repo, file);
    final path = await ModelStore.filePath(repo, file.name);
    final done = File(path);
    final part = File('$path.part');
    if (await done.exists() && await done.length() == file.size) {
      task.state = DlState.completed;
      task.received = file.size;
      task.verified = await File('$path.verified').exists();
    } else if (await part.exists()) {
      task.received = await part.length();
      task.state = DlState.paused;
    }
    _tasks[key] = task;
    notifyListeners();
    return task;
  }

  void start(DlTask task) {
    if (task.isBusy) return;
    task._stop = false;
    task.error = null;
    task.state = DlState.downloading;
    notifyListeners();
    unawaited(_run(task));
  }

  void pause(DlTask task) {
    if (task.state != DlState.downloading) return;
    task._stop = true;
    task._client?.close();
  }

  Future<void> deleteTask(DlTask task) async {
    if (task.state == DlState.downloading) {
      task._stop = true;
      task._client?.close();
      await Future.delayed(const Duration(milliseconds: 300));
    }
    await ModelStore.deleteFile(task.repo, task.file.name);
    task.received = 0;
    task.speedBps = 0;
    task.verified = false;
    task.error = null;
    task.state = DlState.idle;
    notifyListeners();
  }

  Future<void> _run(DlTask task) async {
    var attempts = 0;
    while (true) {
      try {
        await _downloadOnce(task);
        break;
      } on _FatalDownloadError catch (e) {
        task.state = DlState.failed;
        task.error = e.message;
        notifyListeners();
        return;
      } catch (e) {
        if (task._stop) {
          task.state = DlState.paused;
          task.speedBps = 0;
          notifyListeners();
          return;
        }
        attempts++;
        if (attempts >= 4) {
          task.state = DlState.interrupted;
          task.speedBps = 0;
          task.error = 'انقطع التنزيل. تحقق من الإنترنت ثم اضغط «استكمال».';
          notifyListeners();
          return;
        }
        task.error = 'انقطع الاتصال، إعادة المحاولة ($attempts/3)...';
        notifyListeners();
        await Future.delayed(Duration(seconds: 3 * attempts));
        if (task._stop) {
          task.state = DlState.paused;
          notifyListeners();
          return;
        }
      }
    }
    await verify(task);
  }

  Future<void> _downloadOnce(DlTask task) async {
    final path = await ModelStore.filePath(task.repo, task.file.name);
    final part = File('$path.part');
    var existing = await part.exists() ? await part.length() : 0;
    if (existing > task.file.size) {
      await part.delete();
      existing = 0;
    }

    // فحص المساحة قبل التنزيل.
    final stats = await DeviceInfoService().getStats();
    if (stats != null && await AdomiSettings.getWifiOnly() && !stats.isWifi) {
      throw _FatalDownloadError(
        'التنزيل مقيّد بشبكة Wi-Fi فقط وأنت غير متصل بها. يمكنك تغيير ذلك من إعدادات Adomi.',
      );
    }
    final needed = task.file.size - existing;
    if (stats != null && stats.storageFree < needed + 100 * 1024 * 1024) {
      throw _FatalDownloadError(
        'مساحة التخزين غير كافية. المطلوب ${DeviceInfoService.formatBytes(needed)} '
        'والمتوفر ${DeviceInfoService.formatBytes(stats.storageFree)}.',
      );
    }

    final client = http.Client();
    task._client = client;
    IOSink? sink;
    try {
      var uri = HfClient.resolveUri(task.repo, task.file.name);
      http.StreamedResponse? response;
      for (var hop = 0; hop < 6; hop++) {
        final request = http.Request('GET', uri);
        request.followRedirects = false;
        if (existing > 0) {
          request.headers['Range'] = 'bytes=$existing-';
        }
        final r = await client.send(request).timeout(
              const Duration(seconds: 30),
            );
        if (const [301, 302, 303, 307, 308].contains(r.statusCode)) {
          final location = r.headers['location'];
          await r.stream.drain<void>();
          if (location == null) {
            throw Exception('تحويل بدون عنوان وجهة.');
          }
          uri = uri.resolve(location);
          continue;
        }
        response = r;
        break;
      }
      if (response == null) {
        throw Exception('تحويلات كثيرة أثناء التنزيل.');
      }

      if (response.statusCode == 416) {
        if (await part.exists()) {
          await part.delete();
        }
        throw Exception('تعذّر الاستكمال، سيُعاد التنزيل من البداية.');
      }
      if (response.statusCode == 401 || response.statusCode == 403) {
        throw _FatalDownloadError(
          'هذا الملف يحتاج إذن وصول من Hugging Face ولا يمكن تنزيله مباشرة.',
        );
      }
      if (response.statusCode != 200 && response.statusCode != 206) {
        throw Exception('رد غير متوقع من الخادم (${response.statusCode}).');
      }

      var append = existing > 0 && response.statusCode == 206;
      if (!append) {
        existing = 0; // الخادم تجاهل Range، نبدأ من الصفر.
      }
      sink = part.openWrite(mode: append ? FileMode.append : FileMode.write);

      var received = existing;
      var windowBytes = 0;
      var windowStart = DateTime.now();
      var lastNotify = DateTime.now();
      task.received = received;

      await for (final chunk in response.stream.timeout(
        const Duration(seconds: 25),
      )) {
        if (task._stop) break;
        sink.add(chunk);
        received += chunk.length;
        windowBytes += chunk.length;
        task.received = received;
        final now = DateTime.now();
        final elapsedMs = now.difference(windowStart).inMilliseconds;
        if (elapsedMs >= 1000) {
          task.speedBps = windowBytes * 1000 / elapsedMs;
          windowBytes = 0;
          windowStart = now;
        }
        if (now.difference(lastNotify).inMilliseconds >= 300) {
          lastNotify = now;
          notifyListeners();
        }
      }
      await sink.flush();
      await sink.close();
      sink = null;

      if (task._stop) {
        throw Exception('paused');
      }
      if (received != task.file.size) {
        throw Exception('الملف غير مكتمل.');
      }

      final done = File(path);
      if (await done.exists()) {
        await done.delete();
      }
      await part.rename(path);
      task.received = task.file.size;
      task.speedBps = 0;
      notifyListeners();
    } finally {
      if (sink != null) {
        try {
          await sink.close();
        } catch (_) {}
      }
      client.close();
      task._client = null;
    }
  }

  /// التحقق من سلامة الملف: الحجم + SHA-256 (إن وفّره Hugging Face).
  Future<void> verify(DlTask task) async {
    task.state = DlState.verifying;
    task.error = null;
    notifyListeners();
    try {
      final path = await ModelStore.filePath(task.repo, task.file.name);
      final file = File(path);
      if (!await file.exists() || await file.length() != task.file.size) {
        throw Exception('حجم الملف لا يطابق المتوقع.');
      }
      final expected = task.file.sha256;
      if (expected != null && expected.isNotEmpty) {
        final digest = await sha256.bind(file.openRead()).first;
        if (digest.toString().toLowerCase() != expected.toLowerCase()) {
          await ModelStore.deleteFile(task.repo, task.file.name);
          task.received = 0;
          task.verified = false;
          task.state = DlState.failed;
          task.error =
              'فشل التحقق من سلامة الملف (SHA-256) وتم حذفه. أعد التنزيل.';
          notifyListeners();
          return;
        }
      }
      await File('$path.verified').writeAsString(expected ?? 'size-only');
      task.verified = true;
      task.state = DlState.completed;
      task.error = null;
    } catch (e) {
      task.state = DlState.failed;
      task.error = 'تعذّر التحقق من الملف: $e';
    }
    notifyListeners();
  }
}
