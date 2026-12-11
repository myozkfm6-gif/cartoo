import 'dart:io';
import 'dart:async';
import 'dart:convert';
import 'dart:developer' as developer;
import 'dart:ui' hide Image;
import 'package:flutter/material.dart';
import '../models/chat_message.dart';
import '../services/ai_service.dart';
import '../services/action_handler.dart';
import '../services/app_launcher_service.dart';
import '../services/ibispaint_flow_service.dart';
import '../services/attachment_service.dart';
import '../services/drawing_service.dart';
import '../local_ai/local_engine.dart';
import '../adomi/adomi_core.dart';
import '../adomi/adomi_settings.dart';
import '../adomi/memory_store.dart';
import '../adomi/resource_guard.dart';
import '../adomi/task_queue.dart';
import '../adomi/tool_router.dart';
import '../adomi/video_frame_analyzer.dart';
import '../models/agent_action.dart';
import '../services/voice_service.dart';
import '../widgets/message_bubble.dart';
import '../services/telegram_service.dart';
import '../services/chat_history_service.dart';
import '../services/notification_service.dart';
import 'settings_screen.dart';
import 'task_history_screen.dart';
import 'package:flutter_overlay_window/flutter_overlay_window.dart';
import '../main.dart';
import '../config/feature_flags.dart';
import '../theme/mosaic_palette.dart';

class _HomeBody extends StatefulWidget {
  const _HomeBody({super.key});

  @override
  State<_HomeBody> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<_HomeBody> with WidgetsBindingObserver {
  final TextEditingController _textController = TextEditingController();
  final ScrollController _scrollController = ScrollController();
  final AiService _aiService = AiService();
  final ActionHandler _actionHandler = ActionHandler();
  final VoiceService _voiceService = VoiceService();
  final NotificationService _notificationService = NotificationService();
  late final TelegramService _telegramService;

  final List<ChatMessage> _messages = [];
  final AttachmentService _attachments = AttachmentService();
  final List<String> _pendingImages = [];
  String? _pendingFileText;
  String? _pendingVideo;
  bool _isLoading = false;
  bool _isListening = false;

  // Custom switch state: 'chat' or 'agent'
  String _mode = 'chat';

  // Chat Session state tracking
  String _sessionId = DateTime.now().millisecondsSinceEpoch.toString();
  String _sessionTitle = '';

  AppLifecycleState _appLifecycleState = AppLifecycleState.resumed;
  Timer? _overlayHistoryTimer;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _telegramService = TelegramService(_actionHandler, _aiService);
    _initServices();
    _startOverlayHistorySync();
    // Register as the handler for overlay bubble tasks
    onOverlayTask = (task) => _sendMessage(task);
  }

  Future<void> _initServices() async {
    await _aiService.init();
    await _notificationService.requestPermission();
    await _voiceService.init();
    await _telegramService.init();
    await _actionHandler.shizuku.checkAvailability();

    if (mounted) {
      setState(() {});
    }
  }

  Future<void> _saveSession() async {
    if (_messages.isEmpty) return;

    // Set first user message as session title if not set
    if (_sessionTitle.isEmpty) {
      final firstUserMsg = _messages.firstWhere(
        (m) => m.isUser,
        orElse: () => ChatMessage(role: 'user', content: 'محادثة جديدة'),
      );
      _sessionTitle = firstUserMsg.content.length > 28
          ? '${firstUserMsg.content.substring(0, 25)}...'
          : firstUserMsg.content;
    }

    final session = ChatSession(
      id: _sessionId,
      title: _sessionTitle,
      timestamp: DateTime.now(),
      messages: _messages.map((m) => m.toJson()).toList(),
    );

    await ChatHistoryService.saveSession(session);
  }

  Future<void> _sendMessage(String text) async {
    final images = List<String>.from(_pendingImages);
    final fileText = _pendingFileText;
    final video = _pendingVideo;
    if (text.trim().isEmpty && images.isEmpty && fileText == null && video == null) {
      return;
    }
    if (video != null) {
      await _analyzeVideoAttachment(video, text.trim());
      return;
    }
    if (images.isNotEmpty &&
        !LocalEngine.isLocalBaseUrl(_aiService.baseUrl) &&
        !await _confirmOnlineImages()) {
      return;
    }
    if (text.trim().isEmpty) {
      text = images.isNotEmpty
          ? 'حلّل هذه الصورة وناقشني فيها.'
          : 'اقرأ هذا الملف ولخّصه لي.';
    }
    final modelText = fileText == null
        ? text.trim()
        : '${text.trim()}\n\n--- محتوى الملف المرفق ---\n$fileText';

    final userMessage = ChatMessage(
      role: 'user',
      content: text.trim(),
      imagePaths: images,
    );
    setState(() {
      _messages.add(userMessage);
      _isLoading = true;
      _pendingImages.clear();
      _pendingFileText = null;
    });
    _updateOverlayState();
    _textController.clear();
    _scrollToBottom();
    await _saveSession();

    // Add empty placeholder assistant message for streaming
    final assistantMessage = ChatMessage(role: 'assistant', content: '');
    setState(() {
      _messages.add(assistantMessage);
    });
    final assistantIndex = _messages.length - 1;

    try {
      final isAgent = _mode == 'agent';

      // «تذكّر: ...» يحفظ في ذاكرة Adomi بموافقة المستخدم الصريحة.
      final remember = MemoryStore.extractRememberCommand(text);
      if (remember != null) {
        final error = await MemoryStore.add('preferences', remember);
        if (error == null) {
          await AdomiCore.refreshPrompt();
        }
        if (mounted) {
          setState(() {
            _messages[assistantIndex] = ChatMessage(
              role: 'assistant',
              content: error ??
                  'حفظتها بالذاكرة: «$remember». تكدر تعدّلها أو تحذفها من إعدادات Adomi ← الذاكرة.',
            );
          });
        }
        await _saveSession();
        return;
      }

      // «ابدأ الرسم»: يحفظ النقاش كخطة ثم يرسم في إيبيس باينت.
      if (DrawingService.isStartDrawing(text)) {
        setState(() {
          _messages.removeAt(assistantIndex);
        });
        await _startDrawingFromConversation();
        return;
      }

      // Fast path: new canvas flow (open, gallery, +, 2048x2048, circle).
      if (isAgent && IbisPaintFlowService.isNewCanvasRequest(text)) {
        setState(() {
          _messages.removeAt(assistantIndex);
        });
        await _runLocalAction(
          AgentAction(
            action: 'ibispaint_new_canvas',
            params: {'draw_circle': IbisPaintFlowService.wantsCircle(text)},
            response: '',
          ),
          text,
        );
        return;
      }

      // Fast path: just opening ibisPaint needs no model call.
      if (isAgent && AppLauncherService.isIbisPaintOpenRequest(text)) {
        final opened = await _actionHandler.execute(
          AgentAction(action: 'open_ibispaint', params: {}, response: ''),
        );
        if (mounted) {
          setState(() {
            _messages.removeAt(assistantIndex);
            _messages.add(
              ChatMessage(
                role: 'assistant',
                content: opened.details ?? 'تم.',
                actionResult: opened,
              ),
            );
          });
        }
        await _saveSession();
        return;
      }

      final isLocalModel = LocalEngine.isLocalBaseUrl(_aiService.baseUrl);
      if (isLocalModel) {
        final engineError = await LocalEngine.ensureRunning(
          onStatus: (m) {
            if (mounted && assistantIndex < _messages.length) {
              setState(() {
                _messages[assistantIndex] = ChatMessage(
                  role: 'assistant',
                  content: '⏳ $m',
                );
              });
            }
          },
        );
        if (engineError != null) {
          throw Exception(engineError);
        }
        if (mounted && assistantIndex < _messages.length) {
          setState(() {
            _messages[assistantIndex] = ChatMessage(
              role: 'assistant',
              content: '',
            );
          });
        }
      }

      final waitSeconds = isLocalModel ? 600 : 90;
      final stream = _aiService
          .sendMessageStream(
            modelText,
            isAgentMode: isAgent,
            imagePaths: images,
          )
          .timeout(
            Duration(seconds: waitSeconds),
            onTimeout: (sink) {
              sink.addError(
                TimeoutException(
                  'لم يرد النموذج بنص ظاهر خلال $waitSeconds ثانية.',
                ),
              );
              sink.close();
            },
          );
      String accumulated = '';

      await for (final chunk in stream) {
        accumulated += chunk;
        if (mounted) {
          setState(() {
            _messages[assistantIndex] = ChatMessage(
              role: 'assistant',
              content: accumulated,
            );
          });
          _scrollToBottom();
        }
      }
      await _saveSession();

      // Check if it's an action
      final action = _aiService.parseAction(accumulated);

      if (action != null) {
        // If it's an action, we remove the raw JSON message from display
        setState(() {
          _messages.removeAt(assistantIndex);
        });

        final toolProblem = ToolRouter.validate(action);
        if (toolProblem != null) {
          setState(() {
            _messages.add(
              ChatMessage(role: 'assistant', content: '⚠️ $toolProblem'),
            );
          });
          await _saveSession();
          return;
        }
        if (ToolRouter.needsConfirmation(action) &&
            !await _confirmTool(action)) {
          setState(() {
            _messages.add(
              ChatMessage(role: 'assistant', content: 'تم إلغاء الأمر بناءً على طلبك.'),
            );
          });
          await _saveSession();
          return;
        }

        await _showTaskProgressOverlay('بدء المهمة: ${text.trim()}');

        // Execute the action (pass aiService for multi-step tasks)
        final result = await _actionHandler.execute(
          action,
          aiService: _aiService,
          onProgress: (msg) {
            developer.log('Task progress: $msg', name: 'PrivateAgent');
            _sendOverlayEvent('OVERLAY_PROGRESS', msg);
            if (mounted) {
              setState(() {
                _messages.add(
                  ChatMessage(role: 'assistant', content: '⏳ $msg'),
                );
              });
              _scrollToBottom();
            }
          },
        );

        setState(() {
          _messages.add(
            ChatMessage(
              role: 'assistant',
              content: result.success
                  ? (action.response.isNotEmpty
                        ? action.response
                        : (result.details ?? 'تم.'))
                  : (action.response.isNotEmpty
                        ? '${action.response}\n\n⚠️ ${result.details}'
                        : '⚠️ ${result.details}'),
              actionResult: result,
            ),
          );
        });
        _sendOverlayEvent(
          'OVERLAY_TASK_FINISHED',
          result.success
              ? (result.details ?? 'اكتملت المهمة.')
              : 'فشلت المهمة: ${result.details ?? 'خطأ غير معروف'}',
        );
        if (action.action != 'execute_task') {
          await _notificationService.showTaskCompleteNotification(
            result.success ? 'اكتملت المهمة' : 'فشلت المهمة',
            result.details ??
                (result.success
                    ? 'أنهى المساعد مهمته بنجاح.'
                    : 'تعذّر على المساعد إكمال المهمة.'),
          );
        }
        await _saveSession();
      } else {
        // Plain text response, we already rendered it, just speak it
        _voiceService.speak(accumulated);
        if (isLocalModel) {
          await LocalEngine.markAnswered();
          await AdomiCore.touch();
        }
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          if (_messages.isNotEmpty && _messages.length > assistantIndex) {
            _messages.removeAt(assistantIndex);
          }
          _messages.add(
            ChatMessage(
              role: 'assistant',
              content: 'خطأ: ${e.toString().replaceFirst('Exception: ', '')}',
            ),
          );
        });
      }
    } finally {
      if (mounted) {
        setState(() {
          _isLoading = false;
        });
        _scrollToBottom();
        _updateOverlayState();
      }
    }
  }

  Future<bool> _confirmOnlineImages() async {
    if (await AdomiSettings.getAllowOnlineImages()) return true;
    if (!mounted) return false;
    var remember = false;
    final ok = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => StatefulBuilder(
        builder: (context, setLocal) => AlertDialog(
          title: const Text('إرسال الصورة إلى خدمة خارجية'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'النموذج الحالي أونلاين (${_aiService.baseUrl}). '
                'سيتم إرسال الصورة المرفقة إلى هذه الخدمة. هل توافق؟',
                style: const TextStyle(height: 1.6),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: remember,
                onChanged: (v) => setLocal(() => remember = v ?? false),
                title: const Text('لا تسألني مرة ثانية'),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext, false),
              child: const Text('إلغاء'),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(dialogContext, true),
              child: const Text('موافق'),
            ),
          ],
        ),
      ),
    );
    if (ok == true && remember) {
      await AdomiSettings.setAllowOnlineImages(true);
    }
    return ok == true;
  }

  Future<bool> _confirmTool(AgentAction action) async {
    if (!mounted) return false;
    final ok = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('تأكيد الأمر'),
        content: Text(
          ToolRouter.confirmationText(action),
          style: const TextStyle(height: 1.6),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('إلغاء'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('موافق'),
          ),
        ],
      ),
    );
    return ok == true;
  }

  /// تحليل فيديو مرفق: إطارات قليلة فقط، واحداً بعد الآخر.
  Future<void> _analyzeVideoAttachment(String videoPath, String userText) async {
    final isLocalModel = LocalEngine.isLocalBaseUrl(_aiService.baseUrl);
    if (!isLocalModel && !await _confirmOnlineImages()) {
      return;
    }
    setState(() {
      _messages.add(
        ChatMessage(
          role: 'user',
          content: userText.isEmpty ? 'حلّل هذا الفيديو.' : userText,
        ),
      );
      _isLoading = true;
      _pendingVideo = null;
    });
    _scrollToBottom();

    void status(String text) {
      if (!mounted) return;
      setState(() {
        _messages.add(ChatMessage(role: 'assistant', content: '⏳ $text'));
      });
      _scrollToBottom();
    }

    try {
      if (isLocalModel) {
        final engineError = await LocalEngine.ensureRunning(
          onStatus: (m) => status(m),
        );
        if (engineError != null) {
          status('⚠️ $engineError');
          return;
        }
      }
      final profile = await ResourceGuard.effectiveProfile();
      final result = await TaskQueue.instance.run('video', (token) async {
        return VideoFrameAnalyzer(_aiService).analyze(
          videoPath,
          frames: profile.videoFrames,
          maxSide: profile.imageMaxSide,
          onProgress: status,
          isCancelled: () => token.isCancelled,
        );
      });
      if (mounted) {
        setState(() {
          _messages.add(
            ChatMessage(
              role: 'assistant',
              content: result.summary ?? '⚠️ ${result.error ?? 'تعذّر تحليل الفيديو.'}',
            ),
          );
        });
      }
      if (result.summary != null && isLocalModel) {
        await LocalEngine.markAnswered();
        await AdomiCore.touch();
      }
    } catch (e) {
      status('⚠️ تعذّر تحليل الفيديو: ${e.toString().replaceFirst('Exception: ', '')}');
    } finally {
      if (mounted) {
        setState(() => _isLoading = false);
      }
      await _saveSession();
    }
  }

  /// يحوّل نقاش المحادثة إلى خطة رسم، يحفظها، ثم يرسمها في إيبيس باينت.
  Future<void> _startDrawingFromConversation() async {
    final convo = _messages
        .where(
          (m) => m.content.trim().isNotEmpty && !m.content.startsWith('⏳'),
        )
        .toList();
    final userCount = convo.where((m) => m.isUser).length;
    final hasImage = convo.any((m) => m.imagePaths.isNotEmpty);
    if (userCount < 2 && !hasImage) {
      setState(() {
        _messages.add(
          ChatMessage(
            role: 'assistant',
            content:
                'ناقشني أولاً: صف لي الصورة المطلوبة أو أرسل صورة مرجعية، ثم اكتب «ابدأ الرسم».',
          ),
        );
      });
      await _saveSession();
      return;
    }

    final tail = convo.length > 14 ? convo.sublist(convo.length - 14) : convo;
    final transcript = tail
        .map((m) => '${m.isUser ? 'المستخدم' : 'المساعد'}: ${m.content}')
        .join('\n');
    String? reference;
    for (final m in tail.reversed) {
      if (m.imagePaths.isNotEmpty) {
        reference = m.imagePaths.last;
        break;
      }
    }
    final refs = reference == null ? <String>[] : <String>[reference];

    void showStatus(String text) {
      if (!mounted) return;
      setState(() {
        _messages.add(ChatMessage(role: 'assistant', content: text));
      });
      _scrollToBottom();
    }

    showStatus('⏳ جارٍ تحضير خطة الرسم من نقاشنا...');

    final isLocalModel = LocalEngine.isLocalBaseUrl(_aiService.baseUrl);
    if (isLocalModel) {
      final engineError = await LocalEngine.ensureRunning(
        onStatus: (m) => showStatus('⏳ $m'),
      );
      if (engineError != null) {
        showStatus('⚠️ $engineError');
        await _saveSession();
        return;
      }
    }

    final planResult = await DrawingService(
      _aiService,
    ).createPlan(transcript: transcript, imagePaths: refs);
    final plan = planResult.plan;
    if (plan == null) {
      showStatus('⚠️ ${planResult.error ?? 'تعذّر إنشاء خطة الرسم.'}');
      await _saveSession();
      return;
    }

    await DrawingService.savePlan(
      plan: plan,
      transcript: transcript,
      imagePaths: refs,
    );
    // تحرير الذاكرة قبل فتح إيبيس باينت.
    if (isLocalModel) {
      await LocalEngine.stop();
    }

    showStatus(
      'تم حفظ خطة الرسم «${plan.title}» (${plan.shapes.length} عنصر). '
      'جارٍ فتح إيبيس باينت وبدء الرسم...',
    );
    await _runLocalAction(
      AgentAction(
        action: 'ibispaint_draw_plan',
        params: {'plan_json': jsonEncode(plan.toJson())},
        response: '',
      ),
      'ابدأ الرسم',
    );
  }

  Future<void> _showAttachSheet() async {
    final choice = await showModalBottomSheet<String>(
      context: context,
      builder: (sheetContext) => SafeArea(
        child: Wrap(
          children: [
            ListTile(
              leading: const Icon(Icons.photo_library_outlined),
              title: const Text('استيراد صورة من المعرض'),
              onTap: () => Navigator.pop(sheetContext, 'gallery'),
            ),
            ListTile(
              leading: const Icon(Icons.photo_camera_outlined),
              title: const Text('التقاط صورة بالكاميرا'),
              onTap: () => Navigator.pop(sheetContext, 'camera'),
            ),
            ListTile(
              leading: const Icon(Icons.insert_drive_file_outlined),
              title: const Text('إرفاق ملف (صورة أو نص)'),
              onTap: () => Navigator.pop(sheetContext, 'file'),
            ),
            ListTile(
              leading: const Icon(Icons.fit_screen_outlined),
              title: const Text('لقطة شاشة (بعد 5 ثوانٍ)'),
              onTap: () => Navigator.pop(sheetContext, 'screenshot'),
            ),
            ListTile(
              leading: const Icon(Icons.movie_outlined),
              title: const Text('فيديو (تحليل إطارات مختارة)'),
              onTap: () => Navigator.pop(sheetContext, 'video'),
            ),
          ],
        ),
      ),
    );
    if (choice == null || !mounted) return;

    String? imagePath;
    String? error;
    try {
      if (choice == 'gallery') {
        imagePath = await _attachments.fromGallery();
      } else if (choice == 'camera') {
        imagePath = await _attachments.fromCamera();
      } else if (choice == 'file') {
        final r = await _attachments.fromFile();
        imagePath = r.imagePath;
        error = r.error;
        if (r.text != null && mounted) {
          setState(() {
            _pendingFileText = '${_pendingFileText ?? ''}${r.text}\n';
          });
        }
      } else if (choice == 'video') {
        final v = await _attachments.pickVideo();
        if (v != null && mounted) {
          setState(() => _pendingVideo = v);
        }
      } else if (choice == 'screenshot') {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('سيتم التقاط الشاشة بعد 5 ثوانٍ، انتقل للشاشة المطلوبة.'),
          ),
        );
        await Future.delayed(const Duration(seconds: 5));
        imagePath = await _attachments.screenshot();
        if (imagePath == null) {
          error = 'تعذّر التقاط الشاشة. تأكد من تفعيل التحكم بالشاشة (أندرويد 11 فأعلى).';
        }
      }
    } catch (e) {
      error = 'تعذّر الإرفاق: $e';
    }
    if (!mounted) return;
    if (imagePath != null) {
      setState(() {
        // النموذج المحلي يحلل صورة واحدة في كل مرة لتوفير الذاكرة.
        if (LocalEngine.isLocalBaseUrl(_aiService.baseUrl)) {
          _pendingImages.clear();
        }
        _pendingImages.add(imagePath!);
      });
    }
    if (error != null) {
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(error)));
    }
  }

  Widget _buildPendingStrip() {
    return SizedBox(
      height: 80,
      child: ListView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.fromLTRB(16, 6, 16, 6),
        children: [
          if (_pendingFileText != null)
            Padding(
              padding: const EdgeInsetsDirectional.only(end: 8),
              child: Center(
                child: InputChip(
                  label: const Text('ملف نصي مرفق'),
                  onDeleted: () => setState(() => _pendingFileText = null),
                ),
              ),
            ),
          if (_pendingVideo != null)
            Padding(
              padding: const EdgeInsetsDirectional.only(end: 8),
              child: Center(
                child: InputChip(
                  avatar: const Icon(Icons.movie_outlined, size: 18),
                  label: const Text('فيديو مرفق'),
                  onDeleted: () => setState(() => _pendingVideo = null),
                ),
              ),
            ),
          for (final path in List<String>.from(_pendingImages))
            Stack(
              children: [
                Padding(
                  padding: const EdgeInsetsDirectional.only(end: 8),
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(12),
                    child: Image.file(
                      File(path),
                      width: 66,
                      height: 66,
                      fit: BoxFit.cover,
                    ),
                  ),
                ),
                PositionedDirectional(
                  top: 0,
                  start: 0,
                  child: InkWell(
                    onTap: () => setState(() => _pendingImages.remove(path)),
                    child: const CircleAvatar(
                      radius: 10,
                      child: Icon(Icons.close, size: 12),
                    ),
                  ),
                ),
              ],
            ),
        ],
      ),
    );
  }

  /// تنفيذ إجراء محلي ثابت (بدون نموذج) مع عرض التقدم في المحادثة.
  Future<void> _runLocalAction(AgentAction action, String userText) async {
    await _showTaskProgressOverlay('بدء المهمة: ${userText.trim()}');

    final result = await TaskQueue.instance.run(
      action.action,
      (token) => _actionHandler.execute(
        action,
        aiService: _aiService,
        onProgress: (msg) {
          developer.log('Task progress: $msg', name: 'PrivateAgent');
          _sendOverlayEvent('OVERLAY_PROGRESS', msg);
          if (mounted) {
            setState(() {
              _messages.add(ChatMessage(role: 'assistant', content: '⏳ $msg'));
            });
            _scrollToBottom();
          }
        },
      ),
    );

    if (!mounted) return;
    setState(() {
      _messages.add(
        ChatMessage(
          role: 'assistant',
          content: result.success
              ? (result.details ?? 'تم.')
              : '⚠️ ${result.details}',
          actionResult: result,
        ),
      );
    });
    _sendOverlayEvent(
      'OVERLAY_TASK_FINISHED',
      result.success
          ? (result.details ?? 'اكتملت المهمة.')
          : 'فشلت المهمة: ${result.details ?? 'خطأ غير معروف'}',
    );
    await _notificationService.showTaskCompleteNotification(
      result.success ? 'اكتملت المهمة' : 'فشلت المهمة',
      result.details ?? '',
    );
    await _saveSession();
  }

  Future<void> _showTaskProgressOverlay(String message) async {
    if (!FeatureFlags.floatingOverlayEnabled) return;
    if (!await FlutterOverlayWindow.isPermissionGranted()) return;

    // Never cover PrivateAgent itself. The lifecycle observer will create the
    // overlay after an automated action moves this app to the background.
    if (_appLifecycleState != AppLifecycleState.paused) return;

    if (!await FlutterOverlayWindow.isActive()) {
      await FlutterOverlayWindow.showOverlay(
        enableDrag: true,
        overlayTitle: 'استوديو موزاييك',
        overlayContent: 'جارٍ تنفيذ المهمة...',
        flag: OverlayFlag.focusPointer,
        alignment: OverlayAlignment.centerRight,
        visibility: NotificationVisibility.visibilitySecret,
        positionGravity: PositionGravity.auto,
        startPosition: const OverlayPosition(0, 200),
        width: 56,
        height: 56,
      );
      await Future<void>.delayed(const Duration(milliseconds: 300));
    }

    // Keep the overlay minimized during automation. The user can still tap the
    // bubble to open the full conversation whenever they choose.
    _sendOverlayEvent('OVERLAY_TASK_STARTED', message);
  }

  void _sendOverlayEvent(String type, String message) {
    if (!FeatureFlags.floatingOverlayEnabled) return;
    final safeMessage = message.replaceAll('|', ' ');
    unawaited(
      FlutterOverlayWindow.shareData(
        '$type|$safeMessage',
      ).timeout(const Duration(seconds: 2)).catchError((Object _) {}),
    );
  }

  Future<void> _sendOverlayHistorySnapshot() async {
    if (!FeatureFlags.floatingOverlayEnabled) return;
    final history = base64Encode(
      utf8.encode(
        jsonEncode(_messages.map((message) => message.toJson()).toList()),
      ),
    );
    try {
      await FlutterOverlayWindow.shareData(
        'OVERLAY_HISTORY|$history',
      ).timeout(const Duration(seconds: 2));
    } catch (_) {}
  }

  void _scrollToBottom() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_scrollController.hasClients) {
        _scrollController.animateTo(
          _scrollController.position.maxScrollExtent,
          duration: const Duration(milliseconds: 300),
          curve: Curves.easeOut,
        );
      }
    });
  }

  Future<void> _toggleVoice() async {
    if (_isListening) {
      await _voiceService.stopListening();
      setState(() => _isListening = false);
      return;
    }

    setState(() => _isListening = true);

    await _voiceService.startListening(
      onResult: (text) {
        _sendMessage(text);
      },
      onDone: () {
        if (mounted) {
          setState(() => _isListening = false);
        }
      },
    );
  }

  void _startNewChat() {
    setState(() {
      _sessionId = DateTime.now().millisecondsSinceEpoch.toString();
      _sessionTitle = '';
      _messages.clear();
      _aiService.clearHistory();
    });
  }

  void _loadChatSession(ChatSession session) {
    setState(() {
      _sessionId = session.id;
      _sessionTitle = session.title;
      _messages.clear();
      for (final m in session.messages) {
        _messages.add(ChatMessage.fromJson(m));
      }

      _aiService.clearHistory();
      for (final m in _messages) {
        if (m.actionResult != null) continue;
        _aiService.addHistoryMessage(m.role, m.content);
      }
    });
    _scrollToBottom();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _overlayHistoryTimer?.cancel();
    _textController.dispose();
    _scrollController.dispose();
    _voiceService.dispose();
    _telegramService.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    setState(() {
      _appLifecycleState = state;
    });
    if (state == AppLifecycleState.resumed) {
      _startOverlayHistorySync();
      unawaited(_handleAppForegrounded());
    } else {
      _overlayHistoryTimer?.cancel();
      _updateOverlayState();
    }
  }

  void _startOverlayHistorySync() {
    _overlayHistoryTimer?.cancel();
    if (!FeatureFlags.floatingOverlayEnabled) return;
    unawaited(_importOverlayChatHistory());
    _overlayHistoryTimer = Timer.periodic(const Duration(milliseconds: 500), (
      _,
    ) {
      if (_appLifecycleState == AppLifecycleState.resumed) {
        unawaited(_importOverlayChatHistory());
      }
    });
  }

  Future<void> _handleAppForegrounded() async {
    await _updateOverlayState();
    await _importOverlayChatHistory();
  }

  Future<void> _importOverlayChatHistory() async {
    if (!FeatureFlags.floatingOverlayEnabled) return;
    if (_importingOverlayHistory) return;
    _importingOverlayHistory = true;
    try {
      final handoff = await ChatHistoryService.consumeOverlayMessages();
      if (!mounted || handoff.isEmpty) return;

      final imported = handoff.map(ChatMessage.fromJson).toList();
      for (final message in imported) {
        if (message.actionResult == null) {
          _aiService.addHistoryMessage(message.role, message.content);
        }
      }
      setState(() {
        _messages.addAll(imported);
      });
      _scrollToBottom();
      await _saveSession();
    } finally {
      _importingOverlayHistory = false;
    }
  }

  int _overlayUpdateGeneration = 0;
  bool _importingOverlayHistory = false;

  Future<void> _updateOverlayState() async {
    if (!FeatureFlags.floatingOverlayEnabled) return;
    final generation = ++_overlayUpdateGeneration;
    final isBackground = _appLifecycleState == AppLifecycleState.paused;
    final shouldBeActive = isBackground;

    bool granted = await FlutterOverlayWindow.isPermissionGranted();
    if (!granted || generation != _overlayUpdateGeneration) return;

    bool active = await FlutterOverlayWindow.isActive();
    if (generation != _overlayUpdateGeneration) return;
    if (shouldBeActive && !active) {
      await Future.delayed(const Duration(milliseconds: 200));
      if (generation != _overlayUpdateGeneration) return;
      if (_appLifecycleState != AppLifecycleState.paused) return;
      if (await FlutterOverlayWindow.isActive()) return;
      await FlutterOverlayWindow.showOverlay(
        enableDrag: true,
        overlayTitle: "استوديو موزاييك",
        overlayContent: _isLoading
            ? "جارٍ تنفيذ المهمة..."
            : "المساعد العائم",
        flag: OverlayFlag.focusPointer,
        alignment: OverlayAlignment.centerRight,
        visibility: NotificationVisibility.visibilitySecret,
        positionGravity: PositionGravity.auto,
        startPosition: const OverlayPosition(0, 200),
        width: 56,
        height: 56,
      );
      if (_isLoading && _appLifecycleState == AppLifecycleState.paused) {
        // Give the overlay isolate time to attach its listener, then send the
        // full active conversation. A second snapshot makes cold starts
        // reliable without duplicating messages because the overlay replaces
        // its list atomically.
        await Future<void>.delayed(const Duration(milliseconds: 250));
        await _sendOverlayHistorySnapshot();
        await Future<void>.delayed(const Duration(milliseconds: 250));
        if (_isLoading && _appLifecycleState == AppLifecycleState.paused) {
          await _sendOverlayHistorySnapshot();
        }
      }
    } else if (shouldBeActive && active && _isLoading) {
      await _sendOverlayHistorySnapshot();
    } else if (!shouldBeActive && active) {
      try {
        await FlutterOverlayWindow.shareData(
          'OVERLAY_RESET|',
        ).timeout(const Duration(milliseconds: 150));
      } catch (_) {}
      await Future<void>.delayed(const Duration(milliseconds: 50));
      if (generation != _overlayUpdateGeneration) return;
      if (_appLifecycleState == AppLifecycleState.paused) return;
      await FlutterOverlayWindow.closeOverlay();
    }
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return Scaffold(
      backgroundColor: isDark
          ? const Color(0xFF0C0A15)
          : const Color(0xFFFFFFFF),
      appBar: AppBar(
        title: RichText(
          text: TextSpan(
            style: TextStyle(
              fontSize: 20,
              color: isDark ? Colors.white : MosaicColors.homeText,
            ),
            children: [
              TextSpan(
                text: 'استوديو ',
                style: TextStyle(
                  fontWeight: FontWeight.w900,
                  color: Theme.of(context).colorScheme.primary,
                ),
              ),
              const TextSpan(
                text: 'موزاييك',
                style: TextStyle(
                  fontWeight: FontWeight.w400,
                ),
              ),
            ],
          ),
        ),
        backgroundColor: Colors.transparent,
        scrolledUnderElevation: 0,
        leading: Builder(
          builder: (context) => IconButton(
            icon: const Icon(Icons.menu_rounded),
            tooltip: 'القائمة',
            onPressed: () => Scaffold.of(context).openDrawer(),
          ),
        ),
        actions: [
          IconButton(
            icon: const Icon(Icons.add_comment_outlined),
            tooltip: 'محادثة جديدة',
            onPressed: _isLoading ? null : _startNewChat,
          ),
          // Settings Action
          IconButton(
            icon: const Icon(Icons.settings_rounded),
            onPressed: () async {
              await Navigator.push(
                context,
                MaterialPageRoute(
                  builder: (_) => SettingsScreen(
                    aiService: _aiService,
                    shizukuService: _actionHandler.shizuku,
                    screenAutomationService: _actionHandler.screenAutomation,
                    telegramService: _telegramService,
                  ),
                ),
              );
              await _actionHandler.shizuku.checkAvailability();
              if (mounted) setState(() {});
            },
          ),
        ],
      ),
      drawer: _buildDrawer(context, isDark),
      body: Stack(
        children: [
          // Background mesh glows
          _buildBackgroundGlows(isDark),

          Positioned.fill(
            child: BackdropFilter(
              filter: ImageFilter.blur(sigmaX: 100, sigmaY: 100),
              child: Container(color: Colors.transparent),
            ),
          ),

          Column(
            children: [
              // Pill selector switcher
              _buildModeSelector(isDark),

              // API key warning banner
              if (!_aiService.isConfigured)
                Container(
                  margin: const EdgeInsets.symmetric(
                    horizontal: 16,
                    vertical: 8,
                  ),
                  padding: const EdgeInsets.symmetric(
                    horizontal: 16,
                    vertical: 10,
                  ),
                  decoration: BoxDecoration(
                    color: Colors.orangeAccent.withOpacity(0.15),
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(
                      color: Colors.orangeAccent.withOpacity(0.3),
                    ),
                  ),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.warning_amber_rounded,
                        color: Colors.orange,
                      ),
                      const SizedBox(width: 12),
                      const Expanded(
                        child: Text(
                          'لم يتم إعداد النموذج بعد. اضغط على الإعدادات لإضافة التفاصيل.',
                          style: TextStyle(
                            fontSize: 12.5,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                      TextButton(
                        onPressed: () async {
                          await Navigator.push(
                            context,
                            MaterialPageRoute(
                              builder: (_) => SettingsScreen(
                                aiService: _aiService,
                                shizukuService: _actionHandler.shizuku,
                                screenAutomationService:
                                    _actionHandler.screenAutomation,
                                telegramService: _telegramService,
                              ),
                            ),
                          );
                          if (mounted) setState(() {});
                        },
                        child: const Text('إعداد'),
                      ),
                    ],
                  ),
                ),

              // Chat content area
              Expanded(
                child: _messages.isEmpty
                    ? _buildEmptyState(isDark)
                    : ListView.builder(
                        controller: _scrollController,
                        physics: const BouncingScrollPhysics(),
                        padding: const EdgeInsets.symmetric(
                          horizontal: 16,
                          vertical: 8,
                        ),
                        itemCount: _messages.length,
                        itemBuilder: (context, index) {
                          return MessageBubble(message: _messages[index]);
                        },
                      ),
              ),

              // Think loading indicator
              if (_isLoading)
                Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 24,
                    vertical: 8,
                  ),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.start,
                    children: [
                      const SizedBox(
                        width: 14,
                        height: 14,
                        child: CircularProgressIndicator(
                          strokeWidth: 2,
                          valueColor: AlwaysStoppedAnimation<Color>(
                            MosaicColors.homeDark,
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Text(
                        'جارٍ التفكير...',
                        style: TextStyle(
                          fontSize: 12,
                          color: isDark
                              ? const Color(0xFF9E9BAC)
                              : const Color(0xFF6C6A7C),
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                      const SizedBox(width: 8),
                      TextButton.icon(
                        onPressed: () {
                          _actionHandler.cancelTask();
                          _aiService.cancelStream();
                          TaskQueue.instance.cancelCurrent();
                          setState(() {
                            _isLoading = false;
                          });
                        },
                        icon: const Icon(
                          Icons.stop_circle_rounded,
                          size: 16,
                          color: Colors.redAccent,
                        ),
                        label: const Text(
                          'إيقاف',
                          style: TextStyle(
                            color: Colors.redAccent,
                            fontSize: 12,
                            fontWeight: FontWeight.bold,
                          ),
                        ),
                        style: TextButton.styleFrom(
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                          minimumSize: Size.zero,
                          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                        ),
                      ),
                    ],
                  ),
                ),

              // Custom Input bar
              _buildInputBar(isDark),
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildDrawer(BuildContext context, bool isDark) {
    final drawerBg = isDark ? MosaicColors.drawerDarkBg : MosaicColors.drawerBg;
    final textStyle = TextStyle(
      color: isDark ? MosaicColors.drawerLight : MosaicColors.drawerDark,
      fontWeight: FontWeight.w600,
      fontSize: 13.5,
    );
    final headerStyle = TextStyle(
      color: isDark ? MosaicColors.drawerLight : MosaicColors.drawerDark,
      fontSize: 17,
      fontWeight: FontWeight.w900,
    );

    return Drawer(
      backgroundColor: drawerBg,
      child: Column(
        children: [
          // Drawer Header
          Container(
            padding: const EdgeInsets.only(
              top: 60,
              bottom: 20,
              left: 24,
              right: 24,
            ),
            alignment: AlignmentDirectional.centerStart,
            child: Row(
              children: [
                Icon(
                  Icons.smart_toy_rounded,
                  color: (isDark ? MosaicColors.drawerLight : MosaicColors.drawerDark),
                  size: 26,
                ),
                const SizedBox(width: 12),
                Text('استوديو موزاييك', style: headerStyle),
              ],
            ),
          ),

          // New Chat Button
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
            child: Container(
              width: double.infinity,
              decoration: BoxDecoration(
                color: (isDark ? MosaicColors.drawerLight : MosaicColors.drawerDark),
                borderRadius: BorderRadius.circular(16),
                boxShadow: [
                  BoxShadow(
                    color: Theme.of(
                      context,
                    ).colorScheme.primary.withOpacity(0.2),
                    blurRadius: 8,
                    offset: const Offset(0, 3),
                  ),
                ],
              ),
              child: Material(
                color: Colors.transparent,
                child: InkWell(
                  onTap: () {
                    Navigator.pop(context); // Close drawer
                    _startNewChat();
                  },
                  borderRadius: BorderRadius.circular(16),
                  child: const Padding(
                    padding: EdgeInsets.symmetric(vertical: 12),
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Icon(
                          Icons.add_comment_rounded,
                          color: Colors.white,
                          size: 16,
                        ),
                        const SizedBox(width: 8),
                        Text(
                          'محادثة جديدة',
                          style: TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.bold,
                            fontSize: 13.5,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),

          const Divider(indent: 16, endIndent: 16, height: 20),

          // Section CHAT HISTORY
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 6),
            child: Align(
              alignment: AlignmentDirectional.centerStart,
              child: Text(
                'سجل المحادثات',
                style: TextStyle(
                  fontSize: 10,
                  fontWeight: FontWeight.w800,
                  color: (isDark ? MosaicColors.drawerLight : MosaicColors.drawerDark),
                ),
              ),
            ),
          ),

          // Chat Sessions List
          Expanded(
            child: FutureBuilder<List<ChatSession>>(
              future: ChatHistoryService.loadSessions(),
              builder: (context, snapshot) {
                if (!snapshot.hasData || snapshot.data!.isEmpty) {
                  return Center(
                    child: Text(
                      'لا توجد محادثات سابقة',
                      style: TextStyle(
                        color: isDark ? Colors.grey[800] : Colors.grey[400],
                        fontSize: 12,
                      ),
                    ),
                  );
                }

                final sessions = snapshot.data!;
                return ListView.builder(
                  padding: const EdgeInsets.symmetric(horizontal: 8),
                  itemCount: sessions.length,
                  itemBuilder: (context, index) {
                    final session = sessions[index];
                    final isCurrent = session.id == _sessionId;

                    return Container(
                      margin: const EdgeInsets.symmetric(
                        vertical: 2,
                        horizontal: 8,
                      ),
                      decoration: BoxDecoration(
                        color: isCurrent
                            ? Theme.of(
                                context,
                              ).colorScheme.primary.withOpacity(0.08)
                            : Colors.transparent,
                        borderRadius: BorderRadius.circular(12),
                        border: isCurrent
                            ? Border.all(
                                color: Theme.of(
                                  context,
                                ).colorScheme.primary.withOpacity(0.15),
                              )
                            : null,
                      ),
                      child: ListTile(
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 0,
                        ),
                        dense: true,
                        leading: Icon(
                          Icons.chat_bubble_outline_rounded,
                          size: 15,
                          color: isCurrent
                              ? (isDark ? MosaicColors.drawerLight : MosaicColors.drawerDark)
                              : (isDark ? Colors.grey[600] : Colors.grey[500]),
                        ),
                        title: Text(
                          session.title,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textStyle.copyWith(
                            fontWeight: isCurrent
                                ? FontWeight.bold
                                : FontWeight.w500,
                            color: isCurrent
                                ? (isDark
                                      ? Colors.white
                                      : MosaicColors.drawerText)
                                : null,
                          ),
                        ),
                        trailing: IconButton(
                          icon: Icon(
                            Icons.delete_outline_rounded,
                            size: 16,
                            color: Colors.redAccent.withOpacity(0.7),
                          ),
                          onPressed: () async {
                            await ChatHistoryService.deleteSession(session.id);
                            if (isCurrent) {
                              _startNewChat();
                            }
                            (context as Element)
                                .markNeedsBuild(); // Re-trigger build refresh
                          },
                        ),
                        onTap: () {
                          Navigator.pop(context);
                          _loadChatSession(session);
                        },
                      ),
                    );
                  },
                );
              },
            ),
          ),

          const Divider(indent: 16, endIndent: 16, height: 20),

          // Section TASKS & SETTINGS
          ListTile(
            horizontalTitleGap: 8,
            leading: Icon(
              Icons.history_rounded,
              color: isDark ? Colors.grey[400] : Colors.grey[600],
              size: 20,
            ),
            title: Text('سجل المهام', style: textStyle),
            onTap: () {
              Navigator.pop(context);
              Navigator.push(
                context,
                MaterialPageRoute(builder: (_) => const TaskHistoryScreen()),
              );
            },
          ),
          ListTile(
            horizontalTitleGap: 8,
            leading: Icon(
              Icons.settings_rounded,
              color: isDark ? Colors.grey[400] : Colors.grey[600],
              size: 20,
            ),
            title: Text('الإعدادات', style: textStyle),
            onTap: () {
              Navigator.pop(context);
              Navigator.push(
                context,
                MaterialPageRoute(
                  builder: (_) => SettingsScreen(
                    aiService: _aiService,
                    shizukuService: _actionHandler.shizuku,
                    screenAutomationService: _actionHandler.screenAutomation,
                    telegramService: _telegramService,
                  ),
                ),
              );
            },
          ),
          const SizedBox(height: 20),
        ],
      ),
    );
  }

  Widget _buildBackgroundGlows(bool isDark) {
    return Positioned.fill(
      child: Stack(
        children: [
          Positioned(
            top: -150,
            left: -50,
            child: Container(
              width: 400,
              height: 400,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                gradient: RadialGradient(
                  colors: [
                    isDark
                        ? MosaicColors.homeLight.withOpacity(0.24)
                        : MosaicColors.homeDark.withOpacity(0.12),
                    isDark
                        ? MosaicColors.homeLight.withOpacity(0)
                        : MosaicColors.homeDark.withOpacity(0),
                  ],
                ),
              ),
            ),
          ),
          Positioned(
            bottom: 50,
            right: -100,
            child: Container(
              width: 350,
              height: 350,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                gradient: RadialGradient(
                  colors: [
                    isDark
                        ? MosaicColors.homeMidLight.withOpacity(0.18)
                        : MosaicColors.homeMid.withOpacity(0.09),
                    isDark
                        ? MosaicColors.homeMidLight.withOpacity(0)
                        : MosaicColors.homeMid.withOpacity(0),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildModeSelector(bool isDark) {
    final activeBg = isDark ? MosaicColors.homeText : MosaicColors.homeBorder;

    return Center(
      child: Container(
        margin: const EdgeInsets.symmetric(vertical: 12),
        padding: const EdgeInsets.all(4),
        decoration: BoxDecoration(
          color: activeBg,
          borderRadius: BorderRadius.circular(30),
          border: Border.all(
            color: Theme.of(context).colorScheme.onSurface.withOpacity(0.06),
          ),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            _buildModeButton(
              'chat',
              'محادثة',
              Icons.chat_bubble_outline_rounded,
              isDark,
            ),
            _buildModeButton(
              'agent',
              'تنفيذ',
              Icons.smart_toy_outlined,
              isDark,
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildModeButton(
    String modeId,
    String label,
    IconData icon,
    bool isDark,
  ) {
    final isSelected = _mode == modeId;

    return GestureDetector(
      onTap: () {
        setState(() {
          _mode = modeId;
        });
      },
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 300),
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(26),
          color: isSelected
              ? Theme.of(context).colorScheme.primary
              : Colors.transparent,
          boxShadow: isSelected
              ? [
                  BoxShadow(
                    color: Theme.of(
                      context,
                    ).colorScheme.primary.withOpacity(0.20),
                    blurRadius: 10,
                    offset: const Offset(0, 4),
                  ),
                ]
              : null,
        ),
        child: Row(
          children: [
            Icon(
              icon,
              size: 15,
              color: isSelected
                  ? Colors.white
                  : (isDark
                        ? const Color(0xFF94A3B8)
                        : const Color(0xFF475569)),
            ),
            const SizedBox(width: 8),
            Text(
              label,
              style: TextStyle(
                color: isSelected
                    ? Colors.white
                    : (isDark
                          ? const Color(0xFF94A3B8)
                          : const Color(0xFF475569)),
                fontWeight: FontWeight.bold,
                fontSize: 13,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildEmptyState(bool isDark) {
    final time = DateTime.now();
    String timeGreeting = 'أهلاً';
    if (time.hour >= 5 && time.hour < 12) {
      timeGreeting = 'أهلاً، صباح الخير.';
    } else if (time.hour >= 12 && time.hour < 17) {
      timeGreeting = 'أهلاً، طاب نهارك.';
    } else if (time.hour >= 17 && time.hour < 22) {
      timeGreeting = 'أهلاً، مساء الخير.';
    } else {
      timeGreeting = 'أهلاً بك.';
    }

    final suggestions = _mode == 'chat'
        ? [
            'اشرح لي أساسيات رسم الكرتون',
            'كيف أختار الفرشاة المناسبة للخطوط الخارجية؟',
            'اقترح لي ألواناً متناسقة لشخصية كرتونية',
            'كيف أبدأ تحريك مشهد قصير؟',
          ]
        : [
            'افتح',
            'افتح إيبيس باينت',
            'افتح إيبيس باينت وأنشئ لوحة جديدة وارسم دائرة',
            'ما الذي يظهر على شاشتي؟',
          ];

    return SingleChildScrollView(
      physics: const BouncingScrollPhysics(),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 32),
        child: Column(
          children: [
            const SizedBox(height: 10),
            Align(
              alignment: AlignmentDirectional.centerStart,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    timeGreeting,
                    style: TextStyle(
                      fontSize: 30,
                      fontWeight: FontWeight.w300,
                      color: isDark
                          ? const Color(0xFF94A3B8)
                          : const Color(0xFF64748B),
                      height: 1.1,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'كيف أساعدك في رسمك اليوم؟',
                    style: TextStyle(
                      fontSize: 30,
                      fontWeight: FontWeight.w600,
                      color: Theme.of(context).colorScheme.primary,
                      height: 1.2,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 48),
            Align(
              alignment: AlignmentDirectional.centerStart,
              child: Text(
                'اقتراحات',
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w800,
                  color: isDark
                      ? const Color(0xFF94A3B8)
                      : const Color(0xFF475569),
                ),
              ),
            ),
            const SizedBox(height: 16),
            SizedBox(
              height: 52,
              child: ListView.builder(
                scrollDirection: Axis.horizontal,
                physics: const BouncingScrollPhysics(),
                itemCount: suggestions.length,
                itemBuilder: (context, index) {
                  final suggestion = suggestions[index];
                  return Container(
                    margin: const EdgeInsetsDirectional.only(end: 12),
                    child: InkWell(
                      onTap: () => _sendMessage(suggestion),
                      borderRadius: BorderRadius.circular(16),
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 20,
                          vertical: 12,
                        ),
                        decoration: BoxDecoration(
                          color: isDark
                              ? MosaicColors.homeDarkSurface
                              : Colors.white,
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(
                            color: isDark
                                ? const Color(0xFF243049).withOpacity(0.4)
                                : MosaicColors.homeBorder,
                            width: 1.2,
                          ),
                          boxShadow: [
                            BoxShadow(
                              color: Colors.black.withOpacity(
                                isDark ? 0.1 : 0.02,
                              ),
                              blurRadius: 8,
                              offset: const Offset(0, 3),
                            ),
                          ],
                        ),
                        child: Center(
                          child: Text(
                            suggestion,
                            style: TextStyle(
                              fontSize: 12.5,
                              fontWeight: FontWeight.w600,
                              color: isDark
                                  ? MosaicColors.homeBg
                                  : MosaicColors.homeText,
                            ),
                          ),
                        ),
                      ),
                    ),
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildInputBar(bool isDark) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (_pendingImages.isNotEmpty ||
            _pendingFileText != null ||
            _pendingVideo != null)
          _buildPendingStrip(),
        _buildInputRow(isDark),
      ],
    );
  }

  Widget _buildInputRow(bool isDark) {
    return Container(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
      decoration: const BoxDecoration(color: Colors.transparent),
      child: Row(
        children: [
          // Glowing Voice Mic button
          AnimatedContainer(
            duration: const Duration(milliseconds: 300),
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: _isListening
                  ? Colors.redAccent
                  : Theme.of(context).cardTheme.color,
              border: Border.all(
                color: _isListening
                    ? Colors.redAccent
                    : Theme.of(context).colorScheme.onSurface.withOpacity(0.08),
                width: 1.2,
              ),
              boxShadow: [
                BoxShadow(
                  color: Colors.black.withOpacity(isDark ? 0.2 : 0.03),
                  blurRadius: 8,
                  offset: const Offset(0, 4),
                ),
                if (_isListening)
                  BoxShadow(
                    color: Colors.redAccent.withOpacity(0.4),
                    blurRadius: 12,
                    spreadRadius: 2,
                  ),
              ],
            ),
            child: IconButton(
              icon: Icon(
                _isListening ? Icons.mic_rounded : Icons.mic_none_rounded,
                color: _isListening
                    ? Colors.white
                    : Theme.of(context).colorScheme.primary,
              ),
              onPressed: _isLoading ? null : _toggleVoice,
            ),
          ),
          const SizedBox(width: 10),

          // زر الإرفاق (معرض، كاميرا، ملف، لقطة شاشة)
          Container(
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: Theme.of(context).cardTheme.color,
              border: Border.all(
                color: Theme.of(context).colorScheme.onSurface.withOpacity(0.08),
                width: 1.2,
              ),
            ),
            child: IconButton(
              tooltip: 'إرفاق',
              icon: Icon(
                Icons.attach_file_rounded,
                color: Theme.of(context).colorScheme.primary,
              ),
              onPressed: _isLoading ? null : _showAttachSheet,
            ),
          ),
          const SizedBox(width: 8),

          // Custom Text input container
          Expanded(
            child: Container(
              decoration: BoxDecoration(
                color: Theme.of(context).cardTheme.color,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color: Theme.of(
                    context,
                  ).colorScheme.onSurface.withOpacity(0.08),
                  width: 1.2,
                ),
                boxShadow: [
                  BoxShadow(
                    color: Colors.black.withOpacity(isDark ? 0.2 : 0.03),
                    blurRadius: 8,
                    offset: const Offset(0, 4),
                  ),
                ],
              ),
              child: Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _textController,
                      style: const TextStyle(fontSize: 14),
                      decoration: InputDecoration(
                        hintText: _isListening
                            ? 'جارٍ الاستماع...'
                            : 'اكتب أمراً...',
                        hintStyle: TextStyle(
                          fontSize: 13,
                          color: isDark ? Colors.grey[600] : Colors.grey[400],
                        ),
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 20,
                          vertical: 12,
                        ),
                        border: InputBorder.none,
                      ),
                      textInputAction: TextInputAction.send,
                      onSubmitted: _isLoading
                          ? null
                          : (text) => _sendMessage(text),
                    ),
                  ),

                  // Solid Send button
                  Container(
                    margin: const EdgeInsetsDirectional.only(end: 6),
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: Theme.of(context).colorScheme.primary,
                    ),
                    child: IconButton(
                      icon: const Icon(
                        Icons.send_rounded,
                        size: 16,
                        color: Colors.white,
                      ),
                      onPressed: _isLoading
                          ? null
                          : () => _sendMessage(_textController.text),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

/// الواجهة العامة للشاشة الرئيسية بثيم قسمها (صنوبر + عاج).
class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return MosaicPalette.home.wrap(context, const _HomeBody());
  }
}
