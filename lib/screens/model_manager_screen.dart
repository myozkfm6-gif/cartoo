import 'package:flutter/material.dart';
import '../local_ai/catalog.dart';
import '../local_ai/compat.dart';
import '../local_ai/download_manager.dart';
import '../local_ai/hf_client.dart';
import '../local_ai/local_engine.dart';
import '../services/ai_service.dart';
import '../local_ai/model_store.dart';
import '../services/device_info_service.dart';
import '../theme/mosaic_palette.dart';
import '../widgets/storage_summary.dart';

/// مدير النماذج المحلية: استعراض، تنزيل مباشر من Hugging Face، إيقاف/استكمال،
/// تحقق من السلامة، وحذف.
class ModelManagerScreen extends StatelessWidget {
  final AiService aiService;

  const ModelManagerScreen({super.key, required this.aiService});

  @override
  Widget build(BuildContext context) {
    return MosaicPalette.drawer.wrap(
      context,
      _ModelManagerBody(aiService: aiService),
    );
  }
}

class _ModelManagerBody extends StatefulWidget {
  final AiService aiService;

  const _ModelManagerBody({required this.aiService});

  @override
  State<_ModelManagerBody> createState() => _ModelManagerBodyState();
}

class _ModelManagerBodyState extends State<_ModelManagerBody> {
  List<CatalogModel> _models = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final models = await ModelCatalog.load();
    if (!mounted) return;
    setState(() {
      _models = models;
      _loading = false;
    });
  }

  String _categoryTitle(ModelCategory c) {
    switch (c) {
      case ModelCategory.light:
        return 'نماذج خفيفة للهاتف';
      case ModelCategory.medium:
        return 'نماذج متوسطة';
      case ModelCategory.large:
        return 'نماذج كبيرة للأجهزة والخوادم القوية';
    }
  }

  List<Widget> _section(ModelCategory category) {
    final items = _models.where((m) => m.category == category).toList();
    if (items.isEmpty) return <Widget>[];
    return <Widget>[
      Padding(
        padding: const EdgeInsets.fromLTRB(4, 20, 4, 8),
        child: Text(
          _categoryTitle(category),
          style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 16),
        ),
      ),
      for (final m in items)
        _ModelCard(
          key: ValueKey(m.id),
          model: m,
          aiService: widget.aiService,
          onRemoved: _load,
        ),
    ];
  }

  Future<void> _addCustom() async {
    final added = await showDialog<bool>(
      context: context,
      builder: (context) => const _AddRepoDialog(),
    );
    if (added == true) {
      await _load();
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: const Text('مدير النماذج المحلية')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 32),
              children: [
                const _EngineStatusCard(),
                const SizedBox(height: 12),
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: StorageSummary(),
                  ),
                ),
                for (final c in ModelCategory.values) ..._section(c),
                const SizedBox(height: 16),
                OutlinedButton.icon(
                  onPressed: _addCustom,
                  icon: const Icon(Icons.add_rounded),
                  label: const Text('إضافة مستودع من Hugging Face'),
                ),
              ],
            ),
    );
  }
}

class _AddRepoDialog extends StatefulWidget {
  const _AddRepoDialog();

  @override
  State<_AddRepoDialog> createState() => _AddRepoDialogState();
}

class _AddRepoDialogState extends State<_AddRepoDialog> {
  final TextEditingController _controller = TextEditingController();
  ModelCategory _category = ModelCategory.medium;
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final repo = _controller.text.trim();
    if (!HfClient.repoPattern.hasMatch(repo)) {
      setState(() => _error = 'اكتب المستودع بالشكل: owner/repo');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final client = HfClient();
      final files = await client.listGgufFiles(repo);
      client.close();
      if (files.isEmpty) {
        throw Exception('لا توجد ملفات GGUF في هذا المستودع.');
      }
      final hasMmproj = files.any((f) => f.isMmproj);
      await ModelCatalog.addCustom(
        CatalogModel(
          id: repo.toLowerCase().replaceAll('/', '_'),
          name: repo.split('/').last,
          repo: repo,
          kind: hasMmproj ? ModelKind.vision : ModelKind.text,
          category: _category,
          minRamGb: 4,
          description: 'مستودع أضفته بنفسك.',
          isCustom: true,
        ),
      );
      if (!mounted) return;
      Navigator.pop(context, true);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _error = e.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('إضافة مستودع'),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          TextField(
            controller: _controller,
            textDirection: TextDirection.ltr,
            decoration: const InputDecoration(
              labelText: 'المستودع',
              hintText: 'ggml-org/gemma-3-1b-it-GGUF',
            ),
          ),
          const SizedBox(height: 12),
          DropdownButton<ModelCategory>(
            value: _category,
            isExpanded: true,
            items: const [
              DropdownMenuItem(
                value: ModelCategory.light,
                child: Text('خفيف للهاتف'),
              ),
              DropdownMenuItem(
                value: ModelCategory.medium,
                child: Text('متوسط'),
              ),
              DropdownMenuItem(
                value: ModelCategory.large,
                child: Text('كبير للأجهزة القوية'),
              ),
            ],
            onChanged: (value) {
              if (value != null) setState(() => _category = value);
            },
          ),
          if (_error != null)
            Padding(
              padding: const EdgeInsets.only(top: 8),
              child: Text(
                _error!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: _busy ? null : () => Navigator.pop(context, false),
          child: const Text('إلغاء'),
        ),
        FilledButton(
          onPressed: _busy ? null : _submit,
          child: _busy
              ? const SizedBox(
                  width: 18,
                  height: 18,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : const Text('إضافة'),
        ),
      ],
    );
  }
}

class _ModelCard extends StatefulWidget {
  final CatalogModel model;
  final AiService aiService;
  final Future<void> Function() onRemoved;

  const _ModelCard({
    super.key,
    required this.model,
    required this.aiService,
    required this.onRemoved,
  });

  @override
  State<_ModelCard> createState() => _ModelCardState();
}

class _ModelCardState extends State<_ModelCard> {
  ModelPlan? _plan;
  RemoteFile? _selected;
  DeviceStats? _stats;
  Set<String> _answered = <String>{};
  bool _expanded = false;
  bool _loadingFiles = false;
  bool _activating = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    DeviceInfoService().getStats().then((s) {
      if (mounted) setState(() => _stats = s);
    });
    LocalEngine.answeredRepos().then((r) {
      if (mounted) setState(() => _answered = r);
    });
  }

  Future<void> _loadFiles() async {
    setState(() {
      _loadingFiles = true;
      _error = null;
    });
    try {
      final client = HfClient();
      final files = await client.listGgufFiles(widget.model.repo);
      client.close();
      final plan = ModelPlan.fromFiles(files);
      if (plan.modelFiles.isEmpty) {
        throw Exception('لا توجد ملفات GGUF في هذا المستودع.');
      }
      for (final f in files) {
        await DownloadManager.instance.prepare(widget.model.repo, f);
      }
      if (!mounted) return;
      setState(() {
        _plan = plan;
        _selected = plan.defaultModel();
        _loadingFiles = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loadingFiles = false;
        _error =
            'تعذّر جلب الملفات: ${e.toString().replaceFirst('Exception: ', '')}';
      });
    }
  }

  /// ملف mmproj المتوافق مع الملف المحدد (بالاسم، أو الوحيد في المستودع).
  RemoteFile? _mmprojFor(ModelPlan plan, RemoteFile model) {
    final matched = plan.mmprojFor(model);
    if (matched != null) return matched;
    if (plan.mmprojFiles.length == 1) return plan.mmprojFiles.first;
    return null;
  }

  List<RemoteFile> _bundle(ModelPlan plan, RemoteFile model) {
    final list = <RemoteFile>[model];
    if (widget.model.kind == ModelKind.vision) {
      final mm = _mmprojFor(plan, model);
      if (mm != null) list.add(mm);
    }
    return list;
  }

  List<DlTask> _tasks(List<RemoteFile> bundle) {
    final tasks = <DlTask>[];
    for (final f in bundle) {
      final t = DownloadManager.instance.taskFor(widget.model.repo, f);
      if (t != null) tasks.add(t);
    }
    return tasks;
  }

  Future<void> _confirmDelete(List<DlTask> tasks) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('حذف النموذج'),
        content: const Text('سيتم حذف ملفات هذا النموذج من الجهاز لتحرير المساحة.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('إلغاء'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('حذف'),
          ),
        ],
      ),
    );
    if (ok != true) return;
    for (final t in tasks) {
      await DownloadManager.instance.deleteTask(t);
    }
  }

  Future<void> _activate(RemoteFile model, RemoteFile? mm) async {
    setState(() => _activating = true);
    final repo = widget.model.repo;
    final modelPath = await ModelStore.filePath(repo, model.name);
    final mmPath = mm == null ? null : await ModelStore.filePath(repo, mm.name);

    await LocalEngine.stop();
    await Future.delayed(const Duration(seconds: 1));
    await LocalEngine.setActive(
      ActiveLocalModel(
        repo: repo,
        name: widget.model.name,
        modelPath: modelPath,
        mmprojPath: mmPath,
      ),
    );
    await LocalEngine.useAsProvider(widget.aiService);
    final error = await LocalEngine.ensureRunning();
    if (!mounted) return;
    setState(() => _activating = false);
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          error ??
              'النموذج يعمل الآن، ويمكنك استخدامه في المحادثة ووضع التنفيذ.',
        ),
      ),
    );
  }

  Future<void> _removeCustom() async {
    await ModelStore.deleteRepo(widget.model.repo);
    await ModelCatalog.removeCustom(widget.model.id);
    await widget.onRemoved();
  }

  String _quantLabel(RemoteFile f) {
    final q = ModelPlan.quantOf(f.name);
    return q == 'default' ? 'افتراضي' : q.toUpperCase();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final model = widget.model;
    final fmt = DeviceInfoService.formatBytes;

    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      child: AnimatedBuilder(
        animation: DownloadManager.instance,
        builder: (context, _) {
          final plan = _plan;
          final selected = _selected;
          final bundle =
              (plan != null && selected != null) ? _bundle(plan, selected) : <RemoteFile>[];
          final tasks = _tasks(bundle);

          return Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                InkWell(
                  onTap: () {
                    setState(() => _expanded = !_expanded);
                    if (_expanded && _plan == null && !_loadingFiles) {
                      _loadFiles();
                    }
                  },
                  child: Row(
                    children: [
                      Icon(
                        model.kind == ModelKind.vision
                            ? Icons.image_search_rounded
                            : Icons.chat_bubble_outline_rounded,
                        color: scheme.primary,
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              model.name,
                              style: const TextStyle(
                                fontWeight: FontWeight.w800,
                                fontSize: 15,
                              ),
                              textDirection: TextDirection.ltr,
                            ),
                            const SizedBox(height: 2),
                            Text(
                              model.kind == ModelKind.vision
                                  ? 'نموذج رؤية (صور + نص)'
                                  : 'نموذج نصي',
                              style: TextStyle(
                                fontSize: 12,
                                color: scheme.onSurface.withOpacity(0.7),
                              ),
                            ),
                          ],
                        ),
                      ),
                      Icon(
                        _expanded
                            ? Icons.expand_less_rounded
                            : Icons.expand_more_rounded,
                      ),
                    ],
                  ),
                ),
                if (_expanded) ...[
                  const SizedBox(height: 10),
                  if (model.description.isNotEmpty) Text(model.description),
                  const SizedBox(height: 6),
                  Builder(
                    builder: (context) {
                      final compat = CompatChecker.assess(model, _stats, _answered);
                      final color = compat.status == CompatStatus.notRecommended
                          ? scheme.error
                          : scheme.primary;
                      return Text(
                        'حالة التوافق: ${compat.label}\n${compat.reason}',
                        style: TextStyle(
                          fontSize: 12.5,
                          fontWeight: FontWeight.w700,
                          color: color,
                          height: 1.5,
                        ),
                      );
                    },
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'الترخيص: ${model.license} — اللغات: ${model.languages}',
                    style: const TextStyle(fontSize: 12.5, height: 1.5),
                  ),
                  Text(
                    'الذاكرة المقدّرة: ${model.minRamGb.toStringAsFixed(0)} GB أو أكثر',
                    style: const TextStyle(fontSize: 12.5),
                  ),
                  if (_stats != null &&
                      (_stats!.ramTotal / 1073741824.0) < model.minRamGb)
                    Padding(
                      padding: const EdgeInsets.only(top: 4),
                      child: Text(
                        'تنبيه: ذاكرة جهازك ${fmt(_stats!.ramTotal)} أقل من المقدّر، وقد لا يعمل النموذج بسلاسة.',
                        style: TextStyle(color: scheme.error, fontSize: 12.5),
                      ),
                    ),
                  const SizedBox(height: 10),
                  if (_loadingFiles)
                    const LinearProgressIndicator()
                  else if (_error != null) ...[
                    Text(_error!, style: TextStyle(color: scheme.error)),
                    TextButton.icon(
                      onPressed: _loadFiles,
                      icon: const Icon(Icons.refresh_rounded),
                      label: const Text('إعادة المحاولة'),
                    ),
                  ] else if (plan != null && selected != null)
                    ..._details(context, plan, selected, bundle, tasks),
                  if (model.isCustom)
                    Align(
                      alignment: AlignmentDirectional.centerEnd,
                      child: TextButton.icon(
                        onPressed: _removeCustom,
                        icon: const Icon(Icons.delete_outline_rounded),
                        label: const Text('إزالة المستودع'),
                      ),
                    ),
                ],
              ],
            ),
          );
        },
      ),
    );
  }

  List<Widget> _details(
    BuildContext context,
    ModelPlan plan,
    RemoteFile selected,
    List<RemoteFile> bundle,
    List<DlTask> tasks,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final fmt = DeviceInfoService.formatBytes;
    final model = widget.model;

    final totalSize = bundle.fold<int>(0, (sum, f) => sum + f.size);
    final received = tasks.fold<int>(0, (sum, t) => sum + t.received);
    final speed = tasks.fold<double>(0, (sum, t) => sum + t.speedBps);
    final busy = tasks.any((t) => t.isBusy);
    final allDone = tasks.isNotEmpty &&
        tasks.length == bundle.length &&
        tasks.every((t) => t.state == DlState.completed);
    final anyDownloading = tasks.any((t) => t.state == DlState.downloading);
    final anyVerifying = tasks.any((t) => t.state == DlState.verifying);
    final error = tasks.map((t) => t.error).whereType<String>().firstOrNull;

    final needsMmproj = model.kind == ModelKind.vision;
    final mm = needsMmproj ? _mmprojFor(plan, selected) : null;
    final mmMissing = needsMmproj && mm == null;
    final exactMatch = needsMmproj && plan.mmprojFor(selected) != null;

    final freeBytes = _stats?.storageFree;
    final remaining = totalSize - received;
    final lowSpace =
        !allDone && freeBytes != null && freeBytes < remaining + 200 * 1024 * 1024;

    final pct = totalSize <= 0 ? 0 : (received * 100 / totalSize).floor();

    return <Widget>[
      if (plan.modelFiles.length > 1) ...[
        const Text('الكمّية (الجودة والحجم):',
            style: TextStyle(fontWeight: FontWeight.w700)),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final f in plan.modelFiles)
              ChoiceChip(
                label: Text(
                  '${_quantLabel(f)} · ${fmt(f.size)}',
                  textDirection: TextDirection.ltr,
                ),
                selected: f.name == selected.name,
                onSelected: busy
                    ? null
                    : (value) {
                        if (value) setState(() => _selected = f);
                      },
              ),
          ],
        ),
        const SizedBox(height: 10),
      ],
      Text('المكوّنات المطلوبة:',
          style: const TextStyle(fontWeight: FontWeight.w700)),
      const SizedBox(height: 4),
      Text('• نموذج لغوي: ${fmt(selected.size)}'),
      if (needsMmproj)
        Text(
          mm != null
              ? '• mmproj (الرؤية): ${fmt(mm.size)}${exactMatch ? ' — متوافق بالاسم' : ' — مطابقة افتراضية'}'
              : '• mmproj: غير متوفر',
        ),
      Text(
        'الحجم الكلي قبل التنزيل: ${fmt(totalSize)}',
        style: const TextStyle(fontWeight: FontWeight.w700),
      ),
      if (mmMissing)
        Padding(
          padding: const EdgeInsets.only(top: 6),
          child: Text(
            'لا يوجد ملف mmproj متوافق مع هذا الاختيار، لذلك لا يمكن تنزيله كنموذج رؤية.',
            style: TextStyle(color: scheme.error),
          ),
        ),
      if (lowSpace)
        Padding(
          padding: const EdgeInsets.only(top: 6),
          child: Text(
            'المساحة المتوفرة (${fmt(freeBytes ?? 0)}) قد لا تكفي لهذا التنزيل.',
            style: TextStyle(color: scheme.error),
          ),
        ),
      const SizedBox(height: 10),
      if (busy || (received > 0 && !allDone)) ...[
        ClipRRect(
          borderRadius: BorderRadius.circular(8),
          child: LinearProgressIndicator(
            value: anyVerifying ? null : (totalSize <= 0 ? null : received / totalSize),
            minHeight: 10,
            backgroundColor: scheme.primary.withOpacity(0.15),
            color: scheme.primary,
          ),
        ),
        const SizedBox(height: 6),
        Text(
          anyVerifying
              ? 'جارٍ التحقق من سلامة الملفات...'
              : '$pct% — ${fmt(received)} من ${fmt(totalSize)}'
                  '${anyDownloading && speed > 0 ? ' — ${fmt(speed)}/ث' : ''}',
          textDirection: TextDirection.rtl,
          style: const TextStyle(fontSize: 12.5),
        ),
        const SizedBox(height: 8),
      ],
      if (allDone)
        Row(
          children: [
            Icon(Icons.verified_rounded, color: scheme.primary, size: 20),
            const SizedBox(width: 6),
            Expanded(
              child: Text(
                tasks.every((t) => t.verified)
                    ? 'تم التنزيل والتحقق من سلامة الملفات'
                    : 'تم التنزيل',
                style: const TextStyle(fontWeight: FontWeight.w700),
              ),
            ),
          ],
        ),
      if (error != null)
        Padding(
          padding: const EdgeInsets.only(top: 4, bottom: 4),
          child: Text(error, style: TextStyle(color: scheme.error)),
        ),
      if (allDone)
        Padding(
          padding: const EdgeInsets.only(bottom: 6),
          child: FilledButton.icon(
            onPressed: _activating ? null : () => _activate(selected, mm),
            icon: _activating
                ? const SizedBox(
                    width: 16,
                    height: 16,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : const Icon(Icons.play_circle_outline_rounded),
            label: Text(
              _activating ? 'جارٍ تحميل النموذج...' : 'تشغيل واستخدام هذا النموذج',
            ),
          ),
        ),
      Wrap(
        spacing: 8,
        runSpacing: 4,
        children: [
          if (!allDone && !anyDownloading && !anyVerifying)
            FilledButton.icon(
              onPressed: mmMissing
                  ? null
                  : () {
                      for (final t in tasks) {
                        if (t.state != DlState.completed) {
                          DownloadManager.instance.start(t);
                        }
                      }
                    },
              icon: Icon(received > 0
                  ? Icons.play_arrow_rounded
                  : Icons.download_rounded),
              label: Text(received > 0 ? 'استكمال' : 'تنزيل'),
            ),
          if (anyDownloading)
            OutlinedButton.icon(
              onPressed: () {
                for (final t in tasks) {
                  DownloadManager.instance.pause(t);
                }
              },
              icon: const Icon(Icons.pause_rounded),
              label: const Text('إيقاف مؤقت'),
            ),
          if (!busy && (received > 0 || allDone))
            TextButton.icon(
              onPressed: () => _confirmDelete(tasks),
              icon: const Icon(Icons.delete_outline_rounded),
              label: const Text('حذف'),
            ),
        ],
      ),
    ];
  }
}

class _EngineStatusCard extends StatefulWidget {
  const _EngineStatusCard();

  @override
  State<_EngineStatusCard> createState() => _EngineStatusCardState();
}

class _EngineStatusCardState extends State<_EngineStatusCard> {
  Map<String, dynamic> _status = {};
  ActiveLocalModel? _active;
  bool _healthy = false;

  @override
  void initState() {
    super.initState();
    _refresh();
  }

  Future<void> _refresh() async {
    final status = await LocalEngine.status();
    final active = await LocalEngine.getActive();
    final healthy = await LocalEngine.isHealthy();
    if (!mounted) return;
    setState(() {
      _status = status;
      _active = active;
      _healthy = healthy;
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final bundled = _status['binary'] != false;
    String line;
    if (!bundled) {
      line = 'المحرك غير مضمّن في هذا الإصدار من التطبيق.';
    } else if (_healthy) {
      line = 'يعمل الآن: ${_active?.name ?? 'نموذج محلي'}';
    } else if (_active != null) {
      line = 'متوقف. النموذج النشط: ${_active!.name} (يبدأ تلقائياً عند أول رسالة).';
    } else {
      line = 'لا يوجد نموذج نشط. نزّل نموذجاً ثم اضغط «تشغيل واستخدام هذا النموذج».';
    }
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(Icons.memory_rounded, color: scheme.primary),
                const SizedBox(width: 10),
                const Expanded(
                  child: Text(
                    'المحرك المحلي (llama.cpp)',
                    style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
                  ),
                ),
                IconButton(
                  tooltip: 'تحديث',
                  onPressed: _refresh,
                  icon: const Icon(Icons.refresh_rounded, size: 20),
                ),
              ],
            ),
            Text(line, style: const TextStyle(height: 1.5)),
            const SizedBox(height: 4),
            const Text(
              'يعمل النموذج بدون إنترنت داخل الجهاز، ويخدم المحادثة ووضع التنفيذ. '
              'النماذج الكبيرة تحتاج ذاكرة كافية، وقد يبطؤ الجهاز أو يُغلق التطبيق إذا لم تكفِ.',
              style: TextStyle(fontSize: 12.5, height: 1.5),
            ),
            if (_healthy)
              Align(
                alignment: AlignmentDirectional.centerEnd,
                child: TextButton.icon(
                  onPressed: () async {
                    await LocalEngine.stop();
                    await Future.delayed(const Duration(seconds: 1));
                    await _refresh();
                  },
                  icon: const Icon(Icons.stop_circle_outlined),
                  label: const Text('إيقاف المحرك'),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
