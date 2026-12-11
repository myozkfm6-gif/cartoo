import 'package:flutter/services.dart';

/// معلومات الجهاز: مساحة التخزين والذاكرة (RAM) وحجم الشاشة الحقيقي.
class DeviceStats {
  final int storageTotal;
  final int storageFree;
  final int ramTotal;
  final int ramAvailable;
  final int screenWidth;
  final int screenHeight;
  final bool lowMemory;
  final int thermalStatus; // -1 = غير مدعوم، 0..6 حسب Android
  final bool powerSave;
  final bool isWifi;
  final int sdkInt;
  final List<String> abis;

  const DeviceStats({
    required this.storageTotal,
    required this.storageFree,
    required this.ramTotal,
    required this.ramAvailable,
    required this.screenWidth,
    required this.screenHeight,
    this.lowMemory = false,
    this.thermalStatus = -1,
    this.powerSave = false,
    this.isWifi = false,
    this.sdkInt = 0,
    this.abis = const [],
  });

  bool get supportsArm64 => abis.contains('arm64-v8a');

  int get storageUsed => storageTotal - storageFree;

  double get usedFraction =>
      storageTotal <= 0 ? 0.0 : (storageUsed / storageTotal).clamp(0.0, 1.0).toDouble();
}

class DeviceInfoService {
  static const MethodChannel _channel = MethodChannel(
    'com.privateagent/accessibility',
  );

  Future<DeviceStats?> getStats() async {
    try {
      final map = await _channel.invokeMapMethod<String, dynamic>(
        'getDeviceInfo',
      );
      if (map == null) return null;
      int read(String key) => (map[key] as num?)?.toInt() ?? 0;
      return DeviceStats(
        storageTotal: read('storageTotal'),
        storageFree: read('storageFree'),
        ramTotal: read('ramTotal'),
        ramAvailable: read('ramAvailable'),
        screenWidth: read('screenWidth'),
        screenHeight: read('screenHeight'),
        lowMemory: map['lowMemory'] == true,
        thermalStatus: map.containsKey('thermalStatus') ? read('thermalStatus') : -1,
        powerSave: map['powerSave'] == true,
        isWifi: map['isWifi'] == true,
        sdkInt: read('sdkInt'),
        abis: ((map['abis'] as List<dynamic>?) ?? const <dynamic>[])
            .map((e) => e.toString())
            .toList(),
      );
    } catch (_) {
      return null;
    }
  }

  /// تنسيق الحجم: 1.5 GB أو 320 MB.
  static String formatBytes(num bytes) {
    if (bytes < 1024) return '${bytes.toInt()} B';
    final kb = bytes / 1024;
    if (kb < 1024) return '${kb.toStringAsFixed(0)} KB';
    final mb = kb / 1024;
    if (mb < 1024) return '${mb.toStringAsFixed(0)} MB';
    final gb = mb / 1024;
    return '${gb.toStringAsFixed(gb < 10 ? 2 : 1)} GB';
  }
}
