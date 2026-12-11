import 'package:flutter/material.dart';

/// ألوان «استوديو موزاييك».
/// لكل قسم لونان متناسقان: لون غامق ولون فاتح.
class MosaicColors {
  MosaicColors._();

  // الرئيسية والمحادثة: صنوبر ملكي + عاج دافئ
  static const Color homeDark = Color(0xFF0E4027);
  static const Color homeLight = Color(0xFFF7F1E5);

  // الإعدادات: أزرق ماريان + ورق بردي
  static const Color settingsDark = Color(0xFF2B4492);
  static const Color settingsLight = Color(0xFFE5E2C5);

  // سجل المهام: أحمر ميلانو + رخام كرارا
  static const Color historyDark = Color(0xFFBB040B);
  static const Color historyLight = Color(0xFFEFEDE7);

  // الإعداد الأولي: تركواز عميق + ميموزا
  static const Color setupDark = Color(0xFF01545A);
  static const Color setupLight = Color(0xFFFFCA4D);

  // القائمة الجانبية: خشب عتيق + كريمي ناعم
  static const Color drawerDark = Color(0xFF39191A);
  static const Color drawerLight = Color(0xFFFFFBD6);

  // ألوان مشتقة لكل قسم (نص، خلفية، حدود، الوضع الداكن، تدرجات)
  static const Color homeText = Color(0xFF061D12);
  static const Color homeBg = Color(0xFFF7F1E5);
  static const Color homeBorder = Color(0xFFCDD1C3);
  static const Color homeDarkBg = Color(0xFF061A10);
  static const Color homeDarkSurface = Color(0xFF082617);
  static const Color homeDarkBorder = Color(0xFF39624E);
  static const Color homeMid = Color(0xFF6B8773);
  static const Color homeMidLight = Color(0xFFA5B3A2);

  static const Color settingsText = Color(0xFF131F42);
  static const Color settingsBg = Color(0xFFE5E2C5);
  static const Color settingsBorder = Color(0xFFC4C6BC);
  static const Color settingsDarkBg = Color(0xFF111B3A);
  static const Color settingsDarkSurface = Color(0xFF1A2958);
  static const Color settingsDarkBorder = Color(0xFF5166A6);
  static const Color settingsMid = Color(0xFF7583A6);
  static const Color settingsMidLight = Color(0xFFA4ABB3);

  static const Color historyText = Color(0xFF540205);
  static const Color historyBg = Color(0xFFEFEDE7);
  static const Color historyBorder = Color(0xFFE6C3BF);
  static const Color historyDarkBg = Color(0xFF4B0204);
  static const Color historyDarkSurface = Color(0xFF700207);
  static const Color historyDarkBorder = Color(0xFFC73137);
  static const Color historyMid = Color(0xFFD06163);
  static const Color historyMidLight = Color(0xFFDD9B9A);

  static const Color setupText = Color(0xFF002628);
  static const Color setupBg = Color(0xFFFFF0CD);
  static const Color setupBorder = Color(0xFFD1D4B8);
  static const Color setupDarkBg = Color(0xFF002224);
  static const Color setupDarkSurface = Color(0xFF013236);
  static const Color setupDarkBorder = Color(0xFF2F7378);
  static const Color setupMid = Color(0xFF678355);
  static const Color setupMidLight = Color(0xFFA6A152);
  static const Color drawerText = Color(0xFF1A0B0C);
  static const Color drawerBg = Color(0xFFFFFBD6);
  static const Color drawerBorder = Color(0xFFDBD2B4);
  static const Color drawerDarkBg = Color(0xFF170A0A);
  static const Color drawerDarkSurface = Color(0xFF220F10);
  static const Color drawerDarkBorder = Color(0xFF5D4243);
  static const Color drawerMid = Color(0xFF887365);
  static const Color drawerMidLight = Color(0xFFBAAC94);

  // شاشة الترحيب (نفس لون خلفية الصورة)
  static const Color welcomeBackground = Color(0xFF0E3B27);
}

class MosaicPalette {
  final Color dark;
  final Color light;

  /// نسبة المزج مع الأبيض لخلفية الشاشة (للألوان الصارخة مثل الميموزا).
  final double backgroundWhiteMix;

  const MosaicPalette({
    required this.dark,
    required this.light,
    this.backgroundWhiteMix = 0,
  });

  static const MosaicPalette home = MosaicPalette(
    dark: MosaicColors.homeDark,
    light: MosaicColors.homeLight,
  );
  static const MosaicPalette settings = MosaicPalette(
    dark: MosaicColors.settingsDark,
    light: MosaicColors.settingsLight,
  );
  static const MosaicPalette history = MosaicPalette(
    dark: MosaicColors.historyDark,
    light: MosaicColors.historyLight,
  );
  static const MosaicPalette setup = MosaicPalette(
    dark: MosaicColors.setupDark,
    light: MosaicColors.setupLight,
    backgroundWhiteMix: 0.72,
  );
  static const MosaicPalette drawer = MosaicPalette(
    dark: MosaicColors.drawerDark,
    light: MosaicColors.drawerLight,
  );

  Color get _lightBackground =>
      Color.lerp(light, Colors.white, backgroundWhiteMix) ?? light;

  /// لون النص الأساسي: درجة داكنة جداً من اللون الغامق.
  Color get _text => Color.lerp(dark, Colors.black, 0.55) ?? dark;

  ThemeData themeFor(ThemeData base) {
    final isDark = base.brightness == Brightness.dark;

    final Color background = isDark
        ? (Color.lerp(dark, Colors.black, 0.6) ?? dark)
        : _lightBackground;
    final Color surface = isDark
        ? (Color.lerp(dark, Colors.black, 0.4) ?? dark)
        : (Color.lerp(_lightBackground, Colors.white, 0.55) ?? Colors.white);
    final Color primary = isDark ? light : dark;
    final Color onPrimary = isDark ? dark : _lightBackground;
    final Color onSurface = isDark ? _lightBackground : _text;
    final Color secondary = Color.lerp(dark, light, isDark ? 0.55 : 0.4) ?? dark;
    final Color outline = Color.lerp(surface, onSurface, 0.18) ?? onSurface;

    final scheme = (isDark ? const ColorScheme.dark() : const ColorScheme.light())
        .copyWith(
      primary: primary,
      onPrimary: onPrimary,
      secondary: secondary,
      onSecondary: onPrimary,
      surface: surface,
      onSurface: onSurface,
      surfaceContainerHighest: Color.lerp(surface, onSurface, 0.08),
      outline: outline,
      error: const Color(0xFFBB040B),
    );

    return base.copyWith(
      colorScheme: scheme,
      primaryColor: primary,
      scaffoldBackgroundColor: background,
      cardTheme: base.cardTheme.copyWith(
        color: surface,
        surfaceTintColor: Colors.transparent,
      ),
      appBarTheme: base.appBarTheme.copyWith(
        backgroundColor: Colors.transparent,
        foregroundColor: onSurface,
        iconTheme: IconThemeData(color: onSurface),
      ),
      dividerColor: outline,
    );
  }

  /// يغلّف [child] بثيم هذا القسم.
  Widget wrap(BuildContext context, Widget child) {
    return Theme(
      data: themeFor(Theme.of(context)),
      child: child,
    );
  }
}
