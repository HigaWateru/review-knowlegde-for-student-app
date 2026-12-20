import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class WeaknessAnalyticsScreen extends ConsumerStatefulWidget {
  const WeaknessAnalyticsScreen({super.key});

  @override
  ConsumerState<WeaknessAnalyticsScreen> createState() => _WeaknessAnalyticsScreenState();
}

class _WeaknessAnalyticsScreenState extends ConsumerState<WeaknessAnalyticsScreen> {
  Map<String, dynamic>? _report;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final data = await ref.read(dioClientProvider).get('/students/me/weaknesses') as Map<String, dynamic>;
      setState(() => _report = data);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    final all = ((_report?['allTopics'] as List?) ?? []).cast<Map<String, dynamic>>();
    final recs = ((_report?['recommendedExams'] as List?) ?? []).cast<Map<String, dynamic>>();

    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text('Mức độ nắm vững theo Chuyên đề', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
          const SizedBox(height: 10),
          if (all.isEmpty)
            const Card(child: Padding(padding: EdgeInsets.all(20), child: Text('Hãy làm bài tập để hệ thống phân tích điểm mạnh / điểm yếu cho bạn nhé!')))
          else
            ...all.map((t) {
              final pct = ((t['masteryPercent'] as num?)?.toDouble() ?? 0.0).clamp(0.0, 100.0);
              final isWeak = t['isWeak'] == true;
              return Card(
                margin: const EdgeInsets.only(bottom: 10),
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(child: Text(t['topicName']?.toString() ?? '', style: const TextStyle(fontWeight: FontWeight.w600))),
                          if (isWeak)
                            Chip(
                              backgroundColor: Colors.red.shade100,
                              label: const Text('Cần ôn thêm', style: TextStyle(fontSize: 12)),
                              visualDensity: VisualDensity.compact,
                            ),
                          const SizedBox(width: 6),
                          Text('${pct.toStringAsFixed(0)}%', style: TextStyle(fontWeight: FontWeight.bold, color: isWeak ? Colors.red : Colors.green.shade700)),
                        ],
                      ),
                      const SizedBox(height: 6),
                      LinearProgressIndicator(
                        value: pct / 100.0,
                        minHeight: 8,
                        borderRadius: BorderRadius.circular(6),
                        color: isWeak ? Colors.red : (pct >= 80 ? Colors.green : Colors.orange),
                      ),
                      const SizedBox(height: 4),
                      Text('Đã làm: ${t['totalQuestionsAnswered']} câu • Đúng: ${t['correctCount']} câu', style: TextStyle(fontSize: 12, color: Colors.grey.shade600)),
                    ],
                  ),
                ),
              );
            }),
          if (recs.isNotEmpty) ...[
            const SizedBox(height: 16),
            Text('Đề gợi ý để cải thiện chuyên đề yếu', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
            const SizedBox(height: 8),
            ...recs.map((e) => Card(
                  child: ListTile(
                    leading: const Icon(Icons.auto_awesome, color: Colors.indigo),
                    title: Text(e['title']?.toString() ?? ''),
                    subtitle: Text('${e['defaultDurationMinutes']} phút • ${e['totalScore']} điểm'),
                    trailing: FilledButton(
                      onPressed: () => context.go('/student/exam-room?examId=${e['examId']}&mode=OPEN'),
                      child: const Text('Luyện ngay'),
                    ),
                  ),
                )),
          ],
        ],
      ),
    );
  }
}
