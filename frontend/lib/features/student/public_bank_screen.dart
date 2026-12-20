import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/models/app_models.dart';
import '../../core/providers/app_providers.dart';

class PublicBankScreen extends ConsumerStatefulWidget {
  const PublicBankScreen({super.key});

  @override
  ConsumerState<PublicBankScreen> createState() => _PublicBankScreenState();
}

class _PublicBankScreenState extends ConsumerState<PublicBankScreen> {
  final _searchCtrl = TextEditingController();
  int? _selectedGradeSubjectId;
  int? _selectedSemester;
  List<dynamic> _exams = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final query = <String, dynamic>{
        if (_selectedGradeSubjectId != null) 'gradeSubjectId': _selectedGradeSubjectId,
        if (_selectedSemester != null) 'semester': _selectedSemester,
        if (_searchCtrl.text.trim().isNotEmpty) 'q': _searchCtrl.text.trim(),
      };
      final data = await ref.read(dioClientProvider).get('/exams/public', query: query) as List;
      setState(() => _exams = data);
    } catch (e) {
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _startExam(Map<String, dynamic> exam) async {
    final mode = await showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Chọn chế độ làm bài', style: TextStyle(fontWeight: FontWeight.bold)),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(exam['title']?.toString() ?? '', style: const TextStyle(fontWeight: FontWeight.w600)),
            const SizedBox(height: 12),
            ListTile(
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12), side: BorderSide(color: Colors.green.shade200)),
              leading: const Icon(Icons.menu_book, color: Colors.green),
              title: const Text('Chế độ Mở (Ôn tập)'),
              subtitle: const Text('Được chuyển tab, tra cứu tài liệu tự do. Không giám sát.'),
              onTap: () => Navigator.pop(ctx, 'OPEN'),
            ),
            const SizedBox(height: 8),
            ListTile(
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12), side: BorderSide(color: Colors.orange.shade300)),
              leading: const Icon(Icons.timer, color: Colors.deepOrange),
              title: const Text('Chế độ Đóng (Thi thử)'),
              subtitle: Text('Đếm ngược ${exam['defaultDurationMinutes']} phút, tự nộp khi hết giờ, cảnh báo khi rời màn hình.'),
              onTap: () => Navigator.pop(ctx, 'CLOSED'),
            ),
          ],
        ),
        actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Hủy'))],
      ),
    );
    if (mode == null || !mounted) return;
    context.go('/student/exam-room?examId=${exam['id']}&mode=$mode');
  }

  @override
  Widget build(BuildContext context) {
    final gradesAsync = ref.watch(activeGradesProvider);
    final user = ref.watch(authProvider).user;

    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Card(
            color: user?.isGrade1 == true ? Colors.orange.shade50 : Colors.indigo.shade50,
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    user?.isGrade1 == true
                        ? 'Chào bé ${user?.fullName ?? ""}! Chọn đề Toán vui học nhé'
                        : 'Kho đề ôn tập chung (Đã kiểm duyệt)',
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold),
                  ),
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: _searchCtrl,
                          onSubmitted: (_) => _load(),
                          decoration: const InputDecoration(
                            hintText: 'Tìm đề theo tên hoặc chủ đề (vd: Phân số, HK2)...',
                            prefixIcon: Icon(Icons.search),
                            isDense: true,
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      FilledButton(onPressed: _load, child: const Text('Tìm')),
                    ],
                  ),
                  const SizedBox(height: 10),
                  gradesAsync.when(
                    data: (grades) => Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      children: [
                        ChoiceChip(
                          label: const Text('Tất cả khối lớp'),
                          selected: _selectedGradeSubjectId == null,
                          onSelected: (_) {
                            setState(() => _selectedGradeSubjectId = null);
                            _load();
                          },
                        ),
                        for (final GradeView g in grades)
                          for (final GradeSubjectView s in g.subjects)
                            ChoiceChip(
                              label: Text('${g.name} • ${s.subjectName}'),
                              selected: _selectedGradeSubjectId == s.gradeSubjectId,
                              onSelected: (_) {
                                setState(() => _selectedGradeSubjectId = s.gradeSubjectId);
                                _load();
                              },
                            ),
                      ],
                    ),
                    loading: () => const LinearProgressIndicator(),
                    error: (e, _) => Text('Không tải được danh mục khối lớp: $e'),
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    children: [
                      ChoiceChip(
                        label: const Text('Cả năm'),
                        selected: _selectedSemester == null,
                        onSelected: (_) {
                          setState(() => _selectedSemester = null);
                          _load();
                        },
                      ),
                      ChoiceChip(
                        label: const Text('Học kỳ 1'),
                        selected: _selectedSemester == 1,
                        onSelected: (_) {
                          setState(() => _selectedSemester = 1);
                          _load();
                        },
                      ),
                      ChoiceChip(
                        label: const Text('Học kỳ 2'),
                        selected: _selectedSemester == 2,
                        onSelected: (_) {
                          setState(() => _selectedSemester = 2);
                          _load();
                        },
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 14),
          if (_loading)
            const Center(child: Padding(padding: EdgeInsets.all(32), child: CircularProgressIndicator()))
          else if (_error != null)
            Card(child: Padding(padding: const EdgeInsets.all(16), child: Text('Lỗi: $_error')))
          else if (_exams.isEmpty)
            const Card(child: Padding(padding: EdgeInsets.all(24), child: Center(child: Text('Không tìm thấy đề phù hợp.'))))
          else
            ..._exams.map((raw) {
              final e = raw as Map<String, dynamic>;
              return Card(
                margin: const EdgeInsets.only(bottom: 12),
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Wrap(
                        spacing: 8,
                        runSpacing: 4,
                        children: [
                          const Chip(
                            avatar: Icon(Icons.verified, size: 16, color: Colors.green),
                            label: Text('Đã duyệt'),
                            visualDensity: VisualDensity.compact,
                          ),
                          if (e['semester'] != null)
                            Chip(
                              label: Text('HK${e['semester']}'),
                              visualDensity: VisualDensity.compact,
                            ),
                          Chip(
                            label: Text('${e['questionCount']} câu • ${e['totalScore']} điểm'),
                            visualDensity: VisualDensity.compact,
                          ),
                          Chip(
                            avatar: const Icon(Icons.schedule, size: 16),
                            label: Text('${e['defaultDurationMinutes']} phút'),
                            visualDensity: VisualDensity.compact,
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Text(e['title']?.toString() ?? '', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                      if ((e['description']?.toString() ?? '').isNotEmpty) ...[
                        const SizedBox(height: 4),
                        Text(e['description'].toString(), style: TextStyle(color: Colors.grey.shade700)),
                      ],
                      const SizedBox(height: 12),
                      Align(
                        alignment: Alignment.centerRight,
                        child: FilledButton.icon(
                          icon: const Icon(Icons.play_arrow),
                          label: const Text('Bắt đầu làm bài'),
                          onPressed: () => _startExam(e),
                        ),
                      ),
                    ],
                  ),
                ),
              );
            }),
        ],
      ),
    );
  }
}
