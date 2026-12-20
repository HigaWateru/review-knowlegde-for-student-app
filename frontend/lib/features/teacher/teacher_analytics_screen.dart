import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';

class TeacherAnalyticsScreen extends ConsumerStatefulWidget {
  final int? classroomId;
  const TeacherAnalyticsScreen({super.key, this.classroomId});

  @override
  ConsumerState<TeacherAnalyticsScreen> createState() => _TeacherAnalyticsScreenState();
}

class _TeacherAnalyticsScreenState extends ConsumerState<TeacherAnalyticsScreen> {
  List<dynamic> _classrooms = [];
  int? _selectedId;
  Map<String, dynamic>? _stats;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _selectedId = widget.classroomId;
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final cls = await ref.read(dioClientProvider).get('/classrooms/teaching') as List;
      _classrooms = cls;
      if (_selectedId == null && cls.isNotEmpty) {
        _selectedId = ((cls.first as Map)['id'] as num).toInt();
      }
      if (_selectedId != null) {
        _stats = await ref.read(dioClientProvider).get('/classrooms/$_selectedId/analytics') as Map<String, dynamic>;
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        if (_classrooms.isNotEmpty)
          DropdownButtonFormField<int>(
            initialValue: _selectedId,
            decoration: const InputDecoration(labelText: 'Chọn lớp học'),
            items: _classrooms.map((c) {
              final m = c as Map<String, dynamic>;
              return DropdownMenuItem(value: (m['id'] as num).toInt(), child: Text(m['name'].toString()));
            }).toList(),
            onChanged: (v) async {
              _selectedId = v;
              await _load();
            },
          ),
        const SizedBox(height: 14),
        if (_stats == null)
          const Card(child: Padding(padding: EdgeInsets.all(20), child: Text('Chưa có dữ liệu thống kê.')))
        else ...[
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: [
              _statCard('Sĩ số', '${_stats!['studentCount']}', Icons.people),
              _statCard('Số bài giao', '${_stats!['assignmentCount']}', Icons.assignment),
              _statCard('Lượt đã nộp', '${_stats!['submittedAttemptCount']}', Icons.done_all),
              _statCard('Điểm TB (/10)', '${_stats!['averageScore']}', Icons.star),
            ],
          ),
          const SizedBox(height: 16),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text('Phổ điểm lớp học', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 10),
                  ...((_stats!['scoreDistribution'] as List?) ?? []).map((br) {
                    final b = br as Map<String, dynamic>;
                    return Padding(
                      padding: const EdgeInsets.only(bottom: 8),
                      child: Row(
                        children: [
                          SizedBox(width: 90, child: Text(b['label'].toString())),
                          Expanded(child: LinearProgressIndicator(value: ((b['count'] as num).toDouble() / 10.0).clamp(0.0, 1.0), minHeight: 10)),
                          const SizedBox(width: 10),
                          Text('${b['count']} bài'),
                        ],
                      ),
                    );
                  }),
                ],
              ),
            ),
          ),
        ],
      ],
    );
  }

  Widget _statCard(String label, String value, IconData icon) => SizedBox(
        width: 180,
        child: Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Row(
              children: [
                Icon(icon, color: Colors.indigo),
                const SizedBox(width: 10),
                Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(label, style: TextStyle(fontSize: 12, color: Colors.grey.shade700)),
                  Text(value, style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
                ]),
              ],
            ),
          ),
        ),
      );
}
