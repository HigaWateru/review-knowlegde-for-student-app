import 'exam_proctor_service.dart';

ExamProctorPlatform createExamProctorPlatform() => _NoopProctor();

class _NoopProctor implements ExamProctorPlatform {
  @override
  void start(ProctorViolationCallback onViolation) {}

  @override
  void stop() {}
}
