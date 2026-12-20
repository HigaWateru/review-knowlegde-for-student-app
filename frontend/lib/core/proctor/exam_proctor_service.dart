import 'exam_proctor_stub.dart'
    if (dart.library.js_interop) 'exam_proctor_web.dart'
    if (dart.library.io) 'exam_proctor_mobile.dart';

typedef ProctorViolationCallback = void Function(String eventType, String platform);

/// Cross-platform basic proctoring service for CLOSED exams (SPEC §3.5, FR-ATT-06).
/// Completely inactive in OPEN mode.
abstract class ExamProctorPlatform {
  void start(ProctorViolationCallback onViolation);
  void stop();
}

class ExamProctorService {
  ExamProctorPlatform? _platform;
  bool _active = false;

  bool get isActive => _active;

  void startForMode({required String examMode, required ProctorViolationCallback onViolation}) {
    stop();
    if (examMode != 'CLOSED') {
      // OPEN mode disables proctoring completely (AGENTS.md §3.5)
      return;
    }
    _platform = createExamProctorPlatform();
    _platform!.start(onViolation);
    _active = true;
  }

  void stop() {
    _platform?.stop();
    _platform = null;
    _active = false;
  }
}
