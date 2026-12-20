import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';
import '../../core/providers/app_providers.dart';
import '../../core/widgets/math/custom_math_keyboard.dart';
import '../../core/widgets/math/math_text_renderer.dart';

/// Full 6-type 2-column Exam Builder supporting CLASS_BANK (Teacher full authority),
/// PUBLIC_BANK (submit/withdraw Admin review), clone-from-public, and question image upload (FR-EXM-01..04).
class ExamBuilderScreen extends ConsumerStatefulWidget {
  const ExamBuilderScreen({super.key});

  @override
  ConsumerState<ExamBuilderScreen> createState() => _ExamBuilderScreenState();
}

class _ExamBuilderScreenState extends ConsumerState<ExamBuilderScreen> {
  List<dynamic> _exams = [];
  List<dynamic> _classrooms = [];
  Map<String, dynamic>? _selectedExam;
  Map<String, dynamic>? _matrixCheck;
  List<dynamic> _topics = [];
  int? _editingQuestionId;
  bool _loading = true;

  // Shared question fields
  final _promptCtrl = TextEditingController();
  final _refAnswerCtrl = TextEditingController();
  final _rubricCtrl = TextEditingController();
  final _solutionCtrl = TextEditingController();
  final _scoreCtrl = TextEditingController(text: '2.0');
  String _qType = 'SINGLE_CHOICE';
  String _gradingMode = 'AUTO_RULE';
  int? _topicId;
  final List<String> _promptMediaKeys = [];

  // SINGLE_CHOICE controllers
  final _optCtrls = List.generate(4, (i) => TextEditingController(text: 'Đáp án ${String.fromCharCode(65 + i)}'));
  String _correctOpt = 'A';

  // TRUE_FALSE controllers
  final _tfCtrls = List.generate(4, (i) => TextEditingController(text: 'Mệnh đề ${String.fromCharCode(97 + i)}'));
  final List<bool> _tfValues = [true, false, true, false];

  // MATCHING controllers
  final _matchLeftCtrls = [TextEditingController(text: '3 + 4'), TextEditingController(text: '5 + 5')];
  final _matchRightCtrls = [TextEditingController(text: '7'), TextEditingController(text: '10')];

  // FILL_IN_BLANK controller
  final _acceptedCtrl = TextEditingController(text: '0.75|0,75|3/4');

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _promptCtrl.dispose();
    _refAnswerCtrl.dispose();
    _rubricCtrl.dispose();
    _solutionCtrl.dispose();
    _scoreCtrl.dispose();
    _acceptedCtrl.dispose();
    for (final c in [..._optCtrls, ..._tfCtrls, ..._matchLeftCtrls, ..._matchRightCtrls]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final exams = await ref.read(dioClientProvider).get('/exams/mine') as List;
      final cls = await ref.read(dioClientProvider).get('/classrooms/teaching') as List;
      setState(() {
        _exams = exams;
        _classrooms = cls;
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _selectExam(int examId) async {
    final detail = await ref.read(dioClientProvider).get('/exams/$examId') as Map<String, dynamic>;
    final gsId = ((detail['exam'] as Map<String, dynamic>)['gradeSubjectId'] as num).toInt();
    final tree = await ref.read(dioClientProvider).get('/curriculum/grade-subjects/$gsId/tree') as List;
    final flatTopics = <Map<String, dynamic>>[];
    for (final c in tree) {
      for (final t in ((c as Map<String, dynamic>)['topics'] as List? ?? [])) {
        flatTopics.add(t as Map<String, dynamic>);
      }
    }
    final matrix = await ref.read(dioClientProvider).get('/exams/$examId/matrix-check') as Map<String, dynamic>;
    setState(() {
      _selectedExam = detail;
      _matrixCheck = matrix;
      _topics = flatTopics;
      if (flatTopics.isNotEmpty) _topicId = (flatTopics.first['id'] as num).toInt();
    });
  }

  Future<void> _reorderQuestion(int oldIdx, int newIdx) async {
    final qs = ((_selectedExam!['questions'] as List?) ?? []).cast<Map<String, dynamic>>().toList();
    if (newIdx < 0 || newIdx >= qs.length) return;
    final moved = qs.removeAt(oldIdx);
    qs.insert(newIdx, moved);
    final ids = qs.map((q) => (q['id'] as num).toInt()).toList();
    final examId = ((_selectedExam!['exam'] as Map<String, dynamic>)['id'] as num).toInt();
    await ref.read(dioClientProvider).post('/exams/$examId/questions/reorder', body: {'questionIds': ids});
    await _selectExam(examId);
  }

  void _startEditQuestion(Map<String, dynamic> q) {
    setState(() {
      _editingQuestionId = (q['id'] as num).toInt();
      _qType = q['questionType'].toString();
      _gradingMode = q['gradingMode'].toString();
      _topicId = (q['topicId'] as num?)?.toInt() ?? _topicId;
      _scoreCtrl.text = q['maxScore'].toString();
      _promptCtrl.text = q['promptText']?.toString() ?? '';
      _refAnswerCtrl.text = q['referenceAnswer']?.toString() ?? '';
      _solutionCtrl.text = q['solutionExplanation']?.toString() ?? '';
    });
  }

  Future<void> _uploadQuestionImage() async {
    final picker = ImagePicker();
    final file = await picker.pickImage(source: ImageSource.gallery, imageQuality: 85, maxWidth: 1400);
    if (file == null) return;
    final bytes = await file.readAsBytes();
    final mime = file.name.toLowerCase().endsWith('.png')
        ? 'image/png'
        : file.name.toLowerCase().endsWith('.webp')
            ? 'image/webp'
            : 'image/jpeg';
    try {
      final key = await ref.read(dioClientProvider).uploadImageBytes(bytes: bytes, contentType: mime, folder: 'questions');
      if (mounted) setState(() => _promptMediaKeys.add(key));
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Upload ảnh lỗi: $e')));
    }
  }

  Future<void> _cloneFromPublicDialog() async {
    if (_classrooms.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Hãy tạo ít nhất 1 lớp học trước.')));
      return;
    }
    final pubExams = await ref.read(dioClientProvider).get('/exams/public') as List;
    if (!mounted || pubExams.isEmpty) return;
    int selectedPubId = ((pubExams.first as Map)['id'] as num).toInt();
    int targetClsId = ((_classrooms.first as Map)['id'] as num).toInt();

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('Nhân bản đề từ Kho chung về Kho lớp'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              DropdownButtonFormField<int>(
                initialValue: selectedPubId,
                isExpanded: true,
                decoration: const InputDecoration(labelText: 'Chọn đề Kho chung'),
                items: pubExams.map((e) => DropdownMenuItem<int>(
                  value: ((e as Map)['id'] as num).toInt(),
                  child: Text(e['title'].toString(), overflow: TextOverflow.ellipsis),
                )).toList(),
                onChanged: (v) => setS(() => selectedPubId = v ?? selectedPubId),
              ),
              const SizedBox(height: 10),
              DropdownButtonFormField<int>(
                initialValue: targetClsId,
                decoration: const InputDecoration(labelText: 'Nhân bản về lớp'),
                items: _classrooms.map((c) => DropdownMenuItem<int>(
                  value: ((c as Map)['id'] as num).toInt(),
                  child: Text(c['name'].toString()),
                )).toList(),
                onChanged: (v) => setS(() => targetClsId = v ?? targetClsId),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Nhân bản')),
          ],
        ),
      ),
    );
    if (ok == true) {
      final cloned = await ref.read(dioClientProvider).post(
        '/exams/$selectedPubId/clone-to-class',
        query: {'classroomId': targetClsId},
        body: {},
      ) as Map<String, dynamic>;
      await _load();
      await _selectExam((cloned['id'] as num).toInt());
    }
  }

  Future<void> _createExamDialog() async {
    final titleCtrl = TextEditingController();
    String bankType = 'CLASS_BANK';
    int? classroomId = _classrooms.isNotEmpty ? ((_classrooms.first as Map)['id'] as num).toInt() : null;
    final grades = await ref.read(activeGradesProvider.future);
    final gsItems = <DropdownMenuItem<int>>[];
    for (final g in grades) {
      for (final s in g.subjects) {
        gsItems.add(DropdownMenuItem(value: s.gradeSubjectId, child: Text('${g.name} — ${s.subjectName}')));
      }
    }
    int gsId = gsItems.isNotEmpty ? gsItems.first.value! : 1;
    if (!mounted) return;

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('Tạo đề thi mới'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Tên đề thi')),
                const SizedBox(height: 10),
                DropdownButtonFormField<int>(
                  initialValue: gsId,
                  decoration: const InputDecoration(labelText: 'Khối & Môn'),
                  items: gsItems,
                  onChanged: (v) => setS(() => gsId = v ?? gsId),
                ),
                const SizedBox(height: 10),
                SegmentedButton<String>(
                  segments: const [
                    ButtonSegment(value: 'CLASS_BANK', label: Text('Kho lớp')),
                    ButtonSegment(value: 'PUBLIC_BANK', label: Text('Kho chung')),
                  ],
                  selected: {bankType},
                  onSelectionChanged: (s) => setS(() => bankType = s.first),
                ),
                if (bankType == 'CLASS_BANK' && _classrooms.isNotEmpty) ...[
                  const SizedBox(height: 10),
                  DropdownButtonFormField<int>(
                    initialValue: classroomId,
                    decoration: const InputDecoration(labelText: 'Thuộc lớp học'),
                    items: _classrooms.map((cr) {
                      final c = cr as Map<String, dynamic>;
                      return DropdownMenuItem(value: (c['id'] as num).toInt(), child: Text(c['name'].toString()));
                    }).toList(),
                    onChanged: (v) => setS(() => classroomId = v),
                  ),
                ],
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Tạo đề')),
          ],
        ),
      ),
    );
    if (ok == true && titleCtrl.text.trim().isNotEmpty) {
      final created = await ref.read(dioClientProvider).post('/exams', body: {
        'gradeSubjectId': gsId,
        'bankType': bankType,
        if (bankType == 'CLASS_BANK') 'classroomId': classroomId,
        'title': titleCtrl.text.trim(),
        'defaultDurationMinutes': 45,
      }) as Map<String, dynamic>;
      await _load();
      await _selectExam((created['id'] as num).toInt());
    }
  }

  Future<void> _addQuestion() async {
    if (_selectedExam == null || _topicId == null || _promptCtrl.text.trim().isEmpty) return;
    if (_gradingMode == 'AI_ASSISTED' && _refAnswerCtrl.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Chế độ AI chấm bắt buộc phải nhập Đáp án mẫu!')),
      );
      return;
    }
    final examId = ((_selectedExam!['exam'] as Map<String, dynamic>)['id'] as num).toInt();
    final existingCount = ((_selectedExam!['questions'] as List?) ?? []).length;

    Map<String, dynamic>? payload;
    Map<String, dynamic>? key;
    switch (_qType) {
      case 'SINGLE_CHOICE':
        payload = {
          'options': [
            for (int i = 0; i < 4; i++) {'key': String.fromCharCode(65 + i), 'text': _optCtrls[i].text.trim()},
          ]
        };
        key = {'correctOption': _correctOpt};
      case 'TRUE_FALSE':
        payload = {
          'items': [
            for (int i = 0; i < 4; i++) {'key': String.fromCharCode(97 + i), 'text': _tfCtrls[i].text.trim()},
          ]
        };
        key = {
          'items': {for (int i = 0; i < 4; i++) String.fromCharCode(97 + i): _tfValues[i]}
        };
      case 'MATCHING':
        payload = {
          'left': [
            for (int i = 0; i < _matchLeftCtrls.length; i++) {'id': 'L${i + 1}', 'text': _matchLeftCtrls[i].text.trim()},
          ],
          'right': [
            for (int i = 0; i < _matchRightCtrls.length; i++) {'id': 'R${i + 1}', 'text': _matchRightCtrls[i].text.trim()},
          ],
        };
        key = {
          'pairs': {for (int i = 0; i < _matchLeftCtrls.length; i++) 'L${i + 1}': 'R${i + 1}'}
        };
      case 'FILL_IN_BLANK':
        payload = {'placeholder': 'Nhập số hoặc biểu thức ngắn...'};
        key = {
          'acceptedValues': _acceptedCtrl.text.split('|').map((s) => s.trim()).where((s) => s.isNotEmpty).toList()
        };
    }

    try {
      final body = {
        'topicId': _topicId,
        'orderIndex': existingCount + 1,
        'questionType': _qType,
        'maxScore': double.tryParse(_scoreCtrl.text) ?? 2.0,
        'gradingMode': _gradingMode,
        'promptText': _promptCtrl.text.trim(),
        if (_promptMediaKeys.isNotEmpty) 'promptMediaUrls': _promptMediaKeys,
        if (payload != null) 'questionPayload': payload,
        if (key != null) 'answerKey': key,
        if (_refAnswerCtrl.text.trim().isNotEmpty) 'referenceAnswer': _refAnswerCtrl.text.trim(),
        if (_rubricCtrl.text.trim().isNotEmpty) 'gradingRubric': {'criteria': _rubricCtrl.text.trim()},
        if (_solutionCtrl.text.trim().isNotEmpty) 'solutionExplanation': _solutionCtrl.text.trim(),
      };
      if (_editingQuestionId != null) {
        await ref.read(dioClientProvider).put('/exams/$examId/questions/$_editingQuestionId', body: body);
      } else {
        await ref.read(dioClientProvider).post('/exams/$examId/questions', body: body);
      }
      _editingQuestionId = null;
      _promptCtrl.clear();
      _refAnswerCtrl.clear();
      _rubricCtrl.clear();
      _solutionCtrl.clear();
      _promptMediaKeys.clear();
      await _selectExam(examId);
      await _load();
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã lưu câu hỏi!')));
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
    }
  }

  Future<void> _deleteQuestion(int qId) async {
    final examId = ((_selectedExam!['exam'] as Map<String, dynamic>)['id'] as num).toInt();
    await ref.read(dioClientProvider).delete('/exams/$examId/questions/$qId');
    await _selectExam(examId);
    await _load();
  }

  Future<void> _publishOrSubmit() async {
    if (_selectedExam == null) return;
    final exam = _selectedExam!['exam'] as Map<String, dynamic>;
    final examId = (exam['id'] as num).toInt();
    final isClass = exam['bankType'] == 'CLASS_BANK';
    final isPending = exam['status'] == 'PENDING_REVIEW';
    try {
      final path = isClass
          ? '/exams/$examId/publish-class'
          : isPending
              ? '/exams/$examId/withdraw-review'
              : '/exams/$examId/submit-review';
      await ref.read(dioClientProvider).post(path, body: {});
      await _selectExam(examId);
      await _load();
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
    }
  }

  Widget _buildTypeSpecificFields() {
    switch (_qType) {
      case 'SINGLE_CHOICE':
        return Column(
          children: [
            for (int i = 0; i < 4; i++)
              Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Row(
                  children: [
                    Radio<String>(
                      value: String.fromCharCode(65 + i),
                      groupValue: _correctOpt,
                      onChanged: (v) => setState(() => _correctOpt = v ?? 'A'),
                    ),
                    Expanded(
                      child: TextField(
                        controller: _optCtrls[i],
                        decoration: InputDecoration(labelText: 'Phương án ${String.fromCharCode(65 + i)}'),
                      ),
                    ),
                  ],
                ),
              ),
          ],
        );
      case 'TRUE_FALSE':
        return Column(
          children: [
            for (int i = 0; i < 4; i++)
              Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: _tfCtrls[i],
                        decoration: InputDecoration(labelText: 'Ý ${String.fromCharCode(97 + i)}'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    ChoiceChip(
                      label: Text(_tfValues[i] ? 'Đúng' : 'Sai'),
                      selected: _tfValues[i],
                      onSelected: (_) => setState(() => _tfValues[i] = !_tfValues[i]),
                    ),
                  ],
                ),
              ),
          ],
        );
      case 'MATCHING':
        return Column(
          children: [
            for (int i = 0; i < _matchLeftCtrls.length; i++)
              Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Row(
                  children: [
                    Expanded(child: TextField(controller: _matchLeftCtrls[i], decoration: InputDecoration(labelText: 'Cột trái L${i + 1}'))),
                    const Padding(padding: EdgeInsets.symmetric(horizontal: 6), child: Icon(Icons.arrow_forward)),
                    Expanded(child: TextField(controller: _matchRightCtrls[i], decoration: InputDecoration(labelText: 'Cột phải R${i + 1}'))),
                  ],
                ),
              ),
          ],
        );
      case 'FILL_IN_BLANK':
        return TextField(
          controller: _acceptedCtrl,
          decoration: const InputDecoration(labelText: 'Các đáp án chấp nhận (ngăn cách bởi dấu |)'),
        );
      default:
        return TextField(
          controller: _rubricCtrl,
          decoration: const InputDecoration(labelText: 'Thang điểm / Tiêu chí chấm AI (tùy chọn)'),
        );
    }
  }

  @override
  Widget build(BuildContext context) {
    final isWide = MediaQuery.sizeOf(context).width >= 960;
    final examListWidget = Card(
      child: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(10),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              alignment: WrapAlignment.spaceBetween,
              children: [
                FilledButton.icon(icon: const Icon(Icons.add, size: 18), label: const Text('Tạo đề'), onPressed: _createExamDialog),
                OutlinedButton.icon(icon: const Icon(Icons.copy, size: 16), label: const Text('Clone Kho chung'), onPressed: _cloneFromPublicDialog),
              ],
            ),
          ),
          const Divider(height: 1),
          Expanded(
            child: _loading
                ? const Center(child: CircularProgressIndicator())
                : ListView.builder(
                    itemCount: _exams.length,
                    itemBuilder: (_, i) {
                      final e = _exams[i] as Map<String, dynamic>;
                      final selected = _selectedExam != null && (_selectedExam!['exam'] as Map)['id'] == e['id'];
                      return ListTile(
                        selected: selected,
                        title: Text(e['title']?.toString() ?? '', maxLines: 2, overflow: TextOverflow.ellipsis),
                        subtitle: Text('${e['bankType'] == 'CLASS_BANK' ? 'Kho lớp' : 'Kho chung'} • ${e['status']} • ${e['questionCount']} câu'),
                        onTap: () => _selectExam((e['id'] as num).toInt()),
                      );
                    },
                  ),
          ),
        ],
      ),
    );

    final examMeta = _selectedExam?['exam'] as Map<String, dynamic>?;
    final isPendingPublic = examMeta != null && examMeta['bankType'] == 'PUBLIC_BANK' && examMeta['status'] == 'PENDING_REVIEW';

    final editorWidget = _selectedExam == null
        ? const Card(child: Center(child: Text('Chọn một đề thi bên trái, tạo mới hoặc clone từ Kho chung.')))
        : Card(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      Expanded(child: Text(examMeta!['title'].toString(), style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold))),
                      FilledButton.icon(
                        icon: Icon(isPendingPublic ? Icons.undo : Icons.publish),
                        label: Text(examMeta['bankType'] == 'CLASS_BANK'
                            ? 'Xuất bản lớp'
                            : isPendingPublic
                                ? 'Rút về nháp'
                                : 'Gửi Admin duyệt'),
                        onPressed: _publishOrSubmit,
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Text('Trạng thái: ${examMeta['status']} • Tổng điểm: ${examMeta['totalScore']}'),
                  if (_matrixCheck != null && _matrixCheck!['hasTemplate'] == true) ...[
                    const SizedBox(height: 8),
                    Container(
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(
                        color: _matrixCheck!['matched'] == true ? Colors.green.shade50 : Colors.amber.shade50,
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: Text(
                        _matrixCheck!['matched'] == true
                            ? 'Khớp 100% ma trận chuẩn "${_matrixCheck!['templateName']}" (${_matrixCheck!['actualTotalScore']}/${_matrixCheck!['expectedTotalScore']}đ)'
                            : 'Chưa khớp ma trận "${_matrixCheck!['templateName']}": ${_matrixCheck!['actualTotalScore']}/${_matrixCheck!['expectedTotalScore']}đ',
                        style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600),
                      ),
                    ),
                  ],
                  const Divider(height: 20),
                  Wrap(
                    spacing: 10,
                    runSpacing: 10,
                    children: [
                      SizedBox(
                        width: 210,
                        child: DropdownButtonFormField<String>(
                          initialValue: _qType,
                          decoration: const InputDecoration(labelText: 'Dạng câu hỏi'),
                          items: const [
                            DropdownMenuItem(value: 'SINGLE_CHOICE', child: Text('Trắc nghiệm 1 đáp án')),
                            DropdownMenuItem(value: 'TRUE_FALSE', child: Text('Đúng / Sai (chùm 4 ý)')),
                            DropdownMenuItem(value: 'MATCHING', child: Text('Nối cặp (Toán Lớp 1)')),
                            DropdownMenuItem(value: 'FILL_IN_BLANK', child: Text('Điền đáp án ngắn')),
                            DropdownMenuItem(value: 'SHORT_ANSWER', child: Text('Trả lời ngắn')),
                            DropdownMenuItem(value: 'ESSAY', child: Text('Tự luận')),
                          ],
                          onChanged: (v) {
                            setState(() {
                              _qType = v ?? 'SINGLE_CHOICE';
                              _gradingMode = (_qType == 'SHORT_ANSWER' || _qType == 'ESSAY') ? 'AI_ASSISTED' : 'AUTO_RULE';
                            });
                          },
                        ),
                      ),
                      SizedBox(
                        width: 190,
                        child: DropdownButtonFormField<String>(
                          initialValue: _gradingMode,
                          decoration: const InputDecoration(labelText: 'Chế độ chấm'),
                          items: const [
                            DropdownMenuItem(value: 'AUTO_RULE', child: Text('Hệ thống tự chấm')),
                            DropdownMenuItem(value: 'MANUAL', child: Text('Giáo viên chấm tay')),
                            DropdownMenuItem(value: 'AI_ASSISTED', child: Text('AI chấm (đối chiếu mẫu)')),
                          ],
                          onChanged: (v) => setState(() => _gradingMode = v ?? 'AUTO_RULE'),
                        ),
                      ),
                      SizedBox(
                        width: 100,
                        child: TextField(controller: _scoreCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Điểm')),
                      ),
                    ],
                  ),
                  if (_topics.isNotEmpty) ...[
                    const SizedBox(height: 10),
                    DropdownButtonFormField<int>(
                      initialValue: _topicId,
                      isExpanded: true,
                      decoration: const InputDecoration(labelText: 'Chuyên đề (gắn thẻ điểm yếu)'),
                      items: _topics.map((t) => DropdownMenuItem<int>(
                        value: ((t as Map)['id'] as num).toInt(),
                        child: Text(t['name'].toString(), overflow: TextOverflow.ellipsis),
                      )).toList(),
                      onChanged: (v) => setState(() => _topicId = v),
                    ),
                  ],
                  const SizedBox(height: 10),
                  TextField(
                    controller: _promptCtrl,
                    maxLines: 3,
                    decoration: const InputDecoration(labelText: 'Nội dung câu hỏi (hỗ trợ LaTeX \$...\$)'),
                    onChanged: (_) => setState(() {}),
                  ),
                  const SizedBox(height: 6),
                  CustomMathKeyboard(controller: _promptCtrl, onChanged: () => setState(() {})),
                  const SizedBox(height: 10),
                  _buildTypeSpecificFields(),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    children: [
                      OutlinedButton.icon(icon: const Icon(Icons.image), label: const Text('Đính kèm ảnh minh họa'), onPressed: _uploadQuestionImage),
                      for (int i = 0; i < _promptMediaKeys.length; i++)
                        Chip(label: Text('Ảnh #${i + 1}'), onDeleted: () => setState(() => _promptMediaKeys.removeAt(i))),
                    ],
                  ),
                  const SizedBox(height: 10),
                  TextField(
                    controller: _refAnswerCtrl,
                    decoration: InputDecoration(
                      labelText: _gradingMode == 'AI_ASSISTED'
                          ? 'Đáp án mẫu (BẮT BUỘC cho AI chấm đối chiếu)'
                          : 'Đáp án mẫu / Ghi chú chấm',
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextField(controller: _solutionCtrl, decoration: const InputDecoration(labelText: 'Lời giải chi tiết')),
                  const SizedBox(height: 12),
                  Align(
                    alignment: Alignment.centerRight,
                    child: Wrap(
                      spacing: 8,
                      children: [
                        if (_editingQuestionId != null)
                          TextButton(
                            onPressed: () => setState(() {
                              _editingQuestionId = null;
                              _promptCtrl.clear();
                            }),
                            child: const Text('Hủy sửa'),
                          ),
                        FilledButton.icon(
                          icon: Icon(_editingQuestionId != null ? Icons.save : Icons.add_task),
                          label: Text(_editingQuestionId != null ? 'Cập nhật câu hỏi' : 'Thêm câu hỏi'),
                          onPressed: _addQuestion,
                        ),
                      ],
                    ),
                  ),
                  const Divider(height: 24),
                  const Text('Danh sách câu hỏi trong đề:', style: TextStyle(fontWeight: FontWeight.bold)),
                  ...((_selectedExam!['questions'] as List?) ?? []).asMap().entries.map((entry) {
                    final idx = entry.key;
                    final q = entry.value as Map<String, dynamic>;
                    return ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: CircleAvatar(child: Text('${q['orderIndex']}')),
                      title: MathTextRenderer(q['promptText'].toString()),
                      subtitle: Text('${q['questionType']} • ${q['gradingMode']} • ${q['maxScore']}đ'),
                      trailing: Wrap(
                        spacing: 2,
                        children: [
                          IconButton(tooltip: 'Lên', icon: const Icon(Icons.arrow_upward, size: 18), onPressed: idx == 0 ? null : () => _reorderQuestion(idx, idx - 1)),
                          IconButton(tooltip: 'Xuống', icon: const Icon(Icons.arrow_downward, size: 18), onPressed: () => _reorderQuestion(idx, idx + 1)),
                          IconButton(tooltip: 'Sửa câu hỏi', icon: const Icon(Icons.edit, size: 18), onPressed: () => _startEditQuestion(q)),
                          IconButton(tooltip: 'Xóa câu hỏi', icon: const Icon(Icons.delete_outline, color: Colors.red, size: 18), onPressed: () => _deleteQuestion((q['id'] as num).toInt())),
                        ],
                      ),
                    );
                  }),
                ],
              ),
            ),
          );

    return Padding(
      padding: const EdgeInsets.all(16),
      child: isWide
          ? Row(children: [SizedBox(width: 320, child: examListWidget), const SizedBox(width: 14), Expanded(child: editorWidget)])
          : Column(children: [SizedBox(height: 210, child: examListWidget), const SizedBox(height: 12), Expanded(child: editorWidget)]),
    );
  }
}
