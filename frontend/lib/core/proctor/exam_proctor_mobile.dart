import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'exam_proctor_service.dart';

ExamProctorPlatform createExamProctorPlatform() => _MobileExamProctor();

class _MobileExamProctor with WidgetsBindingObserver implements ExamProctorPlatform {
  ProctorViolationCallback? _callback;
  DateTime _lastEvent = DateTime.fromMillisecondsSinceEpoch(0);

  @override
  void start(ProctorViolationCallback onViolation) {
    _callback = onViolation;
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void stop() {
    WidgetsBinding.instance.removeObserver(this);
    _callback = null;
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused) {
      final now = DateTime.now();
      if (now.difference(_lastEvent).inMilliseconds < 1500) return;
      _lastEvent = now;
      final platform = defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID';
      _callback?.call('APP_BACKGROUNDED', platform);
    }
  }
}
