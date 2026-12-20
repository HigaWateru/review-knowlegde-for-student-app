import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';

class AdminCurriculumScreen extends ConsumerStatefulWidget {
  const AdminCurriculumScreen({super.key});

  @override
  ConsumerState<AdminCurriculumScreen> createState() => _AdminCurriculumScreenState();
}

class _AdminCurriculumScreenState extends ConsumerState<AdminCurriculumScreen> {
  List<dynamic> _grades = [];
  Map<int, List<dynamic>> _trees = {};
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final grades = await ref.read(dioClientProvider).get('/admin/curriculum/grades') as List;
      final trees = <int, List<dynamic>>{};
      for (final gr in grades) {
        final g = gr as Map<String, dynamic>;
        if (g['active'] == true) {
          for (final sr in ((g['subjects'] as List?) ?? [])) {
            final s = sr as Map<String, dynamic>;
            if (s['active'] == true) {
              final gsId = (s['gradeSubjectId'] as num).toInt();
              trees[gsId] = await ref.read(dioClientProvider).get('/curriculum/grade-subjects/$gsId/tree') as List;
            }
          }
        }
      }
      setState(() {
        _grades = grades;
        _trees = trees;
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _toggleGrade(int id, bool next) async {
    await ref.read(dioClientProvider).patch('/admin/curriculum/grades/$id', body: {'active': next});
    await _load();
    ref.invalidate(activeGradesProvider);
  }

  Future<void> _addChapterDialog(int gradeSubjectId, int nextIndex) async {
    final nameCtrl = TextEditingController();
    int semester = 1;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('Thêm Chương mới'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Tên chương')),
              const SizedBox(height: 10),
              DropdownButtonFormField<int>(
                initialValue: semester,
                decoration: const InputDecoration(labelText: 'Học kỳ'),
                items: const [
                  DropdownMenuItem(value: 1, child: Text('Học kỳ 1')),
                  DropdownMenuItem(value: 2, child: Text('Học kỳ 2')),
                ],
                onChanged: (v) => setS(() => semester = v ?? 1),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Thêm')),
          ],
        ),
      ),
    );
    if (ok == true && nameCtrl.text.trim().isNotEmpty) {
      await ref.read(dioClientProvider).post('/admin/curriculum/chapters', body: {
        'gradeSubjectId': gradeSubjectId,
        'semester': semester,
        'orderIndex': nextIndex,
        'name': nameCtrl.text.trim(),
      });
      await _load();
    }
  }

  Future<void> _addTopicDialog(int chapterId, int nextIndex) async {
    final nameCtrl = TextEditingController();
    final descCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Thêm Chuyên đề mới'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Tên chuyên đề')),
            const SizedBox(height: 10),
            TextField(controller: descCtrl, decoration: const InputDecoration(labelText: 'Mô tả ngắn')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Thêm')),
        ],
      ),
    );
    if (ok == true && nameCtrl.text.trim().isNotEmpty) {
      await ref.read(dioClientProvider).post('/admin/curriculum/topics', body: {
        'chapterId': chapterId,
        'orderIndex': nextIndex,
        'name': nameCtrl.text.trim(),
        'description': descCtrl.text.trim(),
      });
      await _load();
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('Khung chương trình 12 lớp (MVP bật Lớp 1 & Lớp 6 Toán)', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
        const SizedBox(height: 10),
        ..._grades.map((gr) {
          final g = gr as Map<String, dynamic>;
          final active = g['active'] == true;
          final subjects = (g['subjects'] as List?) ?? [];
          return Card(
            margin: const EdgeInsets.only(bottom: 10),
            child: ExpansionTile(
              title: Row(
                children: [
                  Expanded(child: Text('${g['name']} (${g['educationStage']})', style: const TextStyle(fontWeight: FontWeight.w600))),
                  Switch(
                    value: active,
                    onChanged: (v) => _toggleGrade((g['id'] as num).toInt(), v),
                  ),
                ],
              ),
              subtitle: Text('Môn: ${subjects.isEmpty ? "Chưa kích hoạt" : subjects.map((s) => (s as Map)['subjectName']).join(', ')}'),
              children: [
                if (!active)
                  const Padding(padding: EdgeInsets.all(12), child: Text('Khối lớp đang tạm tắt — bật công tắc để mở rộng.'))
                else
                  ...subjects.where((s) => (s as Map)['active'] == true).map((sr) {
                    final s = sr as Map<String, dynamic>;
                    final gsId = (s['gradeSubjectId'] as num).toInt();
                    final chapters = _trees[gsId] ?? [];
                    return Padding(
                      padding: const EdgeInsets.fromLTRB(16, 0, 16, 14),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Row(
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              Text('${s['subjectName']} — ${chapters.length} chương', style: const TextStyle(fontWeight: FontWeight.bold)),
                              TextButton.icon(
                                icon: const Icon(Icons.add),
                                label: const Text('Thêm chương'),
                                onPressed: () => _addChapterDialog(gsId, chapters.length + 1),
                              ),
                            ],
                          ),
                          ...chapters.map((cr) {
                            final c = cr as Map<String, dynamic>;
                            final cid = (c['id'] as num).toInt();
                            final topics = (c['topics'] as List?) ?? [];
                            return Card(
                              color: Colors.grey.shade50,
                              margin: const EdgeInsets.only(bottom: 6),
                              child: Padding(
                                padding: const EdgeInsets.all(10),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Row(
                                      children: [
                                        Expanded(child: Text('HK${c['semester']} • ${c['name']}', style: const TextStyle(fontWeight: FontWeight.w600))),
                                        IconButton(
                                          tooltip: 'Thêm chuyên đề',
                                          icon: const Icon(Icons.add_circle_outline, size: 18),
                                          onPressed: () => _addTopicDialog(cid, topics.length + 1),
                                        ),
                                      ],
                                    ),
                                    ...topics.map((tr) => Padding(
                                          padding: const EdgeInsets.only(left: 12, top: 2),
                                          child: Text('• ${(tr as Map)['name']}', style: TextStyle(fontSize: 13, color: Colors.grey.shade800)),
                                        )),
                                  ],
                                ),
                              ),
                            );
                          }),
                        ],
                      ),
                    );
                  }),
              ],
            ),
          );
        }),
      ],
    );
  }
}
