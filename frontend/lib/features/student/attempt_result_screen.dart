import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';
import '../../core/widgets/math/math_text_renderer.dart';

class AttemptResultScreen extends ConsumerStatefulWidget {
  final int attemptId;
  const AttemptResultScreen({super.key, required this.attemptId});

  @override
  ConsumerState<AttemptResultScreen> createState() => _AttemptResultScreenState();
}

class _AttemptResultScreenState extends ConsumerState<AttemptResultScreen> {
  Map<String, dynamic>? _result;
  bool _loading = true;
  Timer? _pollTimer;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    super.dispose();
  }

  Future<void> _load({bool silent = false}) async {
    if (!silent) setState(() => _loading = true);
    try {
      final data = await ref.read(dioClientProvider).get('/attempts/${widget.attemptId}/result') as Map<String, dynamic>;
      if (!mounted) return;
      setState(() => _result = data);
      _syncPolling(data['status']?.toString());
    } catch (e) {
      if (mounted && !silent) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
      }
    } finally {
      if (mounted && !silent) setState(() => _loading = false);
    }
  }

  /// Auto-polls every 3s while async AI grading jobs are still running (FR-GRD-02).
  void _syncPolling(String? status) {
    final questions = ((_result?['questions'] as List?) ?? []);
    final hasAiQueued = questions.any((q) => (q as Map)['gradingStatus'] == 'AI_QUEUED');
    if (status == 'GRADING' && hasAiQueued) {
      _pollTimer ??= Timer.periodic(const Duration(seconds: 3), (_) => _load(silent: true));
    } else {
      _pollTimer?.cancel();
      _pollTimer = null;
    }
  }

  @override
  Widget build(BuildContext context) {
    final hasAiQueued = ((_result?['questions'] as List?) ?? [])
        .any((q) => (q as Map)['gradingStatus'] == 'AI_QUEUED');

    return Scaffold(
      appBar: AppBar(
        title: const Text('Kết quả bài làm'),
        leading: IconButton(icon: const Icon(Icons.arrow_back), onPressed: () => context.go('/student/bank')),
        actions: [
          IconButton(tooltip: 'Làm mới (cập nhật điểm AI)', icon: const Icon(Icons.refresh), onPressed: _load),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _result == null
              ? const Center(child: Text('Không tìm thấy kết quả.'))
              : ListView(
                  padding: const EdgeInsets.all(16),
                  children: [
                    if (hasAiQueued)
                      Card(
                        color: Colors.amber.shade50,
                        margin: const EdgeInsets.only(bottom: 12),
                        child: const ListTile(
                          leading: SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2.5)),
                          title: Text('AI đang đối chiếu câu tự luận với đáp án mẫu...'),
                          subtitle: Text('Trang sẽ tự động cập nhật điểm mỗi 3 giây.'),
                        ),
                      ),
                    Card(
                      color: Colors.indigo.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(20),
                        child: Column(
                          children: [
                            Text(_result!['examTitle']?.toString() ?? '', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                            const SizedBox(height: 10),
                            Text(
                              '${_result!['totalScore']} / ${_result!['maxScore']}',
                              style: Theme.of(context).textTheme.displaySmall?.copyWith(fontWeight: FontWeight.bold, color: Colors.indigo),
                            ),
                            const SizedBox(height: 8),
                            Wrap(
                              spacing: 8,
                              children: [
                                Chip(label: Text('Trạng thái: ${_result!['status']}')),
                                Chip(label: Text('Tự chấm: ${_result!['autoScore']}')),
                                Chip(label: Text('AI / GV: ${_result!['manualOrAiScore']}')),
                                if ((_result!['violationCount'] as num? ?? 0) > 0)
                                  Chip(backgroundColor: Colors.red.shade100, label: Text('Rời tab: ${_result!['violationCount']} lần')),
                              ],
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),
                    ...((_result!['questions'] as List?) ?? []).map((raw) {
                      final q = raw as Map<String, dynamic>;
                      final status = q['gradingStatus']?.toString() ?? '';
                      final isCorrect = q['isCorrect'] == true;
                      return Card(
                        margin: const EdgeInsets.only(bottom: 12),
                        child: Padding(
                          padding: const EdgeInsets.all(16),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                children: [
                                  Text('Câu ${q['orderIndex']}', style: const TextStyle(fontWeight: FontWeight.bold)),
                                  Chip(
                                    backgroundColor: status == 'AI_QUEUED' || status == 'PENDING_MANUAL_REVIEW'
                                        ? Colors.amber.shade100
                                        : isCorrect
                                            ? Colors.green.shade100
                                            : Colors.red.shade50,
                                    label: Text('${q['awardedScore'] ?? '...'} / ${q['maxScore']} • $status'),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 8),
                              MathTextRenderer(q['promptText']?.toString() ?? ''),
                              if (((q['studentMediaUrls'] as List?) ?? []).isNotEmpty) ...[
                                const SizedBox(height: 8),
                                Wrap(
                                  spacing: 8,
                                  runSpacing: 6,
                                  children: ((q['studentMediaUrls'] as List?) ?? []).map((u) => InkWell(
                                        onTap: () => showDialog<void>(
                                          context: context,
                                          builder: (ctx) => Dialog(
                                            child: SizedBox(
                                              width: 640,
                                              height: 480,
                                              child: InteractiveViewer(
                                                maxScale: 4.0,
                                                child: Image.network(u.toString(), fit: BoxFit.contain),
                                              ),
                                            ),
                                          ),
                                        ),
                                        child: const Chip(
                                          avatar: Icon(Icons.image, size: 16),
                                          label: Text('Xem ảnh bài làm'),
                                        ),
                                      )).toList(),
                                ),
                              ],
                              if ((q['aiFeedback']?.toString() ?? '').isNotEmpty) ...[
                                const SizedBox(height: 8),
                                Text('Nhận xét hệ thống/AI: ${q['aiFeedback']}', style: TextStyle(color: Colors.indigo.shade800)),
                              ],
                              if ((q['teacherFeedback']?.toString() ?? '').isNotEmpty) ...[
                                const SizedBox(height: 4),
                                Text('Nhận xét Giáo viên: ${q['teacherFeedback']}', style: TextStyle(color: Colors.teal.shade800, fontWeight: FontWeight.w600)),
                              ],
                              if (q['solutionVisible'] == true && (q['solutionExplanation']?.toString() ?? '').isNotEmpty) ...[
                                const Divider(height: 18),
                                Text('Lời giải mẫu:', style: TextStyle(fontWeight: FontWeight.bold, color: Colors.green.shade800)),
                                const SizedBox(height: 4),
                                MathTextRenderer(q['solutionExplanation'].toString()),
                              ],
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
