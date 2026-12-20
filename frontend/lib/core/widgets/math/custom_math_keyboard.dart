import 'package:flutter/material.dart';
import 'math_text_renderer.dart';

/// 3-Tab Custom Math Keyboard designed for Grades 1 through 12 (SPEC §3.4).
/// Inserts standard LaTeX snippets wrapped in `$...$` with live preview.
class CustomMathKeyboard extends StatefulWidget {
  final TextEditingController controller;
  final VoidCallback? onChanged;

  const CustomMathKeyboard({
    super.key,
    required this.controller,
    this.onChanged,
  });

  @override
  State<CustomMathKeyboard> createState() => _CustomMathKeyboardState();
}

class _CustomMathKeyboardState extends State<CustomMathKeyboard> with SingleTickerProviderStateMixin {
  late final TabController _tabController;

  static const _basicKeys = [
    _MathKey('a/b', r'$\frac{a}{b}$'),
    _MathKey('x²', r'$x^{2}$'),
    _MathKey('xⁿ', r'$x^{n}$'),
    _MathKey('√x', r'$\sqrt{x}$'),
    _MathKey('×', r'$\times$'),
    _MathKey('÷', r'$\div$'),
    _MathKey('≤', r'$\le$'),
    _MathKey('≥', r'$\ge$'),
    _MathKey('≠', r'$\ne$'),
    _MathKey('°', r'$^\circ$'),
    _MathKey('%', r'$\%$'),
    _MathKey('+', '+'),
    _MathKey('-', '-'),
    _MathKey('=', '='),
    _MathKey('(', '('),
    _MathKey(')', ')'),
  ];

  static const _algebraKeys = [
    _MathKey('ⁿ√x', r'$\sqrt[n]{x}$'),
    _MathKey('logₐb', r'$\log_{a}{b}$'),
    _MathKey('ln', r'$\ln{x}$'),
    _MathKey('|x|', r'$|x|$'),
    _MathKey('±', r'$\pm$'),
    _MathKey('∞', r'$\infty$'),
    _MathKey('∑', r'$\sum_{i=1}^{n}$'),
    _MathKey('∫', r'$\int_{a}^{b}$'),
    _MathKey('lim', r'$\lim_{x \to 0}$'),
    _MathKey('sin', r'$\sin x$'),
    _MathKey('cos', r'$\cos x$'),
    _MathKey('tan', r'$\tan x$'),
    _MathKey('π', r'$\pi$'),
  ];

  static const _geometryKeys = [
    _MathKey('∈', r'$\in$'),
    _MathKey('∉', r'$\notin$'),
    _MathKey('⊂', r'$\subset$'),
    _MathKey('∪', r'$\cup$'),
    _MathKey('∩', r'$\cap$'),
    _MathKey('∅', r'$\emptyset$'),
    _MathKey('∀', r'$\forall$'),
    _MathKey('∃', r'$\exists$'),
    _MathKey('⇒', r'$\Rightarrow$'),
    _MathKey('⇔', r'$\Leftrightarrow$'),
    _MathKey('∠ABC', r'$\widehat{ABC}$'),
    _MathKey('AB̅', r'$\overline{AB}$'),
    _MathKey('⊥', r'$\perp$'),
    _MathKey('∥', r'$\parallel$'),
    _MathKey('△', r'$\triangle$'),
  ];

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: 3, vsync: this);
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  void _insert(String snippet) {
    final c = widget.controller;
    final sel = c.selection;
    final text = c.text;
    final insertAt = (sel.isValid && sel.start >= 0 && sel.start <= text.length) ? sel.start : text.length;
    final endAt = (sel.isValid && sel.end >= insertAt && sel.end <= text.length) ? sel.end : insertAt;
    final nextText = text.replaceRange(insertAt, endAt, snippet);
    c.value = TextEditingValue(
      text: nextText,
      selection: TextSelection.collapsed(offset: insertAt + snippet.length),
    );
    widget.onChanged?.call();
    setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: Colors.grey.shade50,
        border: Border.all(color: Colors.grey.shade300),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (widget.controller.text.isNotEmpty)
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                color: Colors.indigo.shade50.withValues(alpha: 0.5),
                borderRadius: const BorderRadius.vertical(top: Radius.circular(12)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Xem trước công thức:', style: TextStyle(fontSize: 12, color: Colors.indigo.shade700)),
                  const SizedBox(height: 4),
                  MathTextRenderer(widget.controller.text),
                ],
              ),
            ),
          TabBar(
            controller: _tabController,
            labelColor: Colors.indigo,
            unselectedLabelColor: Colors.grey.shade700,
            indicatorSize: TabBarIndicatorSize.tab,
            tabs: const [
              Tab(text: 'Cơ bản (1–6)'),
              Tab(text: 'Đại số (6–12)'),
              Tab(text: 'Hình & Tập hợp'),
            ],
          ),
          SizedBox(
            height: 118,
            child: TabBarView(
              controller: _tabController,
              children: [
                _buildKeyGrid(_basicKeys),
                _buildKeyGrid(_algebraKeys),
                _buildKeyGrid(_geometryKeys),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildKeyGrid(List<_MathKey> keys) {
    return SingleChildScrollView(
      padding: const EdgeInsets.all(8),
      child: Wrap(
        spacing: 6,
        runSpacing: 6,
        children: keys
            .map((k) => ActionChip(
                  label: Text(k.label, style: const TextStyle(fontWeight: FontWeight.w600)),
                  backgroundColor: Colors.white,
                  side: BorderSide(color: Colors.grey.shade300),
                  onPressed: () => _insert(k.latex),
                ))
            .toList(),
      ),
    );
  }
}

class _MathKey {
  final String label;
  final String latex;
  const _MathKey(this.label, this.latex);
}
