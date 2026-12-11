/// سجل أحداث تقني خفيف بدون أي محتوى شخصي (لا رسائل ولا صور).
class Diagnostics {
  static final List<String> _events = <String>[];

  static void log(String event) {
    final t = DateTime.now();
    final stamp =
        '${t.hour.toString().padLeft(2, '0')}:${t.minute.toString().padLeft(2, '0')}:${t.second.toString().padLeft(2, '0')}';
    _events.add('$stamp  $event');
    if (_events.length > 120) {
      _events.removeRange(0, _events.length - 120);
    }
  }

  static List<String> get events => List<String>.unmodifiable(_events);

  static void clear() => _events.clear();
}
