import 'dart:async';
import 'package:flutter/material.dart';
import '../local_ai/download_manager.dart';
import '../local_ai/model_store.dart';
import '../services/device_info_service.dart';

/// ملخص مساحة الهاتف: الكلية والمستخدمة والمتوفرة + حجم النماذج + الذاكرة.
class StorageSummary extends StatefulWidget {
  const StorageSummary({super.key});

  @override
  State<StorageSummary> createState() => _StorageSummaryState();
}

class _StorageSummaryState extends State<StorageSummary> {
  DeviceStats? _stats;
  int _modelsBytes = 0;
  bool _loading = true;
  Timer? _reloadTimer;

  @override
  void initState() {
    super.initState();
    DownloadManager.instance.addListener(_onDownloadsChanged);
    _load();
  }

  @override
  void dispose() {
    DownloadManager.instance.removeListener(_onDownloadsChanged);
    _reloadTimer?.cancel();
    super.dispose();
  }

  void _onDownloadsChanged() {
    if (_reloadTimer?.isActive ?? false) return;
    _reloadTimer = Timer(const Duration(seconds: 3), _load);
  }

  Future<void> _load() async {
    final stats = await DeviceInfoService().getStats();
    final models = await ModelStore.totalBytes();
    if (!mounted) return;
    setState(() {
      _stats = stats;
      _modelsBytes = models;
      _loading = false;
    });
  }

  Widget _row(String label, String value, {Color? color}) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        children: [
          Expanded(child: Text(label)),
          Text(
            value,
            style: TextStyle(fontWeight: FontWeight.w700, color: color),
            textDirection: TextDirection.ltr,
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final fmt = DeviceInfoService.formatBytes;

    if (_loading) {
      return const Padding(
        padding: EdgeInsets.symmetric(vertical: 8),
        child: LinearProgressIndicator(),
      );
    }
    final s = _stats;
    if (s == null) {
      return const Text('تعذّر قراءة معلومات التخزين.');
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            const Expanded(
              child: Text(
                'مساحة التخزين',
                style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
              ),
            ),
            IconButton(
              tooltip: 'تحديث',
              visualDensity: VisualDensity.compact,
              onPressed: _load,
              icon: const Icon(Icons.refresh_rounded, size: 20),
            ),
          ],
        ),
        ClipRRect(
          borderRadius: BorderRadius.circular(8),
          child: LinearProgressIndicator(
            value: s.usedFraction,
            minHeight: 10,
            backgroundColor: scheme.primary.withOpacity(0.15),
            color: scheme.primary,
          ),
        ),
        const SizedBox(height: 8),
        _row('المساحة الكلية', fmt(s.storageTotal)),
        _row('المساحة المستخدمة', fmt(s.storageUsed)),
        _row('المساحة المتوفرة', fmt(s.storageFree), color: scheme.primary),
        _row('نماذج الذكاء الاصطناعي المنزّلة', fmt(_modelsBytes)),
        const Divider(height: 18),
        _row('الذاكرة (RAM) الكلية', fmt(s.ramTotal)),
        _row('الذاكرة المتاحة الآن', fmt(s.ramAvailable)),
      ],
    );
  }
}
