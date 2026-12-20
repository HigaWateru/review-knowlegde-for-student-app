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
    final weakTopics = ((_stats?['weakTopics'] as List?) ?? []).cast<Map<String, dynamic>>();
    final missed = ((_stats?['mostMissedQuestions'] as List?) ?? []).cast<Map<String, dynamic>>();
    final completions = ((_stats?['assignmentCompletionRates'] as List?) ?? []).cast<Map<String, dynamic>>();

    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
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
            if (completions.isNotEmpty) ...[
              const SizedBox(height: 14),
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text('Tỷ lệ hoàn thành theo bài giao', style: TextStyle(fontWeight: FontWeight.bold)),
                      const SizedBox(height: 8),
                      ...completions.map((c) {
                        final pct = ((c['completionPercent'] as num?)?.toDouble() ?? 0.0).clamp(0.0, 100.0);
                        return Padding(
                          padding: const EdgeInsets.only(bottom: 8),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text('${c['title']} — ${c['submittedStudents']}/${c['totalStudents']} HS (${pct.toStringAsFixed(0)}%)'),
                              const SizedBox(height: 4),
                              LinearProgressIndicator(value: pct / 100.0, minHeight: 8, color: Colors.teal),
                            ],
                          ),
                        );
                      }),
                    ],
                  ),
                ),
              ),
            ],
            if (weakTopics.isNotEmpty) ...[
              const SizedBox(height: 14),
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text('Chuyên đề yếu chung của lớp', style: TextStyle(fontWeight: FontWeight.bold)),
                      const SizedBox(height: 8),
                      ...weakTopics.map((w) => ListTile(
                            dense: true,
                            contentPadding: EdgeInsets.zero,
                            leading: const Icon(Icons.warning_amber, color: Colors.orange),
                            title: Text(w['topicName'].toString()),
                            trailing: Text('${w['averageCorrectPercent']}% đúng', style: const TextStyle(fontWeight: FontWeight.bold)),
                          )),
                    ],
                  ),
                ),
              ),
            ],
            if (missed.isNotEmpty) ...[
              const SizedBox(height: 14),
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text('Câu hỏi học sinh sai nhiều nhất', style: TextStyle(fontWeight: FontWeight.bold)),
                      const SizedBox(height: 8),
                      ...missed.map((m) => ListTile(
                            dense: true,
                            contentPadding: EdgeInsets.zero,
                            leading: CircleAvatar(radius: 14, child: Text('${m['questionId']}', style: const TextStyle(fontSize: 10))),
                            title: Text(m['promptPreview'].toString(), maxLines: 2, overflow: TextOverflow.ellipsis),
                            subtitle: Text('${m['totalAnswers']} lượt trả lời'),
                            trailing: Text('${m['correctPercent']}%', style: TextStyle(fontWeight: FontWeight.bold, color: (m['correctPercent'] as num) < 60 ? Colors.red : Colors.green)),
                          )),
                    ],
                  ),
                ),
              ),
            ],
          ],
        ],
      ),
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
