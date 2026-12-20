import 'package:edu_review_app/main.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  testWidgets('App launches to Login screen with quick demo role chips', (tester) async {
    await tester.pumpWidget(const ProviderScope(child: EduReviewApp()));
    await tester.pumpAndSettle();

    expect(find.text('Ôn tập Kiến thức & Luyện thi'), findsOneWidget);
    expect(find.text('Đăng nhập'), findsOneWidget);
    expect(find.text('Admin'), findsOneWidget);
    expect(find.text('Giáo viên'), findsOneWidget);
    expect(find.text('HS Lớp 1'), findsOneWidget);
    expect(find.text('HS Lớp 6'), findsOneWidget);
  });
}
