import 'package:flutter/material.dart';
import 'package:flutter_math_fork/flutter_math.dart';

/// Standard widget for rendering Vietnamese text mixed with inline `$ ... $`
/// and block `$$ ... $$` LaTeX math expressions (AGENTS.md §4.2).
class MathTextRenderer extends StatelessWidget {
  final String text;
  final TextStyle? style;
  final double mathFontSize;

  const MathTextRenderer(
    this.text, {
    super.key,
    this.style,
    this.mathFontSize = 17,
  });

  @override
  Widget build(BuildContext context) {
    final effectiveStyle = style ?? DefaultTextStyle.of(context).style;
    final segments = _parse(text);
    if (segments.isEmpty) {
      return Text(text, style: effectiveStyle);
    }

    return Wrap(
      crossAxisAlignment: WrapCrossAlignment.center,
      spacing: 2,
      runSpacing: 4,
      children: segments.map((seg) {
        if (!seg.isMath) {
          return Text(seg.content, style: effectiveStyle);
        }
        return Math.tex(
          seg.content,
          mathStyle: seg.isBlock ? MathStyle.display : MathStyle.text,
          textStyle: effectiveStyle.copyWith(fontSize: effectiveStyle.fontSize ?? mathFontSize),
          onErrorFallback: (_) => Text(
            '\$${seg.content}\$',
            style: effectiveStyle.copyWith(fontFamily: 'monospace'),
          ),
        );
      }).toList(),
    );
  }

  List<_Segment> _parse(String input) {
    final regex = RegExp(r'\$\$(.*?)\$\$|\$([^$]+)\$', dotAll: true);
    final result = <_Segment>[];
    int lastEnd = 0;
    for (final m in regex.allMatches(input)) {
      if (m.start > lastEnd) {
        result.add(_Segment(input.substring(lastEnd, m.start), false, false));
      }
      final blockTex = m.group(1);
      final inlineTex = m.group(2);
      if (blockTex != null) {
        result.add(_Segment(blockTex.trim(), true, true));
      } else if (inlineTex != null) {
        result.add(_Segment(inlineTex.trim(), true, false));
      }
      lastEnd = m.end;
    }
    if (lastEnd < input.length) {
      result.add(_Segment(input.substring(lastEnd), false, false));
    }
    return result;
  }
}

class _Segment {
  final String content;
  final bool isMath;
  final bool isBlock;
  _Segment(this.content, this.isMath, this.isBlock);
}
