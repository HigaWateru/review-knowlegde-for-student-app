import 'dart:js_interop';
import 'package:web/web.dart' as web;
import 'exam_proctor_service.dart';

ExamProctorPlatform createExamProctorPlatform() => _WebExamProctor();

class _WebExamProctor implements ExamProctorPlatform {
  JSFunction? _visibilityListener;
  JSFunction? _blurListener;
  DateTime _lastEvent = DateTime.fromMillisecondsSinceEpoch(0);

  @override
  void start(ProctorViolationCallback onViolation) {
    void emit(String type) {
      final now = DateTime.now();
      if (now.difference(_lastEvent).inMilliseconds < 1500) return;
      _lastEvent = now;
      onViolation(type, 'WEB');
    }

    _visibilityListener = ((web.Event _) {
      if (web.document.hidden) {
        emit('TAB_HIDDEN');
      }
    }).toJS;

    _blurListener = ((web.Event _) {
      emit('WINDOW_BLUR');
    }).toJS;

    web.document.addEventListener('visibilitychange', _visibilityListener);
    web.window.addEventListener('blur', _blurListener);
  }

  @override
  void stop() {
    if (_visibilityListener != null) {
      web.document.removeEventListener('visibilitychange', _visibilityListener);
      _visibilityListener = null;
    }
    if (_blurListener != null) {
      web.window.removeEventListener('blur', _blurListener);
      _blurListener = null;
    }
  }
}
