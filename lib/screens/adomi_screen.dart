import 'package:flutter/material.dart';
import '../adomi/adomi_core.dart';
import '../adomi/adomi_personality.dart';
import '../adomi/adomi_settings.dart';
import '../adomi/diagnostics.dart';
import '../adomi/memory_store.dart';
import '../adomi/resource_guard.dart';
import '../local_ai/local_engine.dart';
import '../services/ai_service.dart';
import '../theme/mosaic_palette.dart';

/// لوحة تحكم Adomi: وضع التشغيل، مستوى الأداء، الشخصية، الذاكرة، الخصوصية، التشخيص.
class AdomiScreen extends StatelessWidget {
  final AiService aiService;
  const AdomiScreen({super.key, required this.aiService});

  @override
  Widget build(BuildContext context) {
    return MosaicPalette.settings.wrap(
      context,
      _AdomiBody(aiService: aiService),
    );
  }
}

class _AdomiBody extends StatefulWidget {
  final AiService aiService;
  const _AdomiBody({required this.aiService});

  @override
  State<_AdomiBody> createState() => _AdomiBodyState();
}

class _AdomiBodyState extends State<_AdomiBody> {
  PerformanceLevel _level = PerformanceLevel.economy;
  bool _highAllowed = false;
  bool _wifiOnly = false;
  bool _allowOnlineImages = false;
  bool _loading = true;

  bool get _isLocal => LocalEngine.isLocalBaseUrl(widget.aiService.baseUrl);

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final level = await AdomiSettings.getLevel();
    final high = await ResourceGuard.highAllowed();
    final wifi = await AdomiSettings.getWifiOnly();
    final online = await AdomiSettings.getAllowOnlineImages();
    if (!mounted) return;
    setState(() {
      _level = (level == PerformanceLevel.high && !high)
          ? PerformanceLevel.balanced
          : level;
      _highAllowed = high;
      _wifiOnly = wifi;
      _allowOnlineImages = online;
      _loading = false;
    });
  }

  void _toast(String text) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
  }

  Future<void> _setMode(bool local) async {
    if (local) {
      await LocalEngine.switchToLocal(widget.aiService);
    } else {
      final ok = await LocalEngine.switchToOnline(widget.aiService);
      if (!ok) {
        _toast('لا يوجد مزود سحابي محفوظ. اضبطه من إعدادات الذكاء الاصطناعي أولاً.');
        return;
      }
      await LocalEngine.stop();
    }
    if (mounted) setState(() {});
  }

  Widget _section(String title) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(4, 18, 4, 8),
      child: Text(
        title,
        style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 16),
      ),
    );
  }

  Widget _levelTile(PerformanceLevel level) {
    final profile = PerformanceProfile.of(level);
    final disabled = level == PerformanceLevel.high && !_highAllowed;
    final selected = _level == level;
    final scheme = Theme.of(context).colorScheme;
    return ListTile(
      enabled: !disabled,
      leading: Icon(
        selected ? Icons.radio_button_checked : Icons.radio_button_off,
        color: disabled ? null : scheme.primary,
      ),
      title: Text(profile.title),
      subtitle: Text(
        disabled
            ? 'غير متاح: يحتاج جهازاً بذاكرة 6 GB أو أكثر.'
            : profile.description,
      ),
      onTap: disabled
          ? null
          : () async {
              await AdomiSettings.setLevel(level);
              await AdomiCore.applyProfile();
              if (mounted) setState(() => _level = level);
            },
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('إعدادات Adomi')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.fromLTRB(16, 4, 16, 32),
              children: [
                _section('وضع التشغيل'),
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        SizedBox(
                          width: double.infinity,
                          child: SegmentedButton<bool>(
                            segments: const [
                              ButtonSegment<bool>(
                                value: true,
                                label: Text('محلي'),
                                icon: Icon(Icons.memory_rounded),
                              ),
                              ButtonSegment<bool>(
                                value: false,
                                label: Text('أونلاين'),
                                icon: Icon(Icons.cloud_outlined),
                              ),
                            ],
                            selected: {_isLocal},
                            onSelectionChanged: (set) => _setMode(set.first),
                          ),
                        ),
                        const SizedBox(height: 8),
                        Text(
                          _isLocal
                              ? 'يعمل الآن بالنموذج المحلي على الجهاز بدون إنترنت.'
                              : 'يعمل الآن بالمزود السحابي (${widget.aiService.baseUrl}).',
                          style: const TextStyle(fontSize: 12.5, height: 1.5),
                        ),
                      ],
                    ),
                  ),
                ),
                _section('مستوى الأداء'),
                Card(
                  child: Column(
                    children: [
                      _levelTile(PerformanceLevel.economy),
                      _levelTile(PerformanceLevel.balanced),
                      _levelTile(PerformanceLevel.high),
                    ],
                  ),
                ),
                _section('الشخصية والذاكرة'),
                Card(
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.theater_comedy_outlined),
                        title: const Text('شخصية Adomi'),
                        subtitle: const Text('اللهجة وقواعد الأسلوب وأسلوب الرسم الافتراضي'),
                        trailing: const Icon(Icons.arrow_forward_ios_rounded, size: 16),
                        onTap: () => Navigator.push(
                          context,
                          MaterialPageRoute(builder: (context) => const PersonaScreen()),
                        ),
                      ),
                      ListTile(
                        leading: const Icon(Icons.psychology_alt_outlined),
                        title: const Text('ذاكرة Adomi'),
                        subtitle: const Text('عرض وتعديل وحذف ما حفظه المساعد عنك'),
                        trailing: const Icon(Icons.arrow_forward_ios_rounded, size: 16),
                        onTap: () => Navigator.push(
                          context,
                          MaterialPageRoute(builder: (context) => const MemoryScreen()),
                        ),
                      ),
                    ],
                  ),
                ),
                _section('التنزيل والخصوصية'),
                Card(
                  child: Column(
                    children: [
                      SwitchListTile(
                        title: const Text('التنزيل عبر Wi-Fi فقط'),
                        subtitle: const Text('يمنع تنزيل النماذج الكبيرة عبر بيانات الجوال'),
                        value: _wifiOnly,
                        onChanged: (v) async {
                          await AdomiSettings.setWifiOnly(v);
                          setState(() => _wifiOnly = v);
                        },
                      ),
                      SwitchListTile(
                        title: const Text('السماح بإرسال الصور لمزود خارجي'),
                        subtitle: const Text('إذا أُغلق، أسألك قبل إرسال أي صورة إلى خدمة أونلاين'),
                        value: _allowOnlineImages,
                        onChanged: (v) async {
                          await AdomiSettings.setAllowOnlineImages(v);
                          setState(() => _allowOnlineImages = v);
                        },
                      ),
                    ],
                  ),
                ),
                _section('التشخيص'),
                Card(
                  child: ExpansionTile(
                    leading: const Icon(Icons.bug_report_outlined),
                    title: const Text('سجل الأحداث التقني'),
                    subtitle: const Text('بدون رسائل أو صور'),
                    children: [
                      if (Diagnostics.events.isEmpty)
                        const Padding(
                          padding: EdgeInsets.all(12),
                          child: Text('لا توجد أحداث بعد.'),
                        )
                      else
                        Padding(
                          padding: const EdgeInsets.all(12),
                          child: Align(
                            alignment: AlignmentDirectional.centerStart,
                            child: Text(
                              Diagnostics.events.reversed.take(40).join('\n'),
                              style: const TextStyle(fontSize: 12, height: 1.6),
                            ),
                          ),
                        ),
                      TextButton(
                        onPressed: () {
                          Diagnostics.clear();
                          setState(() {});
                        },
                        child: const Text('مسح السجل'),
                      ),
                    ],
                  ),
                ),
                const Padding(
                  padding: EdgeInsets.fromLTRB(4, 14, 4, 0),
                  child: Text(
                    'تنبيه: تغيير الشخصية يغيّر تعليمات المساعد فقط ولا يعدّل أوزان النموذج. '
                    'النماذج الصغيرة قد تخطئ، فتحقق من المعلومات المهمة.',
                    style: TextStyle(fontSize: 12.5, height: 1.6),
                  ),
                ),
              ],
            ),
    );
  }
}

class PersonaScreen extends StatefulWidget {
  const PersonaScreen({super.key});

  @override
  State<PersonaScreen> createState() => _PersonaScreenState();
}

class _PersonaScreenState extends State<PersonaScreen> {
  final TextEditingController _name = TextEditingController();
  final TextEditingController _rules = TextEditingController();
  final TextEditingController _style = TextEditingController();
  String _dialect = 'iraqi';
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _name.dispose();
    _rules.dispose();
    _style.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final p = await PersonalityStore.load();
    if (!mounted) return;
    setState(() {
      _name.text = p.name;
      _rules.text = p.rules.join('\n');
      _style.text = p.artStyle;
      _dialect = p.dialect;
      _loading = false;
    });
  }

  Future<void> _save() async {
    final p = AdomiPersonality(
      name: _name.text.trim().isEmpty ? 'Adomi' : _name.text.trim(),
      dialect: _dialect,
      rules: _rules.text
          .split('\n')
          .map((e) => e.trim())
          .where((e) => e.isNotEmpty)
          .toList(),
      artStyle: _style.text.trim(),
    );
    await PersonalityStore.save(p);
    await AdomiCore.refreshPrompt();
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('تم حفظ الشخصية.')),
    );
  }

  Future<void> _reset() async {
    await PersonalityStore.reset();
    await AdomiCore.refreshPrompt();
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    return MosaicPalette.settings.wrap(
      context,
      Builder(
        builder: (context) => Scaffold(
          appBar: AppBar(title: const Text('شخصية Adomi')),
          body: _loading
              ? const Center(child: CircularProgressIndicator())
              : ListView(
                  padding: const EdgeInsets.all(16),
                  children: [
                    TextField(
                      controller: _name,
                      decoration: const InputDecoration(labelText: 'الاسم'),
                    ),
                    const SizedBox(height: 16),
                    const Text('اللهجة'),
                    const SizedBox(height: 6),
                    SegmentedButton<String>(
                      segments: const [
                        ButtonSegment<String>(value: 'iraqi', label: Text('عراقية بيضاء')),
                        ButtonSegment<String>(value: 'msa', label: Text('فصحى مبسطة')),
                      ],
                      selected: {_dialect},
                      onSelectionChanged: (set) =>
                          setState(() => _dialect = set.first),
                    ),
                    const SizedBox(height: 16),
                    TextField(
                      controller: _rules,
                      minLines: 5,
                      maxLines: 12,
                      decoration: const InputDecoration(
                        labelText: 'قواعد الأسلوب (كل قاعدة في سطر)',
                        alignLabelWithHint: true,
                      ),
                    ),
                    const SizedBox(height: 16),
                    TextField(
                      controller: _style,
                      minLines: 3,
                      maxLines: 8,
                      decoration: const InputDecoration(
                        labelText: 'أسلوب الرسم الافتراضي',
                        alignLabelWithHint: true,
                      ),
                    ),
                    const SizedBox(height: 20),
                    FilledButton.icon(
                      onPressed: _save,
                      icon: const Icon(Icons.save_outlined),
                      label: const Text('حفظ'),
                    ),
                    TextButton.icon(
                      onPressed: _reset,
                      icon: const Icon(Icons.restore_rounded),
                      label: const Text('استعادة الافتراضي'),
                    ),
                    const SizedBox(height: 8),
                    const Text(
                      'التعديل هنا يغيّر تعليمات المساعد فقط، ولا يعدّل أوزان النموذج.',
                      style: TextStyle(fontSize: 12.5, height: 1.5),
                    ),
                  ],
                ),
        ),
      ),
    );
  }
}

class MemoryScreen extends StatefulWidget {
  const MemoryScreen({super.key});

  @override
  State<MemoryScreen> createState() => _MemoryScreenState();
}

class _MemoryScreenState extends State<MemoryScreen> {
  List<MemoryEntry> _entries = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final all = await MemoryStore.all();
    if (!mounted) return;
    setState(() {
      _entries = all;
      _loading = false;
    });
  }

  void _toast(String text) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
  }

  Future<void> _edit({MemoryEntry? entry}) async {
    final controller = TextEditingController(text: entry?.text ?? '');
    var category = entry?.category ?? 'preferences';
    final saved = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => StatefulBuilder(
        builder: (context, setLocal) => AlertDialog(
          title: Text(entry == null ? 'إضافة للذاكرة' : 'تعديل'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (entry == null)
                DropdownButton<String>(
                  value: category,
                  isExpanded: true,
                  items: [
                    for (final e in MemoryStore.categories.entries)
                      DropdownMenuItem<String>(value: e.key, child: Text(e.value)),
                  ],
                  onChanged: (v) {
                    if (v != null) setLocal(() => category = v);
                  },
                ),
              TextField(
                controller: controller,
                maxLength: MemoryStore.maxTextLength,
                minLines: 2,
                maxLines: 5,
                decoration: const InputDecoration(labelText: 'النص'),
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
              child: const Text('حفظ'),
            ),
          ],
        ),
      ),
    );
    final text = controller.text;
    controller.dispose();
    if (saved != true) return;
    final error = entry == null
        ? await MemoryStore.add(category, text)
        : await MemoryStore.update(entry.id, text);
    if (error != null) {
      _toast(error);
    }
    await AdomiCore.refreshPrompt();
    await _load();
  }

  Future<void> _clearAll() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('مسح الذاكرة'),
        content: const Text('سيتم حذف كل ما حفظه Adomi عنك. هل أنت متأكد؟'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialogContext, false),
            child: const Text('إلغاء'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialogContext, true),
            child: const Text('مسح'),
          ),
        ],
      ),
    );
    if (ok != true) return;
    await MemoryStore.clearAll();
    await AdomiCore.refreshPrompt();
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    return MosaicPalette.settings.wrap(
      context,
      Builder(
        builder: (context) => Scaffold(
          appBar: AppBar(
            title: const Text('ذاكرة Adomi'),
            actions: [
              IconButton(
                tooltip: 'مسح الكل',
                onPressed: _entries.isEmpty ? null : _clearAll,
                icon: const Icon(Icons.delete_sweep_outlined),
              ),
            ],
          ),
          floatingActionButton: FloatingActionButton(
            onPressed: () => _edit(),
            child: const Icon(Icons.add_rounded),
          ),
          body: _loading
              ? const Center(child: CircularProgressIndicator())
              : (_entries.isEmpty
                  ? const Center(
                      child: Padding(
                        padding: EdgeInsets.all(24),
                        child: Text(
                          'لا يوجد شيء محفوظ. اكتب في المحادثة «تذكّر: ...» أو أضف يدوياً بزر +.\n'
                          'لا أحفظ كلمات المرور أو المفاتيح.',
                          textAlign: TextAlign.center,
                          style: TextStyle(height: 1.7),
                        ),
                      ),
                    )
                  : ListView(
                      padding: const EdgeInsets.fromLTRB(12, 8, 12, 90),
                      children: [
                        for (final entry in _entries.reversed)
                          Card(
                            child: ListTile(
                              title: Text(entry.text),
                              subtitle: Text(
                                MemoryStore.categories[entry.category] ?? entry.category,
                              ),
                              onTap: () => _edit(entry: entry),
                              trailing: IconButton(
                                icon: const Icon(Icons.delete_outline_rounded),
                                onPressed: () async {
                                  await MemoryStore.delete(entry.id);
                                  await AdomiCore.refreshPrompt();
                                  await _load();
                                },
                              ),
                            ),
                          ),
                      ],
                    )),
        ),
      ),
    );
  }
}
