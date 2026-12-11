class RecoveryAction {
  final String action;
  final Map<String, dynamic> params;
  final String description;

  RecoveryAction({
    required this.action,
    required this.params,
    required this.description,
  });
}

class RecoveryEngine {
  /// Diagnoses the failure and suggests a recovery action based on the last action and current screen dump.
  Future<RecoveryAction> diagnose(String lastFailedAction, String screenContent) async {
    final lowerScreen = screenContent.toLowerCase();

    // 1. Loading/spinner detected -> Wait
    if (lowerScreen.contains('loading') || lowerScreen.contains('progress') || lowerScreen.contains('spinner') || lowerScreen.contains('wait')) {
      return RecoveryAction(
        action: 'wait',
        params: {},
        description: 'يبدو أن التطبيق يحمّل، جارٍ الانتظار...',
      );
    }

    // 2. Keyboard is likely covering elements -> Press back to dismiss
    if (lowerScreen.contains('gboard') || lowerScreen.contains('keyboard')) {
      return RecoveryAction(
        action: 'press_back',
        params: {},
        description: 'قد تكون لوحة المفاتيح تحجب الشاشة، جارٍ إغلاقها.',
      );
    }

    // 3. Last action was click_text -> Try scrolling instead, or press back if stuck
    if (lastFailedAction == 'click_text' || lastFailedAction == 'click_at') {
      // Maybe we need to scroll to find it
      if (lowerScreen.contains('scrollable')) {
        return RecoveryAction(
          action: 'scroll',
          params: {'direction': 'down'},
          description: 'فشل الضغط، جارٍ التمرير للأسفل للبحث عن الهدف.',
        );
      } else {
        return RecoveryAction(
          action: 'press_back',
          params: {},
          description: 'فشل الضغط ولا يمكن التمرير، جارٍ الرجوع للمحاولة من الشاشة السابقة.',
        );
      }
    }

    // 4. Default fallback: go home if completely stuck
    if (lastFailedAction == 'open_app') {
      return RecoveryAction(
        action: 'press_home',
        params: {},
        description: 'تعذّر فتح التطبيق، جارٍ العودة للرئيسية لتجربة طريقة أخرى.',
      );
    }

    // Generic retry
    return RecoveryAction(
      action: 'press_back',
      params: {},
      description: 'فشل غير معروف، جارٍ الرجوع للتعافي.',
    );
  }
}
