import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';
import '../../core/widgets/math/custom_math_keyboard.dart';
import '../../core/widgets/math/math_text_renderer.dart';

/// 2-Column Desktop Exam Builder supporting CLASS_BANK (Teacher full authority)
/// and PUBLIC_BANK (submit to Admin review queue) with live LaTeX preview (FR-EXM-01..04).
class ExamBuilderScreen extends ConsumerStatefulWidget {
  const ExamBuilderScreen({super.key});

  @override
  ConsumerState<ExamBuilderScreen> createState() => _ExamBuilderScreenState();
}

class _ExamBuilderScreenState extends ConsumerState<ExamBuilderScreen> {
  List<dynamic> _exams = [];
  List<dynamic> _classrooms = [];
  Map<String, dynamic>? _selectedExam;
  List<dynamic> _topics = [];
  bool _loading = true;

  // Question editor state
  final _promptCtrl = TextEditingController();
  final _refAnswerCtrl = TextEditingController();
  final _solutionCtrl = TextEditingController();
  final _scoreCtrl = TextEditingController(text: '2.0');
  String _qType = 'SINGLE_CHOICE';
  String _gradingMode = 'AUTO_RULE';
  int? _topicId;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _promptCtrl.dispose();
    _refAnswerCtrl.dispose();
    _solutionCtrl.dispose();
    _scoreCtrl.dispose();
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
    setState(() {
      _selectedExam = detail;
      _topics = flatTopics;
      if (flatTopics.isNotEmpty) _topicId = (flatTopics.first['id'] as num).toInt();
    });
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
                    ButtonSegment(value: 'CLASS_BANK', label: Text('Kho lớp (Tự duyệt)')),
                    ButtonSegment(value: 'PUBLIC_BANK', label: Text('Kho chung (Admin duyệt)')),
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
    if (_qType == 'SINGLE_CHOICE') {
      payload = {
        'options': [
          {'key': 'A', 'text': 'Đáp án A'},
          {'key': 'B', 'text': 'Đáp án B'},
          {'key': 'C', 'text': 'Đáp án C'},
          {'key': 'D', 'text': 'Đáp án D'},
        ]
      };
      key = {'correctOption': 'A'};
    } else if (_qType == 'FILL_IN_BLANK') {
      payload = {'placeholder': 'Nhập đáp án ngắn...'};
      key = {'acceptedValues': [_refAnswerCtrl.text.trim().isEmpty ? '1' : _refAnswerCtrl.text.trim()]};
    }

    try {
      await ref.read(dioClientProvider).post('/exams/$examId/questions', body: {
        'topicId': _topicId,
        'orderIndex': existingCount + 1,
        'questionType': _qType,
        'maxScore': double.tryParse(_scoreCtrl.text) ?? 2.0,
        'gradingMode': _gradingMode,
        'promptText': _promptCtrl.text.trim(),
        if (payload != null) 'questionPayload': payload,
        if (key != null) 'answerKey': key,
        if (_refAnswerCtrl.text.trim().isNotEmpty) 'referenceAnswer': _refAnswerCtrl.text.trim(),
        if (_solutionCtrl.text.trim().isNotEmpty) 'solutionExplanation': _solutionCtrl.text.trim(),
      });
      _promptCtrl.clear();
      _refAnswerCtrl.clear();
      _solutionCtrl.clear();
      await _selectExam(examId);
      await _load();
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã thêm câu hỏi!')));
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
    }
  }

  Future<void> _publishOrSubmit() async {
    if (_selectedExam == null) return;
    final exam = _selectedExam!['exam'] as Map<String, dynamic>;
    final examId = (exam['id'] as num).toInt();
    final isClass = exam['bankType'] == 'CLASS_BANK';
    try {
      await ref.read(dioClientProvider).post(isClass ? '/exams/$examId/publish-class' : '/exams/$examId/submit-review', body: {});
      await _selectExam(examId);
      await _load();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(
          content: Text(isClass ? 'Đã xuất bản Kho lớp (không cần Admin duyệt)!' : 'Đã gửi đề lên Kho chung chờ Admin duyệt!'),
        ));
      }
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
    }
  }

  @override
  Widget build(BuildContext context) {
    final isWide = MediaQuery.sizeOf(context).width >= 960;
    final examListWidget = Card(
      child: Column(
        children: [
          Padding(
            padding: const EdgeInsets.all(12),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                const Text('Đề thi của tôi', style: TextStyle(fontWeight: FontWeight.bold)),
                FilledButton.icon(icon: const Icon(Icons.add, size: 18), label: const Text('Tạo đề'), onPressed: _createExamDialog),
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

    final editorWidget = _selectedExam == null
        ? const Card(child: Center(child: Text('Chọn một đề thi bên trái hoặc tạo đề mới để soạn câu hỏi.')))
        : Card(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          (_selectedExam!['exam'] as Map)['title'].toString(),
                          style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold),
                        ),
                      ),
                      FilledButton.icon(
                        icon: const Icon(Icons.publish),
                        label: Text((_selectedExam!['exam'] as Map)['bankType'] == 'CLASS_BANK' ? 'Xuất bản lớp' : 'Gửi Admin duyệt'),
                        onPressed: _publishOrSubmit,
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Text('Trạng thái: ${(_selectedExam!['exam'] as Map)['status']} • Tổng điểm: ${(_selectedExam!['exam'] as Map)['totalScore']}'),
                  const Divider(height: 20),
                  const Text('Thêm câu hỏi mới', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 10),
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
                            DropdownMenuItem(value: 'TRUE_FALSE', child: Text('Đúng / Sai')),
                            DropdownMenuItem(value: 'MATCHING', child: Text('Nối cặp')),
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
                        width: 110,
                        child: TextField(
                          controller: _scoreCtrl,
                          keyboardType: TextInputType.number,
                          decoration: const InputDecoration(labelText: 'Điểm'),
                        ),
                      ),
                    ],
                  ),
                  if (_topics.isNotEmpty) ...[
                    const SizedBox(height: 10),
                    DropdownButtonFormField<int>(
                      initialValue: _topicId,
                      isExpanded: true,
                      decoration: const InputDecoration(labelText: 'Chuyên đề (để thống kê điểm yếu)'),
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
                  const SizedBox(height: 8),
                  CustomMathKeyboard(controller: _promptCtrl, onChanged: () => setState(() {})),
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
                    child: FilledButton.icon(icon: const Icon(Icons.add_task), label: const Text('Thêm câu hỏi'), onPressed: _addQuestion),
                  ),
                  const Divider(height: 24),
                  const Text('Danh sách câu hỏi trong đề:', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 8),
                  ...((_selectedExam!['questions'] as List?) ?? []).map((qr) {
                    final q = qr as Map<String, dynamic>;
                    return ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: CircleAvatar(child: Text('${q['orderIndex']}')),
                      title: MathTextRenderer(q['promptText'].toString()),
                      subtitle: Text('${q['questionType']} • ${q['gradingMode']} • ${q['maxScore']}đ'),
                    );
                  }),
                ],
              ),
            ),
          );

    return Padding(
      padding: const EdgeInsets.all(16),
      child: isWide
          ? Row(
              children: [
                SizedBox(width: 320, child: examListWidget),
                const SizedBox(width: 14),
                Expanded(child: editorWidget),
              ],
            )
          : Column(
              children: [
                SizedBox(height: 210, child: examListWidget),
                const SizedBox(height: 12),
                Expanded(child: editorWidget),
              ],
            ),
    );
  }
}
