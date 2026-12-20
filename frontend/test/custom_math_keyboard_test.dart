import 'package:edu_review_app/core/widgets/math/custom_math_keyboard.dart';
import 'package:edu_review_app/core/widgets/math/math_text_renderer.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('CustomMathKeyboard inserts fraction and logarithm LaTeX snippets', (tester) async {
    final controller = TextEditingController();
    await tester.pumpWidget(MaterialApp(
      home: Scaffold(
        body: CustomMathKeyboard(controller: controller),
      ),
    ));

    // Tap fraction key in Basic (1-6) tab
    await tester.tap(find.text('a/b'));
    await tester.pumpAndSettle();
    expect(controller.text, contains(r'\frac{a}{b}'));

    // Switch to Algebra (6-12) tab and tap log key
    await tester.tap(find.text('Đại số (6–12)'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('logₐb'));
    await tester.pumpAndSettle();
    expect(controller.text, contains(r'\log_{a}{b}'));
  });

  testWidgets('MathTextRenderer renders mixed Vietnamese text and LaTeX without crashing', (tester) async {
    await tester.pumpWidget(const MaterialApp(
      home: Scaffold(
        body: MathTextRenderer(r'Tính giá trị: $\frac{1}{2} + 2^3$'),
      ),
    ));
    await tester.pumpAndSettle();
    expect(find.textContaining('Tính giá trị:'), findsOneWidget);
  });

  testWidgets('MathTextRenderer falls back gracefully on invalid LaTeX syntax', (tester) async {
    await tester.pumpWidget(const MaterialApp(
      home: Scaffold(
        body: MathTextRenderer(r'Biểu thức lỗi: $\frac{1}{$'),
      ),
    ));
    await tester.pumpAndSettle();
    expect(find.textContaining('Biểu thức lỗi:'), findsOneWidget);
  });
}
