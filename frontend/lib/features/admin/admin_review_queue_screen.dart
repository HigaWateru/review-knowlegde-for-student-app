import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';

class AdminReviewQueueScreen extends ConsumerStatefulWidget {
  const AdminReviewQueueScreen({super.key});

  @override
  ConsumerState<AdminReviewQueueScreen> createState() => _AdminReviewQueueScreenState();
}

class _AdminReviewQueueScreenState extends ConsumerState<AdminReviewQueueScreen> {
  List<dynamic> _queue = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _queue = await ref.read(dioClientProvider).get('/admin/exams/review-queue') as List;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _approve(int examId) async {
    await ref.read(dioClientProvider).post('/admin/exams/$examId/approve', body: {'comment': 'Đã kiểm duyệt đạt chuẩn.'});
    await _load();
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã xuất bản đề lên Kho chung!')));
  }

  Future<void> _reject(int examId) async {
    final ctrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Từ chối đề (Bắt buộc nhập lý do)'),
        content: TextField(controller: ctrl, maxLines: 3, decoration: const InputDecoration(labelText: 'Lý do từ chối')),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Từ chối')),
        ],
      ),
    );
    if (ok == true && ctrl.text.trim().isNotEmpty) {
      await ref.read(dioClientProvider).post('/admin/exams/$examId/reject', body: {'comment': ctrl.text.trim()});
      await _load();
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    if (_queue.isEmpty) {
      return const Center(child: Text('Không có đề Kho chung nào đang chờ duyệt.'));
    }
    return ListView.builder(
      padding: const EdgeInsets.all(16),
      itemCount: _queue.length,
      itemBuilder: (_, i) {
        final e = _queue[i] as Map<String, dynamic>;
        final id = (e['id'] as num).toInt();
        return Card(
          margin: const EdgeInsets.only(bottom: 12),
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(e['title'].toString(), style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                const SizedBox(height: 4),
                Text('Tác giả: ${e['authorName']} • ${e['questionCount']} câu • ${e['totalScore']} điểm'),
                const SizedBox(height: 12),
                Row(
                  mainAxisAlignment: MainAxisAlignment.end,
                  children: [
                    OutlinedButton.icon(icon: const Icon(Icons.close), label: const Text('Từ chối'), onPressed: () => _reject(id)),
                    const SizedBox(width: 8),
                    FilledButton.icon(icon: const Icon(Icons.check), label: const Text('Phê duyệt Kho chung'), onPressed: () => _approve(id)),
                  ],
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}
