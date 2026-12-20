import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class AttemptHistoryScreen extends ConsumerStatefulWidget {
  const AttemptHistoryScreen({super.key});

  @override
  ConsumerState<AttemptHistoryScreen> createState() => _AttemptHistoryScreenState();
}

class _AttemptHistoryScreenState extends ConsumerState<AttemptHistoryScreen> {
  List<dynamic> _attempts = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _attempts = await ref.read(dioClientProvider).get('/attempts/my') as List;
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    return RefreshIndicator(
      onRefresh: _load,
      child: _attempts.isEmpty
          ? ListView(
              padding: const EdgeInsets.all(24),
              children: const [
                Card(
                  child: Padding(
                    padding: EdgeInsets.all(24),
                    child: Center(child: Text('Bạn chưa có lịch sử làm bài nào.')),
                  ),
                ),
              ],
            )
          : ListView.builder(
              padding: const EdgeInsets.all(16),
              itemCount: _attempts.length,
              itemBuilder: (_, i) {
                final a = _attempts[i] as Map<String, dynamic>;
                final id = (a['attemptId'] as num).toInt();
                final status = a['status']?.toString() ?? '';
                final isInProgress = status == 'IN_PROGRESS';
                final isClosed = a['examMode'] == 'CLOSED';
                return Card(
                  margin: const EdgeInsets.only(bottom: 10),
                  child: ListTile(
                    leading: CircleAvatar(
                      backgroundColor: isInProgress
                          ? Colors.orange.shade100
                          : isClosed
                              ? Colors.indigo.shade100
                              : Colors.green.shade100,
                      child: Icon(
                        isInProgress ? Icons.pending : (isClosed ? Icons.timer : Icons.menu_book),
                        color: isInProgress ? Colors.deepOrange : (isClosed ? Colors.indigo : Colors.green),
                      ),
                    ),
                    title: Text(a['examTitle']?.toString() ?? '', style: const TextStyle(fontWeight: FontWeight.w600)),
                    subtitle: Text(
                      isInProgress
                          ? 'Đang làm dở • Chế độ ${a['examMode']}'
                          : 'Điểm: ${a['totalScore']} / ${a['maxScore']} • $status • ${a['examMode']}'
                              '${(a['violationCount'] as num? ?? 0) > 0 ? ' • Rời tab: ${a['violationCount']}' : ''}',
                    ),
                    trailing: FilledButton(
                      onPressed: () {
                        if (isInProgress) {
                          context.go('/student/exam-room?attemptId=$id&mode=${a['examMode']}');
                        } else {
                          context.go('/student/attempts/$id/result');
                        }
                      },
                      child: Text(isInProgress ? 'Làm tiếp' : 'Xem kết quả'),
                    ),
                  ),
                );
              },
            ),
    );
  }
}
