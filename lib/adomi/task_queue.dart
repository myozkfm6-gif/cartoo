import 'dart:async';

/// رمز إلغاء بسيط تفحصه المهام الطويلة بين الخطوات.
class CancelToken {
  bool _cancelled = false;
  bool get isCancelled => _cancelled;
  void cancel() => _cancelled = true;
}

/// طابور مهام: مهمة واحدة في اللحظة، مع إمكانية الإلغاء الفوري.
class TaskQueue {
  TaskQueue._();
  static final TaskQueue instance = TaskQueue._();

  Future<void> _tail = Future<void>.value();
  CancelToken? _current;
  String? currentName;

  bool get isBusy => _current != null;

  /// هل أُلغيت المهمة الحالية؟ (تستخدمها الخطوات الطويلة).
  bool get isCancelledNow => _current?.isCancelled ?? false;

  Future<T> run<T>(
    String name,
    Future<T> Function(CancelToken token) job,
  ) async {
    final previous = _tail;
    final done = Completer<void>();
    _tail = done.future;
    await previous;
    final token = CancelToken();
    _current = token;
    currentName = name;
    try {
      return await job(token);
    } finally {
      _current = null;
      currentName = null;
      done.complete();
    }
  }

  void cancelCurrent() => _current?.cancel();
}
