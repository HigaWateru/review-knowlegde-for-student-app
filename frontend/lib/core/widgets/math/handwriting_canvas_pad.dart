import 'dart:typed_data';
import 'dart:ui' as ui;
import 'package:flutter/material.dart';

/// Cross-platform handwriting pad exporting PNG bytes (`Uint8List`) for direct S3/MinIO upload (FR-ATT-03).
class HandwritingCanvasPad extends StatefulWidget {
  final ValueChanged<Uint8List> onExportPng;

  const HandwritingCanvasPad({super.key, required this.onExportPng});

  @override
  State<HandwritingCanvasPad> createState() => _HandwritingCanvasPadState();
}

class _HandwritingCanvasPadState extends State<HandwritingCanvasPad> {
  final List<List<Offset>> _strokes = [];
  List<Offset> _current = [];
  final GlobalKey _canvasKey = GlobalKey();
  bool _exporting = false;

  Future<void> _export() async {
    if (_strokes.isEmpty) return;
    setState(() => _exporting = true);
    try {
      final box = _canvasKey.currentContext?.findRenderObject() as RenderBox?;
      final size = box?.size ?? const Size(600, 260);
      final recorder = ui.PictureRecorder();
      final canvas = Canvas(recorder, Offset.zero & size);
      canvas.drawRect(Offset.zero & size, Paint()..color = Colors.white);
      final paint = Paint()
        ..color = Colors.black87
        ..strokeWidth = 3.0
        ..strokeCap = StrokeCap.round
        ..style = PaintingStyle.stroke;
      for (final stroke in _strokes) {
        if (stroke.length < 2) continue;
        final path = Path()..moveTo(stroke.first.dx, stroke.first.dy);
        for (int i = 1; i < stroke.length; i++) {
          path.lineTo(stroke[i].dx, stroke[i].dy);
        }
        canvas.drawPath(path, paint);
      }
      final picture = recorder.endRecording();
      final img = await picture.toImage(size.width.ceil(), size.height.ceil());
      final byteData = await img.toByteData(format: ui.ImageByteFormat.png);
      if (byteData != null) {
        widget.onExportPng(byteData.buffer.asUint8List());
      }
    } finally {
      if (mounted) setState(() => _exporting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          key: _canvasKey,
          height: 220,
          decoration: BoxDecoration(
            color: Colors.white,
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: Colors.indigo.shade200, width: 1.5),
          ),
          child: GestureDetector(
            onPanStart: (d) {
              setState(() {
                _current = [d.localPosition];
                _strokes.add(_current);
              });
            },
            onPanUpdate: (d) {
              setState(() => _current.add(d.localPosition));
            },
            onPanEnd: (_) => _current = [],
            child: ClipRRect(
              borderRadius: BorderRadius.circular(11),
              child: CustomPaint(
                painter: _StrokePainter(_strokes),
                size: Size.infinite,
              ),
            ),
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          children: [
            OutlinedButton.icon(
              icon: const Icon(Icons.undo),
              label: const Text('Hoàn tác'),
              onPressed: _strokes.isEmpty
                  ? null
                  : () => setState(() => _strokes.removeLast()),
            ),
            OutlinedButton.icon(
              icon: const Icon(Icons.delete_outline),
              label: const Text('Xóa hết'),
              onPressed: _strokes.isEmpty ? null : () => setState(() => _strokes.clear()),
            ),
            FilledButton.icon(
              icon: _exporting
                  ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
                  : const Icon(Icons.check),
              label: const Text('Đính kèm nét vẽ'),
              onPressed: (_strokes.isEmpty || _exporting) ? null : _export,
            ),
          ],
        ),
      ],
    );
  }
}

class _StrokePainter extends CustomPainter {
  final List<List<Offset>> strokes;
  _StrokePainter(this.strokes);

  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = Colors.black87
      ..strokeWidth = 3.0
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;
    for (final stroke in strokes) {
      if (stroke.length < 2) continue;
      final path = Path()..moveTo(stroke.first.dx, stroke.first.dy);
      for (int i = 1; i < stroke.length; i++) {
        path.lineTo(stroke[i].dx, stroke[i].dy);
      }
      canvas.drawPath(path, paint);
    }
  }

  @override
  bool shouldRepaint(covariant _StrokePainter oldDelegate) => true;
}
