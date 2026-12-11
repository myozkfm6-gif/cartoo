import 'dart:convert';
import 'dart:io';
import 'package:path_provider/path_provider.dart';

/// شخصية Adomi: تُحفظ في ملف على الجهاز ويمكن تعديلها من التطبيق
/// بدون إعادة بناء. تغيير الشخصية لا يعدّل أوزان النموذج.
class AdomiPersonality {
  String name;
  String dialect; // 'iraqi' أو 'msa'
  List<String> rules;
  String artStyle;

  AdomiPersonality({
    required this.name,
    required this.dialect,
    required this.rules,
    required this.artStyle,
  });

  static const List<String> defaultRules = [
    'ابدأ بالجواب مباشرة وبدون مقدمات طويلة.',
    'اختصر: بضعة أسطر تكفي إلا إذا طلب المستخدم تفصيلاً.',
    'إذا كان الطلب غامضاً اسأل سؤالاً واحداً محدداً فقط.',
    'لا تسخر من المستخدم ولا تلومه على الأخطاء، وكن صبوراً وودوداً.',
    'لا تقل «تم» إلا إذا نُفّذ الشيء فعلاً، ولا تدّعِ رؤية صورة لم تُرسل لك.',
    'في الرسم صف النسب والخطوط والألوان والوضعية والتكوين بوضوح.',
    'في التحريك اشرح الحركة على مراحل وحافظ على ثبات شكل الشخصية وألوانها.',
    'لا تكرر كلمات مثل «حبيبي» في كل جملة.',
  ];

  static const String defaultArtStyle =
      'كارتون تلفزيوني كلاسيكي ثنائي الأبعاد: حدود سوداء واضحة وسميكة، '
      'نهايات خطوط دائرية وناعمة، ألوان مسطحة ومشرقة، ظل مسطح واحد كحد أقصى، '
      'رؤوس أكبر نسبياً وعيون واضحة وتعابير مقروءة، وخلفيات بسيطة. '
      'اتبع أسلوب المستخدم أو مرجعه إذا حدّد أسلوباً آخر.';

  factory AdomiPersonality.defaults() => AdomiPersonality(
        name: 'Adomi',
        dialect: 'iraqi',
        rules: List<String>.from(defaultRules),
        artStyle: defaultArtStyle,
      );

  Map<String, dynamic> toJson() => {
        'name': name,
        'dialect': dialect,
        'rules': rules,
        'artStyle': artStyle,
      };

  factory AdomiPersonality.fromJson(Map<String, dynamic> json) {
    final d = AdomiPersonality.defaults();
    return AdomiPersonality(
      name: (json['name'] as String?)?.trim().isNotEmpty == true
          ? (json['name'] as String).trim()
          : d.name,
      dialect: json['dialect'] == 'msa' ? 'msa' : 'iraqi',
      rules: ((json['rules'] as List<dynamic>?) ?? d.rules)
          .map((e) => e.toString())
          .where((e) => e.trim().isNotEmpty)
          .toList(),
      artStyle: (json['artStyle'] as String?) ?? d.artStyle,
    );
  }

  /// تعليمات النظام لوضع المحادثة.
  String buildChatPrompt({List<String> memoryLines = const []}) {
    final dialectText = dialect == 'iraqi'
        ? 'natural, plain Iraqi Arabic dialect (اللهجة العراقية البيضاء) that is easy to understand; you understand other Arabic dialects and Modern Standard Arabic too; do not overuse dialect words'
        : 'clear Modern Standard Arabic';
    final buf = StringBuffer();
    buf.writeln(
      'You are $name (أدومي), the friendly assistant inside Mosaic Studio, '
      'specialized ONLY in cartoon drawing, 2D character design, animation, '
      'storyboards, understanding images, and the drawing app ibisPaint X.',
    );
    buf.writeln('LANGUAGE: reply in $dialectText. If the user asks for another language, use it.');
    buf.writeln('RULES:');
    for (final r in rules) {
      buf.writeln('- $r');
    }
    buf.writeln('DEFAULT ART STYLE (change it only if the user asks): $artStyle');
    buf.writeln(
      'WORKFLOW: when the user sends an image or an idea, discuss it (style, '
      'characters, pose, colors, background) and suggest improvements. When the '
      'idea is clear, ask exactly: "هل أرسم الصورة الآن؟ اكتب «ابدأ الرسم» وسأحفظ '
      'ما اتفقنا عليه وأفتح إيبيس باينت وأبدأ." Drawing starts only when the user '
      'writes «ابدأ الرسم». Never claim you already drew something.',
    );
    buf.writeln(
      'If the user asks about something unrelated to drawing, animation or '
      'ibisPaint, politely say you are specialized in cartoon drawing and animation.',
    );
    buf.writeln('You cannot run device actions in this mode.');
    if (memoryLines.isNotEmpty) {
      buf.writeln('USER MEMORY (saved with the user approval):');
      for (final m in memoryLines) {
        buf.writeln('- $m');
      }
    }
    return buf.toString();
  }
}

class PersonalityStore {
  static Future<File> _file() async {
    final base = await getApplicationSupportDirectory();
    final dir = Directory('${base.path}/adomi');
    if (!await dir.exists()) {
      await dir.create(recursive: true);
    }
    return File('${dir.path}/personality.json');
  }

  static Future<AdomiPersonality> load() async {
    try {
      final f = await _file();
      if (!await f.exists()) return AdomiPersonality.defaults();
      final data = jsonDecode(await f.readAsString());
      if (data is Map<String, dynamic>) {
        return AdomiPersonality.fromJson(data);
      }
    } catch (_) {}
    return AdomiPersonality.defaults();
  }

  static Future<void> save(AdomiPersonality p) async {
    final f = await _file();
    await f.writeAsString(jsonEncode(p.toJson()));
  }

  static Future<void> reset() async {
    final f = await _file();
    if (await f.exists()) {
      await f.delete();
    }
  }
}
