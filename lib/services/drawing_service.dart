import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;
import 'package:path_provider/path_provider.dart';
import 'ai_service.dart';

/// عنصر رسم واحد بإحداثيات منسّبة على لوحة 1000×1000 (الأصل أعلى اليسار).
class DrawingShape {
  final String name;
  final List<List<double>> points; // [[x, y], ...]
  const DrawingShape(this.name, this.points);

  double get length {
    var total = 0.0;
    for (var i = 1; i < points.length; i++) {
      final dx = points[i][0] - points[i - 1][0];
      final dy = points[i][1] - points[i - 1][1];
      total += math.sqrt(dx * dx + dy * dy);
    }
    return total;
  }
}

class DrawingPlan {
  final String title;
  final String description;
  final List<DrawingShape> shapes;
  const DrawingPlan(this.title, this.description, this.shapes);

  Map<String, dynamic> toJson() => {
        'title': title,
        'description': description,
        'shapes': [
          for (final s in shapes) {'name': s.name, 'points': s.points},
        ],
      };

  factory DrawingPlan.fromSimpleJson(Map<String, dynamic> json) {
    final shapes = <DrawingShape>[];
    for (final item in (json['shapes'] as List<dynamic>? ?? const [])) {
      if (item is! Map) continue;
      final pts = <List<double>>[];
      for (final p in (item['points'] as List<dynamic>? ?? const [])) {
        if (p is List && p.length >= 2) {
          pts.add([(p[0] as num).toDouble(), (p[1] as num).toDouble()]);
        }
      }
      if (pts.length >= 2) {
        shapes.add(DrawingShape((item['name'] ?? '').toString(), pts));
      }
    }
    return DrawingPlan(
      (json['title'] ?? 'رسم').toString(),
      (json['description'] ?? '').toString(),
      shapes,
    );
  }
}

class DrawingPlanResult {
  final DrawingPlan? plan;
  final String? error;
  const DrawingPlanResult({this.plan, this.error});
}

/// يحوّل نقاش المحادثة إلى خطة رسم قابلة للتنفيذ، ويحفظها على الجهاز.
class DrawingService {
  final AiService _ai;
  DrawingService(this._ai);

  static bool isStartDrawing(String text) {
    return RegExp(r'(ابد[اأي]|ابدء|ابدئ)\s*(ب)?(ال)?رسم').hasMatch(text);
  }

  static const String _system = '''
You are a drawing planner for a 2D cartoon/animation drawing app.
Read the discussion (and the reference image if given) and produce a LINE-ART drawing plan.
Return ONLY one JSON object, no explanations, no markdown.

Canvas: a square from 0 to 1000 on both axes. Origin (0,0) is the top-left corner. x goes right, y goes down.
Draw outlines only (no colors). Keep every shape inside 40..960. Use at most 45 shapes.
Start with the big shapes (head, body), then details (eyes, mouth, hair, clothes).

Allowed shape types:
- {"name": "...", "type": "circle", "cx": 500, "cy": 400, "r": 200}
- {"name": "...", "type": "ellipse", "cx": 500, "cy": 400, "rx": 200, "ry": 150}
- {"name": "...", "type": "rect", "x": 300, "y": 300, "w": 200, "h": 150}
- {"name": "...", "type": "polyline", "points": [[x1,y1],[x2,y2],[x3,y3]]}
- {"name": "...", "type": "polygon", "points": [[x1,y1],[x2,y2],[x3,y3]]}
- {"name": "...", "type": "curve", "points": [[x1,y1],[cx,cy],[x2,y2]]}   (quadratic curve with one control point)

Output format:
{"title": "short Arabic title", "description": "one Arabic sentence", "shapes": [ ... ]}
''';

  Future<DrawingPlanResult> createPlan({
    required String transcript,
    List<String> imagePaths = const [],
  }) async {
    try {
      final raw = await _ai.completeOnce(
        system: _system,
        user: 'الحوار والتفاصيل المتفق عليها:\n$transcript\n\n'
            'أنشئ خطة الرسم الآن بصيغة JSON فقط.',
        imagePaths: imagePaths,
        maxTokens: 2500,
        temperature: 0.3,
      );
      final plan = parsePlan(raw);
      if (plan == null || plan.shapes.isEmpty) {
        return const DrawingPlanResult(
          error: 'تعذّر فهم خطة الرسم من رد النموذج. جرّب مرة أخرى أو وضّح الوصف أكثر.',
        );
      }
      return DrawingPlanResult(plan: plan);
    } catch (e) {
      return DrawingPlanResult(
        error: 'تعذّر إنشاء خطة الرسم: ${e.toString().replaceFirst('Exception: ', '')}',
      );
    }
  }

  /// يستخرج أول كائن JSON من رد النموذج ويحوّل الأشكال إلى نقاط.
  static DrawingPlan? parsePlan(String raw) {
    var text = raw.trim();
    text = text.replaceAll(RegExp(r'```[a-zA-Z]*'), '').replaceAll('```', '');
    final start = text.indexOf('{');
    final end = text.lastIndexOf('}');
    if (start < 0 || end <= start) return null;
    Map<String, dynamic> json;
    try {
      json = jsonDecode(text.substring(start, end + 1)) as Map<String, dynamic>;
    } catch (_) {
      return null;
    }

    double clamp(num v) => v.toDouble().clamp(0.0, 1000.0).toDouble();
    List<List<double>> ellipse(double cx, double cy, double rx, double ry) {
      final pts = <List<double>>[];
      const steps = 64;
      for (var i = 0; i <= steps; i++) {
        final a = -math.pi / 2 + 2 * math.pi * i / steps;
        pts.add([clamp(cx + rx * math.cos(a)), clamp(cy + ry * math.sin(a))]);
      }
      return pts;
    }

    List<List<double>> readPoints(dynamic value) {
      final pts = <List<double>>[];
      if (value is List) {
        for (final p in value) {
          if (p is List && p.length >= 2 && p[0] is num && p[1] is num) {
            pts.add([clamp(p[0] as num), clamp(p[1] as num)]);
          }
        }
      }
      return pts;
    }

    final shapes = <DrawingShape>[];
    final items = json['shapes'];
    if (items is! List) return null;
    for (final item in items.take(60)) {
      if (item is! Map) continue;
      final type = (item['type'] ?? '').toString();
      final name = (item['name'] ?? '').toString();
      num? n(String key) => item[key] is num ? item[key] as num : null;
      List<List<double>> pts = [];

      switch (type) {
        case 'circle':
          final cx = n('cx'), cy = n('cy'), r = n('r');
          if (cx != null && cy != null && r != null && r > 0) {
            pts = ellipse(cx.toDouble(), cy.toDouble(), r.toDouble(), r.toDouble());
          }
          break;
        case 'ellipse':
          final cx = n('cx'), cy = n('cy'), rx = n('rx'), ry = n('ry');
          if (cx != null && cy != null && rx != null && ry != null && rx > 0 && ry > 0) {
            pts = ellipse(cx.toDouble(), cy.toDouble(), rx.toDouble(), ry.toDouble());
          }
          break;
        case 'rect':
          final x = n('x'), y = n('y'), w = n('w'), h = n('h');
          if (x != null && y != null && w != null && h != null) {
            pts = [
              [clamp(x), clamp(y)],
              [clamp(x + w), clamp(y)],
              [clamp(x + w), clamp(y + h)],
              [clamp(x), clamp(y + h)],
              [clamp(x), clamp(y)],
            ];
          }
          break;
        case 'polyline':
          pts = readPoints(item['points']);
          break;
        case 'polygon':
          pts = readPoints(item['points']);
          if (pts.length >= 3) pts.add(List<double>.from(pts.first));
          break;
        case 'curve':
          final c = readPoints(item['points']);
          if (c.length == 3) {
            const steps = 24;
            for (var i = 0; i <= steps; i++) {
              final t = i / steps;
              final a = (1 - t) * (1 - t);
              final b = 2 * (1 - t) * t;
              final d = t * t;
              pts.add([
                a * c[0][0] + b * c[1][0] + d * c[2][0],
                a * c[0][1] + b * c[1][1] + d * c[2][1],
              ]);
            }
          } else {
            pts = c;
          }
          break;
      }
      if (pts.length >= 2) shapes.add(DrawingShape(name, pts));
    }
    return DrawingPlan(
      (json['title'] ?? 'رسم').toString(),
      (json['description'] ?? '').toString(),
      shapes,
    );
  }

  /// يحفظ الخطة والنقاش والصورة المرجعية في مجلد التطبيق.
  static Future<String> savePlan({
    required DrawingPlan plan,
    required String transcript,
    List<String> imagePaths = const [],
  }) async {
    final base = await getApplicationSupportDirectory();
    final dir = Directory(
      '${base.path}/drawings/${DateTime.now().millisecondsSinceEpoch}',
    );
    await dir.create(recursive: true);
    await File('${dir.path}/plan.json').writeAsString(jsonEncode(plan.toJson()));
    await File('${dir.path}/discussion.txt').writeAsString(transcript);
    if (imagePaths.isNotEmpty) {
      final src = File(imagePaths.first);
      if (await src.exists()) {
        final dot = imagePaths.first.lastIndexOf('.');
        final ext = dot < 0 ? 'png' : imagePaths.first.substring(dot + 1);
        await src.copy('${dir.path}/reference.$ext');
      }
    }
    return dir.path;
  }
}
