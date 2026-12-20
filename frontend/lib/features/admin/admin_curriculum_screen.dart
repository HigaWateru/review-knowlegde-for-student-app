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
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _grades = await ref.read(dioClientProvider).get('/admin/curriculum/grades') as List;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _toggleGrade(int id, bool next) async {
    await ref.read(dioClientProvider).patch('/admin/curriculum/grades/$id', body: {'active': next});
    await _load();
    ref.invalidate(activeGradesProvider);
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
          final subjects = ((g['subjects'] as List?) ?? []).map((s) => (s as Map)['subjectName']).join(', ');
          return Card(
            margin: const EdgeInsets.only(bottom: 8),
            child: SwitchListTile(
              title: Text('${g['name']} (${g['educationStage']})', style: const TextStyle(fontWeight: FontWeight.w600)),
              subtitle: Text('Môn đã ánh xạ: ${subjects.isEmpty ? "Chưa kích hoạt" : subjects}'),
              value: active,
              onChanged: (v) => _toggleGrade((g['id'] as num).toInt(), v),
            ),
          );
        }),
      ],
    );
  }
}
