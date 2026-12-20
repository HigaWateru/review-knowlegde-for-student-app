import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';
import '../../core/widgets/math/math_text_renderer.dart';

class AdminReviewQueueScreen extends ConsumerStatefulWidget {
  const AdminReviewQueueScreen({super.key});

  @override
  ConsumerState<AdminReviewQueueScreen> createState() => _AdminReviewQueueScreenState();
}

class _AdminReviewQueueScreenState extends ConsumerState<AdminReviewQueueScreen> {
  List<dynamic> _queue = [];
  List<dynamic> _published = [];
  Map<String, dynamic>? _inspected;
  bool _loading = true;
  int _tab = 0;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _queue = await ref.read(dioClientProvider).get('/admin/exams/review-queue') as List;
      _published = await ref.read(dioClientProvider).get('/exams/public') as List;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _inspect(int examId) async {
    final detail = await ref.read(dioClientProvider).get('/exams/$examId') as Map<String, dynamic>;
    setState(() => _inspected = detail);
  }

  Future<void> _approve(int examId) async {
    await ref.read(dioClientProvider).post('/admin/exams/$examId/approve', body: {'comment': 'Đã kiểm duyệt đạt chuẩn.'});
    setState(() => _inspected = null);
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
      setState(() => _inspected = null);
      await _load();
    }
  }

  Future<void> _archive(int examId) async {
    await ref.read(dioClientProvider).post('/admin/exams/$examId/archive', body: {'comment': 'Gỡ khỏi Kho chung bởi Admin.'});
    setState(() => _inspected = null);
    await _load();
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã gỡ/lưu trữ đề khỏi Kho chung!')));
  }

  @override
  Widget build(BuildContext context) {
    final activeList = _tab == 0 ? _queue : _published;
    final isWide = MediaQuery.sizeOf(context).width >= 960;

    final listPane = Column(
      children: [
        Padding(
          padding: const EdgeInsets.only(bottom: 10),
          child: SegmentedButton<int>(
            segments: [
              ButtonSegment(value: 0, label: Text('Chờ duyệt (${_queue.length})')),
              ButtonSegment(value: 1, label: Text('Đang mở (${_published.length})')),
            ],
            selected: {_tab},
            onSelectionChanged: (s) => setState(() {
              _tab = s.first;
              _inspected = null;
            }),
          ),
        ),
        Expanded(
          child: _loading
              ? const Center(child: CircularProgressIndicator())
              : activeList.isEmpty
                  ? const Center(child: Text('Danh sách trống.'))
                  : ListView.builder(
                      itemCount: activeList.length,
                      itemBuilder: (_, i) {
                        final e = activeList[i] as Map<String, dynamic>;
                        final id = (e['id'] as num).toInt();
                        return Card(
                          margin: const EdgeInsets.only(bottom: 8),
                          child: ListTile(
                            title: Text(e['title'].toString(), maxLines: 2, overflow: TextOverflow.ellipsis),
                            subtitle: Text('Tác giả: ${e['authorName']} • ${e['questionCount']} câu • ${e['totalScore']}đ'),
                            onTap: () => _inspect(id),
                          ),
                        );
                      },
                    ),
        ),
      ],
    );

    final inspectorPane = Card(
      child: _inspected == null
          ? const Center(child: Text('Chọn 1 đề thi để kiểm tra từng câu hỏi, LaTeX, đáp án mẫu và duyệt.'))
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Text((_inspected!['exam'] as Map)['title'].toString(), style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                const SizedBox(height: 6),
                Text('Trạng thái: ${(_inspected!['exam'] as Map)['status']} • Tổng điểm: ${(_inspected!['exam'] as Map)['totalScore']}'),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  children: [
                    if (_tab == 0) ...[
                      FilledButton.icon(icon: const Icon(Icons.check), label: const Text('Phê duyệt Kho chung'), onPressed: () => _approve(((_inspected!['exam'] as Map)['id'] as num).toInt())),
                      OutlinedButton.icon(icon: const Icon(Icons.close), label: const Text('Từ chối'), onPressed: () => _reject(((_inspected!['exam'] as Map)['id'] as num).toInt())),
                    ] else
                      OutlinedButton.icon(icon: const Icon(Icons.archive), label: const Text('Gỡ / Lưu trữ'), onPressed: () => _archive(((_inspected!['exam'] as Map)['id'] as num).toInt())),
                  ],
                ),
                const Divider(height: 20),
                ...((_inspected!['questions'] as List?) ?? []).map((qr) {
                  final q = qr as Map<String, dynamic>;
                  return Card(
                    color: Colors.grey.shade50,
                    margin: const EdgeInsets.only(bottom: 8),
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('Câu ${q['orderIndex']} • ${q['questionType']} • ${q['gradingMode']} • ${q['maxScore']}đ',
                              style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 12)),
                          const SizedBox(height: 4),
                          MathTextRenderer(q['promptText'].toString()),
                          if ((q['referenceAnswer']?.toString() ?? '').isNotEmpty)
                            Padding(
                              padding: const EdgeInsets.only(top: 4),
                              child: Text('Đáp án mẫu: ${q['referenceAnswer']}', style: TextStyle(color: Colors.green.shade800, fontSize: 12)),
                            ),
                        ],
                      ),
                    ),
                  );
                }),
                if (((_inspected!['reviewLogs'] as List?) ?? []).isNotEmpty) ...[
                  const Divider(height: 20),
                  const Text('Nhật ký kiểm duyệt:', style: TextStyle(fontWeight: FontWeight.bold)),
                  ...((_inspected!['reviewLogs'] as List?) ?? []).map((lr) {
                    final l = lr as Map<String, dynamic>;
                    return Text('• ${l['fromStatus']} → ${l['toStatus']}: ${l['comment'] ?? ''}', style: const TextStyle(fontSize: 12));
                  }),
                ],
              ],
            ),
    );

    return Padding(
      padding: const EdgeInsets.all(16),
      child: isWide
          ? Row(children: [SizedBox(width: 340, child: listPane), const SizedBox(width: 14), Expanded(child: inspectorPane)])
          : Column(children: [SizedBox(height: 250, child: listPane), const SizedBox(height: 12), Expanded(child: inspectorPane)]),
    );
  }
}
