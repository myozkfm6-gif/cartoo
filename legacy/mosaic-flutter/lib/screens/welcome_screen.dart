import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../theme/mosaic_palette.dart';

/// شاشة الترحيب: تظهر أول ما ينفتح التطبيق، وزر «دخول الاستوديو» ينقل للتطبيق.
class WelcomeScreen extends StatelessWidget {
  final WidgetBuilder nextBuilder;

  const WelcomeScreen({super.key, required this.nextBuilder});

  void _enter(BuildContext context) {
    Navigator.of(context).pushReplacement(
      PageRouteBuilder<void>(
        transitionDuration: const Duration(milliseconds: 450),
        pageBuilder: (context, animation, secondaryAnimation) =>
            nextBuilder(context),
        transitionsBuilder: (context, animation, secondaryAnimation, child) {
          return FadeTransition(opacity: animation, child: child);
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final media = MediaQuery.of(context);
    final bottomInset = media.padding.bottom;
    final topInset = media.padding.top;
    final shortSide = media.size.shortestSide;

    // أحجام تتناسب مع عرض الشاشة حتى تظهر مرتبة في كل الجوالات.
    final double buttonHeight = (shortSide * 0.15).clamp(52.0, 68.0).toDouble();
    final double fontSize = (shortSide * 0.052).clamp(18.0, 24.0).toDouble();
    final double sidePadding = (shortSide * 0.06).clamp(18.0, 32.0).toDouble();

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: const SystemUiOverlayStyle(
        statusBarColor: Colors.transparent,
        statusBarIconBrightness: Brightness.light,
        statusBarBrightness: Brightness.dark,
        systemNavigationBarColor: MosaicColors.homeLight,
        systemNavigationBarIconBrightness: Brightness.dark,
      ),
      child: Scaffold(
        backgroundColor: MosaicColors.welcomeBackground,
        body: Column(
          children: [
            Expanded(
              child: Padding(
                padding: EdgeInsets.only(top: topInset),
                child: SizedBox(
                  width: double.infinity,
                  child: Image.asset(
                    'assets/welcome.jpg',
                    fit: BoxFit.contain,
                    alignment: Alignment.topCenter,
                    filterQuality: FilterQuality.high,
                  ),
                ),
              ),
            ),
            Container(
              width: double.infinity,
              padding: EdgeInsets.fromLTRB(
                sidePadding,
                sidePadding * 0.9,
                sidePadding,
                sidePadding * 0.9 + bottomInset,
              ),
              decoration: const BoxDecoration(
                color: MosaicColors.homeLight,
                borderRadius: BorderRadius.vertical(top: Radius.circular(32)),
              ),
              child: Center(
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 460),
                  child: SizedBox(
                    width: double.infinity,
                    height: buttonHeight,
                    child: FilledButton(
                      onPressed: () => _enter(context),
                      style: FilledButton.styleFrom(
                        backgroundColor: MosaicColors.homeDark,
                        foregroundColor: MosaicColors.homeLight,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(buttonHeight / 2),
                        ),
                        elevation: 0,
                      ),
                      child: Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Text(
                            'دخول الاستوديو',
                            style: TextStyle(
                              fontSize: fontSize,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          const SizedBox(width: 10),
                          const Icon(Icons.arrow_back_rounded),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
