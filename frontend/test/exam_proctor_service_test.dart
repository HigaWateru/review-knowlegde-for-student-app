import 'package:edu_review_app/core/proctor/exam_proctor_service.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('ExamProctorService stays completely inactive in OPEN mode', () {
    final service = ExamProctorService();
    service.startForMode(examMode: 'OPEN', onViolation: (_, __) {});
    expect(service.isActive, isFalse);
    service.stop();
  });

  test('ExamProctorService activates in CLOSED mode and stops cleanly', () {
    final service = ExamProctorService();
    service.startForMode(examMode: 'CLOSED', onViolation: (_, __) {});
    expect(service.isActive, isTrue);
    service.stop();
    expect(service.isActive, isFalse);
  });
}
