import 'dart:convert';
import 'package:flutter/services.dart' show rootBundle;
import 'package:shared_preferences/shared_preferences.dart';

enum ModelKind { text, vision }

enum ModelCategory { light, medium, large }

/// وصف نموذج في الكتالوج. الملفات الفعلية تُجلب من Hugging Face وقت العرض،
/// فلا يوجد اسم ملف مكتوب يدوياً هنا.
class CatalogModel {
  final String id;
  final String name;
  final String repo;
  final ModelKind kind;
  final ModelCategory category;
  final double minRamGb;
  final String description;
  final String license;
  final String languages;
  final bool isCustom;

  const CatalogModel({
    required this.id,
    required this.name,
    required this.repo,
    required this.kind,
    required this.category,
    required this.minRamGb,
    required this.description,
    this.license = 'غير محدد',
    this.languages = 'غير محدد',
    this.isCustom = false,
  });

  static ModelCategory _categoryFrom(String? value) {
    switch (value) {
      case 'light':
        return ModelCategory.light;
      case 'large':
        return ModelCategory.large;
      default:
        return ModelCategory.medium;
    }
  }

  factory CatalogModel.fromJson(
    Map<String, dynamic> json, {
    bool custom = false,
  }) {
    return CatalogModel(
      id: json['id'] as String,
      name: json['name'] as String,
      repo: json['repo'] as String,
      kind: (json['kind'] as String?) == 'text'
          ? ModelKind.text
          : ModelKind.vision,
      category: _categoryFrom(json['category'] as String?),
      minRamGb: (json['minRamGb'] as num?)?.toDouble() ?? 4.0,
      description: (json['description'] as String?) ?? '',
      license: (json['license'] as String?) ?? 'غير محدد',
      languages: (json['languages'] as String?) ?? 'غير محدد',
      isCustom: custom,
    );
  }

  Map<String, dynamic> toJson() => {
        'id': id,
        'name': name,
        'repo': repo,
        'kind': kind == ModelKind.text ? 'text' : 'vision',
        'category': category == ModelCategory.light
            ? 'light'
            : (category == ModelCategory.large ? 'large' : 'medium'),
        'minRamGb': minRamGb,
        'description': description,
        'license': license,
        'languages': languages,
      };
}

class ModelCatalog {
  static const String _customKey = 'local_ai_custom_models';

  /// الكتالوج الأساسي (من assets) + المستودعات التي أضافها المستخدم.
  static Future<List<CatalogModel>> load() async {
    final raw = await rootBundle.loadString('assets/models_catalog.json');
    final data = jsonDecode(raw) as Map<String, dynamic>;
    final models = <CatalogModel>[];
    for (final item in (data['models'] as List<dynamic>)) {
      models.add(CatalogModel.fromJson(item as Map<String, dynamic>));
    }
    models.addAll(await loadCustom());
    return models;
  }

  static Future<List<CatalogModel>> loadCustom() async {
    final prefs = await SharedPreferences.getInstance();
    final items = prefs.getStringList(_customKey) ?? <String>[];
    final result = <CatalogModel>[];
    for (final item in items) {
      try {
        result.add(
          CatalogModel.fromJson(
            jsonDecode(item) as Map<String, dynamic>,
            custom: true,
          ),
        );
      } catch (_) {
        // تجاهل أي عنصر تالف.
      }
    }
    return result;
  }

  static Future<void> addCustom(CatalogModel model) async {
    final prefs = await SharedPreferences.getInstance();
    final items = prefs.getStringList(_customKey) ?? <String>[];
    items.removeWhere((e) {
      try {
        return (jsonDecode(e) as Map<String, dynamic>)['id'] == model.id;
      } catch (_) {
        return true;
      }
    });
    items.add(jsonEncode(model.toJson()));
    await prefs.setStringList(_customKey, items);
  }

  static Future<void> removeCustom(String id) async {
    final prefs = await SharedPreferences.getInstance();
    final items = prefs.getStringList(_customKey) ?? <String>[];
    items.removeWhere((e) {
      try {
        return (jsonDecode(e) as Map<String, dynamic>)['id'] == id;
      } catch (_) {
        return true;
      }
    });
    await prefs.setStringList(_customKey, items);
  }
}
