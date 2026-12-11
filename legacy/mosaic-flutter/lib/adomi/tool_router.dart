import '../models/agent_action.dart';

class ToolSpec {
  final String description;

  /// اسم الحقل ← النوع: s نص، i عدد صحيح، n رقم، b منطقي. إضافة ? تعني اختياري.
  final Map<String, String> params;
  final List<String> oneOf;
  final bool requiresConfirmation;

  const ToolSpec(
    this.description,
    this.params, {
    this.oneOf = const [],
    this.requiresConfirmation = false,
  });
}

/// موجّه الأدوات: قائمة مسموح بها فقط + تحقق من المدخلات + طلب تأكيد للمؤثر.
class ToolRouter {
  static const Map<String, ToolSpec> tools = {
    'open_app': ToolSpec('فتح تطبيق', {'app_name': 's'}),
    'open_ibispaint': ToolSpec('فتح إيبيس باينت', {}),
    'ibispaint_new_canvas': ToolSpec('إنشاء لوحة جديدة', {'draw_circle': 'b?'}),
    'ibispaint_draw_plan': ToolSpec('رسم خطة محفوظة', {'plan_json': 's'}),
    'launch_package': ToolSpec('تشغيل حزمة', {'package_name': 's'}),
    'make_call': ToolSpec(
      'اتصال هاتفي',
      {'contact_name': 's?', 'phone_number': 's?'},
      oneOf: ['contact_name', 'phone_number'],
      requiresConfirmation: true,
    ),
    'send_sms': ToolSpec(
      'إرسال رسالة نصية',
      {'contact_name': 's?', 'phone_number': 's?', 'message': 's'},
      oneOf: ['contact_name', 'phone_number'],
      requiresConfirmation: true,
    ),
    'send_email': ToolSpec(
      'إرسال بريد',
      {'to': 's', 'subject': 's?', 'body': 's?'},
      requiresConfirmation: true,
    ),
    'search_contact': ToolSpec('بحث في جهات الاتصال', {'query': 's'}),
    'set_alarm': ToolSpec('ضبط منبّه', {'hour': 'i', 'minute': 'i', 'label': 's?'}),
    'set_timer': ToolSpec('ضبط مؤقّت', {'seconds': 'i', 'label': 's?'}),
    'set_volume': ToolSpec('ضبط الصوت', {'level': 'i'}),
    'set_brightness': ToolSpec('ضبط السطوع', {'level': 'i'}),
    'run_adb_command': ToolSpec(
      'أمر ADB',
      {'command': 's'},
      requiresConfirmation: true,
    ),
    'open_url': ToolSpec('فتح رابط', {'url': 's'}),
    'read_screen': ToolSpec('قراءة الشاشة', {}),
    'click_element': ToolSpec('ضغط عنصر', {'text': 's'}),
    'type_on_screen': ToolSpec('كتابة', {'text': 's', 'field_hint': 's?'}),
    'scroll_screen': ToolSpec('تمرير', {'direction': 's?'}),
    'press_back': ToolSpec('رجوع', {}),
    'execute_task': ToolSpec('مهمة متعددة الخطوات', {'goal': 's?'}),
    'read_notifications': ToolSpec('قراءة الإشعارات', {}),
    'general_query': ToolSpec('سؤال عام', {}),
  };

  static bool _typeOk(String type, dynamic value) {
    switch (type) {
      case 's':
        return value is String;
      case 'i':
        return value is num && value == value.toInt();
      case 'n':
        return value is num;
      case 'b':
        return value is bool;
    }
    return false;
  }

  /// يعيد رسالة خطأ إن كان الأمر غير مسموح أو غير صالح، وإلا null.
  static String? validate(AgentAction action) {
    final spec = tools[action.action];
    if (spec == null) {
      return 'الأداة «${action.action}» غير مسموح بها.';
    }
    for (final entry in spec.params.entries) {
      final optional = entry.value.endsWith('?');
      final type = optional ? entry.value.substring(0, entry.value.length - 1) : entry.value;
      final value = action.params[entry.key];
      if (value == null) {
        if (!optional) return 'الحقل «${entry.key}» مطلوب للأداة ${action.action}.';
        continue;
      }
      if (!_typeOk(type, value)) {
        return 'نوع الحقل «${entry.key}» غير صحيح.';
      }
    }
    if (spec.oneOf.isNotEmpty &&
        !spec.oneOf.any((k) => (action.params[k] as String?)?.trim().isNotEmpty == true)) {
      return 'يلزم تحديد أحد الحقول: ${spec.oneOf.join(' أو ')}.';
    }
    final level = action.params['level'];
    if (level is num && (level < 0 || level > 100)) {
      return 'قيمة المستوى يجب أن تكون بين 0 و100.';
    }
    return null;
  }

  static bool needsConfirmation(AgentAction action) =>
      tools[action.action]?.requiresConfirmation ?? false;

  static String confirmationText(AgentAction action) {
    final spec = tools[action.action];
    final details = action.params.entries
        .where((e) => e.value is String && (e.value as String).length < 120)
        .map((e) => '${e.key}: ${e.value}')
        .join('\n');
    return 'سينفّذ المساعد: ${spec?.description ?? action.action}'
        '${details.isEmpty ? '' : '\n$details'}\n\nهل توافق؟';
  }
}
