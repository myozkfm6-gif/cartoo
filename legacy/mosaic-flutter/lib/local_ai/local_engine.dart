import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'package:flutter/services.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';
import '../adomi/adomi_core.dart';
import '../adomi/diagnostics.dart';
import '../adomi/resource_guard.dart';
import '../services/ai_service.dart';

/// النموذج المحلي الذي اختاره المستخدم ليكون نشطاً.
class ActiveLocalModel {
  final String repo;
  final String name;
  final String modelPath;
  final String? mmprojPath;

  const ActiveLocalModel({
    required this.repo,
    required this.name,
    required this.modelPath,
    this.mmprojPath,
  });

  Map<String, dynamic> toJson() => {
        'repo': repo,
        'name': name,
        'modelPath': modelPath,
        'mmprojPath': mmprojPath,
      };

  factory ActiveLocalModel.fromJson(Map<String, dynamic> json) {
    return ActiveLocalModel(
      repo: json['repo'] as String,
      name: json['name'] as String,
      modelPath: json['modelPath'] as String,
      mmprojPath: json['mmprojPath'] as String?,
    );
  }
}

/// يدير محرك llama.cpp المحلي (llama-server) ويربطه بنظام المحادثة الحالي
/// عبر واجهة OpenAI المتوافقة على 127.0.0.1.
class LocalEngine {
  static const MethodChannel _channel = MethodChannel(
    'com.privateagent/accessibility',
  );
  static const int port = 8080;
  static const String baseUrl = 'http://127.0.0.1:$port/v1';
  static const String _activeKey = 'local_active_model';
  static const String _ctxKey = 'local_context_size';

  static bool isLocalBaseUrl(String url) {
    final host = Uri.tryParse(url.trim())?.host ?? '';
    return host == '127.0.0.1' || host == 'localhost';
  }

  static Future<ActiveLocalModel?> getActive() async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(_activeKey);
    if (raw == null) return null;
    try {
      return ActiveLocalModel.fromJson(
        jsonDecode(raw) as Map<String, dynamic>,
      );
    } catch (_) {
      return null;
    }
  }

  static Future<void> setActive(ActiveLocalModel model) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_activeKey, jsonEncode(model.toJson()));
  }

  static Future<void> clearActive() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_activeKey);
  }

  static Future<int> getContextSize() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getInt(_ctxKey) ?? 4096;
  }

  static Future<void> setContextSize(int size) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setInt(_ctxKey, size);
  }

  static Future<Map<String, dynamic>> status() async {
    try {
      final map = await _channel.invokeMapMethod<String, dynamic>('llamaStatus');
      return map ?? <String, dynamic>{};
    } catch (_) {
      return <String, dynamic>{};
    }
  }

  static Future<bool> isHealthy() async {
    try {
      final r = await http
          .get(Uri.parse('http://127.0.0.1:$port/health'))
          .timeout(const Duration(seconds: 2));
      return r.statusCode == 200;
    } catch (_) {
      return false;
    }
  }

  static Future<void> stop() async {
    try {
      await _channel.invokeMethod<bool>('llamaStop');
    } catch (_) {}
  }

  /// يشغّل النموذج النشط ويبقى منتظراً حتى يجهز. يعيد null عند النجاح.
  static Future<String?> ensureRunning({
    void Function(String message)? onStatus,
  }) async {
    if (await isHealthy()) return null;

    final active = await getActive();
    if (active == null) {
      return 'لا يوجد نموذج محلي نشط. اختر نموذجاً من مدير النماذج.';
    }

    final st = await status();
    if (st['binary'] == false) {
      return 'محرك llama.cpp غير مضمّن في هذا الإصدار من التطبيق.';
    }

    if (st['running'] != true) {
      final verdict = await ResourceGuard.checkBeforeHeavyTask();
      if (!verdict.ok) {
        Diagnostics.log('رُفض تحميل النموذج: ${verdict.message}');
        return verdict.message;
      }
      onStatus?.call('جارٍ تشغيل المحرك المحلي...');
      final profile = await ResourceGuard.effectiveProfile();
      final cores = (Platform.numberOfProcessors / 2).ceil();
      final threads = cores < 2 ? 2 : (cores > profile.maxThreads ? profile.maxThreads : cores);
      String? error;
      try {
        error = await _channel.invokeMethod<String>('llamaStart', {
          'modelPath': active.modelPath,
          'mmprojPath': active.mmprojPath,
          'contextSize': profile.contextSize,
          'threads': threads,
          'port': port,
        });
      } catch (e) {
        error = 'تعذّر تشغيل المحرك: $e';
      }
      if (error != null) return error;
    }

    onStatus?.call('جارٍ تحميل النموذج في الذاكرة (قد يستغرق دقيقة أو أكثر)...');
    final deadline = DateTime.now().add(const Duration(minutes: 5));
    while (DateTime.now().isBefore(deadline)) {
      if (await isHealthy()) {
        Diagnostics.log('تم تحميل النموذج: ${active.name}');
        await AdomiCore.touch();
        return null;
      }
      final s = await status();
      if (s['running'] != true) {
        final log = (s['log'] as String? ?? '').trim();
        final tail = log.length > 400 ? log.substring(log.length - 400) : log;
        return 'توقف المحرك أثناء التحميل. غالباً الذاكرة غير كافية لهذا النموذج.\n$tail';
      }
      await Future.delayed(const Duration(seconds: 2));
    }
    return 'انتهت مهلة تحميل النموذج.';
  }

  /// يضبط نظام المحادثة ليستخدم المحرك المحلي (يعمل للمحادثة ووضع التنفيذ).
  static Future<void> useAsProvider(AiService ai) async {
    await ai.saveSettings(apiKey: 'local', baseUrl: baseUrl, model: 'local');
  }

  static const String _answeredKey = 'local_answered_repos';
  static const String _cloudBackupKey = 'cloud_backup';

  /// المستودعات التي أجاب نموذجها فعلاً على هذا الجهاز.
  static Future<Set<String>> answeredRepos() async {
    final prefs = await SharedPreferences.getInstance();
    return (prefs.getStringList(_answeredKey) ?? <String>[]).toSet();
  }

  static Future<void> markAnswered() async {
    final active = await getActive();
    if (active == null) return;
    final prefs = await SharedPreferences.getInstance();
    final list = (prefs.getStringList(_answeredKey) ?? <String>[]).toSet();
    if (list.add(active.repo)) {
      await prefs.setStringList(_answeredKey, list.toList());
    }
  }

  /// تبديل إلى المحرك المحلي مع حفظ إعدادات المزود السحابي الحالية.
  static Future<void> switchToLocal(AiService ai) async {
    if (!isLocalBaseUrl(ai.baseUrl)) {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString(
        _cloudBackupKey,
        jsonEncode({
          'apiKey': ai.apiKey,
          'baseUrl': ai.baseUrl,
          'model': ai.model,
        }),
      );
    }
    await useAsProvider(ai);
  }

  /// الرجوع للمزود السحابي المحفوظ. يعيد false إن لم يوجد إعداد محفوظ.
  static Future<bool> switchToOnline(AiService ai) async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(_cloudBackupKey);
    if (raw == null) return false;
    try {
      final m = jsonDecode(raw) as Map<String, dynamic>;
      await ai.saveSettings(
        apiKey: (m['apiKey'] as String?) ?? '',
        baseUrl: m['baseUrl'] as String?,
        model: m['model'] as String?,
      );
      return true;
    } catch (_) {
      return false;
    }
  }
}
