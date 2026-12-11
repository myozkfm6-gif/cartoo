import 'dart:async';
import 'package:flutter/widgets.dart';
import '../local_ai/local_engine.dart';
import '../services/ai_service.dart';
import '../services/attachment_service.dart';
import 'adomi_personality.dart';
import 'adomi_settings.dart';
import 'diagnostics.dart';
import 'memory_store.dart';
import 'resource_guard.dart';
import 'task_queue.dart';

/// قلب Adomi: يطبّق الشخصية والذاكرة وحدود الأداء، ويفرّغ النموذج عند الخمول
/// أو عند ذهاب التطبيق إلى الخلفية.
class AdomiCore {
  static AppLifecycleListener? _lifecycle;
  static Timer? _idleTimer;
  static Timer? _backgroundTimer;

  static Future<void> init() async {
    await refreshPrompt();
    await applyProfile();
    _lifecycle ??= AppLifecycleListener(
      onPause: _onBackground,
      onResume: _onForeground,
    );
    Diagnostics.log('تم تشغيل Adomi');
  }

  /// يعيد بناء تعليمات المحادثة من الشخصية + الذاكرة المحفوظة.
  static Future<void> refreshPrompt() async {
    final personality = await PersonalityStore.load();
    final memory = await MemoryStore.promptLines();
    AiService.chatPromptOverride = personality.buildChatPrompt(
      memoryLines: memory,
    );
  }

  /// يطبّق حدود مستوى الأداء على المحادثة والصور.
  static Future<PerformanceProfile> applyProfile() async {
    final profile = await ResourceGuard.effectiveProfile();
    AiService.localHistoryLimit = profile.historyMessages;
    AiService.localOutputTokenCap = profile.maxOutputTokens;
    AttachmentService.maxSide = profile.imageMaxSide;
    return profile;
  }

  /// يُستدعى بعد كل استخدام للنموذج المحلي لإعادة مؤقت الخمول.
  static Future<void> touch() async {
    final profile = await applyProfile();
    _idleTimer?.cancel();
    _idleTimer = Timer(Duration(minutes: profile.idleMinutes), _unloadIfIdle);
  }

  static Future<void> _unloadIfIdle() async {
    if (TaskQueue.instance.isBusy) {
      await touch();
      return;
    }
    if (await LocalEngine.isHealthy()) {
      await LocalEngine.stop();
      Diagnostics.log('أُفرغ النموذج من الذاكرة بسبب الخمول');
    }
  }

  static void _onBackground() {
    _backgroundTimer?.cancel();
    _backgroundTimer = Timer(const Duration(seconds: 60), () async {
      if (TaskQueue.instance.isBusy) return;
      if (await LocalEngine.isHealthy()) {
        await LocalEngine.stop();
        Diagnostics.log('أُفرغ النموذج لأن التطبيق في الخلفية');
      }
    });
  }

  static void _onForeground() {
    _backgroundTimer?.cancel();
  }
}
