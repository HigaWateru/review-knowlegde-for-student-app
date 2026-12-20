import 'dart:typed_data';
import 'package:edu_review_app/core/storage/draft_cache.dart';
import 'package:edu_review_app/core/widgets/math/essay_answer_input.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  test('DraftCache saves, reads and clears local attempt drafts', () async {
    final cache = DraftCache();
    await cache.saveAnswer(7, 12, {'selectedOption': 'C'});
    final restored = await cache.readAnswer(7, 12);
    expect(restored?['selectedOption'], 'C');

    await cache.clearAttempt(7);
    expect(await cache.readAnswer(7, 12), isNull);
  });

  testWidgets('EssayAnswerInput switches across LaTeX, Handwriting Canvas and Photo Upload modes', (tester) async {
    Map<String, dynamic>? latest;
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: SingleChildScrollView(
          child: EssayAnswerInput(
            initialText: '',
            onUploadImage: (Uint8List _, String __) async => 'mock/key.png',
            onChanged: (v) => latest = v,
          ),
        ),
      ),
    ));

    // Mode 0: LaTeX typing
    expect(find.text('Gõ LaTeX'), findsOneWidget);
    await tester.enterText(find.byType(TextField), r'x = 4');
    expect(latest?['textLatex'], 'x = 4');

    // Mode 1: Handwriting canvas
    await tester.tap(find.text('Vẽ tay'));
    await tester.pumpAndSettle();
    expect(find.text('Đính kèm nét vẽ'), findsOneWidget);

    // Mode 2: Photo upload
    await tester.tap(find.text('Chụp/Tải ảnh'));
    await tester.pumpAndSettle();
    expect(find.text('Chọn ảnh từ thiết bị'), findsOneWidget);
    expect(find.text('Chụp bằng camera'), findsOneWidget);
  });
}
