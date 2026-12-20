import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'custom_math_keyboard.dart';
import 'handwriting_canvas_pad.dart';

/// Combined 3-mode essay answer widget (FR-ATT-03):
/// 1) Text + CustomMathKeyboard (LaTeX)
/// 2) HandwritingCanvasPad (PNG upload)
/// 3) ImagePicker camera/gallery upload
class EssayAnswerInput extends StatefulWidget {
  final String initialText;
  final String? canvasImageKey;
  final List<String> uploadedImageKeys;
  final Future<String> Function(Uint8List bytes, String contentType) onUploadImage;
  final ValueChanged<Map<String, dynamic>> onChanged;

  const EssayAnswerInput({
    super.key,
    required this.initialText,
    this.canvasImageKey,
    this.uploadedImageKeys = const [],
    required this.onUploadImage,
    required this.onChanged,
  });

  @override
  State<EssayAnswerInput> createState() => _EssayAnswerInputState();
}

class _EssayAnswerInputState extends State<EssayAnswerInput> {
  late final TextEditingController _controller;
  int _mode = 0;
  bool _uploading = false;
  String? _canvasKey;
  late List<String> _imageKeys;

  @override
  void initState() {
    super.initState();
    _controller = TextEditingController(text: widget.initialText);
    _canvasKey = widget.canvasImageKey;
    _imageKeys = List<String>.from(widget.uploadedImageKeys);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _emit() {
    widget.onChanged({
      'textLatex': _controller.text,
      if (_canvasKey != null) 'canvasImageKey': _canvasKey,
      'uploadedImageKeys': _imageKeys,
    });
  }

  Future<void> _pickImage(ImageSource source) async {
    if (_imageKeys.length >= 4) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Tối đa 4 ảnh chụp cho mỗi câu tự luận.')),
      );
      return;
    }
    final picker = ImagePicker();
    final XFile? file = await picker.pickImage(source: source, imageQuality: 85, maxWidth: 1600);
    if (file == null) return;
    setState(() => _uploading = true);
    try {
      final bytes = await file.readAsBytes();
      final mime = file.name.toLowerCase().endsWith('.png')
          ? 'image/png'
          : file.name.toLowerCase().endsWith('.webp')
              ? 'image/webp'
              : 'image/jpeg';
      final key = await widget.onUploadImage(bytes, mime);
      setState(() => _imageKeys.add(key));
      _emit();
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Upload ảnh thất bại: $e')));
      }
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SegmentedButton<int>(
          segments: const [
            ButtonSegment(value: 0, icon: Icon(Icons.functions), label: Text('Gõ LaTeX')),
            ButtonSegment(value: 1, icon: Icon(Icons.draw), label: Text('Vẽ tay')),
            ButtonSegment(value: 2, icon: Icon(Icons.photo_camera), label: Text('Chụp/Tải ảnh')),
          ],
          selected: {_mode},
          onSelectionChanged: (s) => setState(() => _mode = s.first),
        ),
        const SizedBox(height: 12),
        if (_mode == 0) ...[
          TextField(
            controller: _controller,
            maxLines: 4,
            decoration: const InputDecoration(
              labelText: 'Nhập lời giải (trộn tiếng Việt & LaTeX \$...\$)',
              hintText: 'Ví dụ: Ta có \$\\frac{1}{2} + \\frac{1}{4} = \\frac{3}{4}\$',
            ),
            onChanged: (_) => _emit(),
          ),
          const SizedBox(height: 8),
          CustomMathKeyboard(controller: _controller, onChanged: _emit),
        ] else if (_mode == 1) ...[
          HandwritingCanvasPad(
            onExportPng: (bytes) async {
              setState(() => _uploading = true);
              try {
                final key = await widget.onUploadImage(bytes, 'image/png');
                if (!mounted) return;
                setState(() => _canvasKey = key);
                _emit();
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Đã lưu nét vẽ tay đính kèm câu trả lời!')),
                );
              } finally {
                if (mounted) setState(() => _uploading = false);
              }
            },
          ),
        ] else ...[
          Wrap(
            spacing: 10,
            runSpacing: 8,
            children: [
              FilledButton.icon(
                icon: const Icon(Icons.photo_library),
                label: const Text('Chọn ảnh từ thiết bị'),
                onPressed: _uploading ? null : () => _pickImage(ImageSource.gallery),
              ),
              OutlinedButton.icon(
                icon: const Icon(Icons.camera_alt),
                label: const Text('Chụp bằng camera'),
                onPressed: _uploading ? null : () => _pickImage(ImageSource.camera),
              ),
            ],
          ),
        ],
        if (_uploading) const Padding(padding: EdgeInsets.only(top: 8), child: LinearProgressIndicator()),
        if (_canvasKey != null || _imageKeys.isNotEmpty) ...[
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            children: [
              if (_canvasKey != null)
                Chip(
                  avatar: const Icon(Icons.draw, size: 16),
                  label: const Text('Đã đính kèm nét vẽ PNG'),
                  onDeleted: () {
                    setState(() => _canvasKey = null);
                    _emit();
                  },
                ),
              for (int i = 0; i < _imageKeys.length; i++)
                Chip(
                  avatar: const Icon(Icons.image, size: 16),
                  label: Text('Ảnh bài làm #${i + 1}'),
                  onDeleted: () {
                    setState(() => _imageKeys.removeAt(i));
                    _emit();
                  },
                ),
            ],
          ),
        ],
      ],
    );
  }
}
