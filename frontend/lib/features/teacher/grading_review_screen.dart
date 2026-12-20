import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';
import '../../core/widgets/math/math_text_renderer.dart';

/// Teacher split-pane grading & AI override screen with proctor violation logs (FR-GRD-03).
class GradingReviewScreen extends ConsumerStatefulWidget {
  const GradingReviewScreen({super.key});

  @override
  ConsumerState<GradingReviewScreen> createState() => _GradingReviewScreenState();
}

class _GradingReviewScreenState extends ConsumerState<GradingReviewScreen> {
  List<dynamic> _assignments = [];
  int? _selectedAssignmentId;
  List<dynamic> _submissions = [];
  Map<String, dynamic>? _detail;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final clsList = await ref.read(dioClientProvider).get('/classrooms/teaching') as List;
      final allAssigns = <Map<String, dynamic>>[];
      for (final c in clsList) {
        final cid = ((c as Map)['id'] as num).toInt();
        final assigns = await ref.read(dioClientProvider).get('/classrooms/$cid/assignments') as List;
        for (final a in assigns) {
          final m = Map<String, dynamic>.from(a as Map);
          m['classroomName'] = c['name'];
          allAssigns.add(m);
        }
      }
      setState(() {
        _assignments = allAssigns;
        if (allAssigns.isNotEmpty) {
          _selectedAssignmentId ??= (allAssigns.first['id'] as num).toInt();
        }
      });
      if (_selectedAssignmentId != null) await _loadSubmissions(_selectedAssignmentId!);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _loadSubmissions(int assignmentId) async {
    final rows = await ref.read(dioClientProvider).get('/assignments/$assignmentId/submissions') as List;
    setState(() {
      _selectedAssignmentId = assignmentId;
      _submissions = rows;
      _detail = null;
    });
  }

  Future<void> _openAttempt(int attemptId) async {
    final detail = await ref.read(dioClientProvider).get('/attempts/$attemptId/grading-detail') as Map<String, dynamic>;
    setState(() => _detail = detail);
  }

  Future<void> _overrideDialog(Map<String, dynamic> ans) async {
    final scoreCtrl = TextEditingController(text: ans['awardedScore']?.toString() ?? '0');
    final fbCtrl = TextEditingController(text: ans['teacherFeedback']?.toString() ?? '');
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Chấm / Ghi đè điểm (Tối đa ${ans['maxScore']}đ)'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: scoreCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Điểm Giáo viên')),
            const SizedBox(height: 10),
            TextField(controller: fbCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Nhận xét của Giáo viên')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Lưu điểm')),
        ],
      ),
    );
    if (ok == true) {
      await ref.read(dioClientProvider).put('/attempt-answers/${ans['answerId']}/grade', body: {
        'awardedScore': double.tryParse(scoreCtrl.text) ?? 0.0,
        'teacherFeedback': fbCtrl.text.trim(),
      });
      await _openAttempt((_detail!['attemptId'] as num).toInt());
      if (_selectedAssignmentId != null) await _loadSubmissions(_selectedAssignmentId!);
    }
  }

  Future<void> _exportCsv() async {
    if (_selectedAssignmentId == null) return;
    try {
      final res = await ref.read(dioClientProvider).dio.get<String>('/assignments/$_selectedAssignmentId/export-csv');
      final csv = res.data ?? '';
      if (!mounted) return;
      await showDialog<void>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('Bảng điểm CSV (UTF-8)'),
          content: SizedBox(
            width: 560,
            child: SingleChildScrollView(
              child: SelectableText(csv, style: const TextStyle(fontFamily: 'monospace', fontSize: 12)),
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Đóng')),
            FilledButton.icon(
              icon: const Icon(Icons.copy, size: 16),
              label: const Text('Sao chép CSV'),
              onPressed: () {
                Clipboard.setData(ClipboardData(text: csv));
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã sao chép CSV bảng điểm!')));
              },
            ),
          ],
        ),
      );
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi xuất CSV: $e')));
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    return Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (_assignments.isNotEmpty)
            Row(
              children: [
                Expanded(
                  child: DropdownButtonFormField<int>(
                    initialValue: _selectedAssignmentId,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Chọn bài giao cần chấm / xem giám sát'),
                    items: _assignments.map((a) {
                      final m = a as Map<String, dynamic>;
                      return DropdownMenuItem<int>(
                        value: (m['id'] as num).toInt(),
                        child: Text('[${m['classroomName']}] ${m['title']} (${m['examMode']})', overflow: TextOverflow.ellipsis),
                      );
                    }).toList(),
                    onChanged: (v) {
                      if (v != null) _loadSubmissions(v);
                    },
                  ),
                ),
                const SizedBox(width: 10),
                OutlinedButton.icon(
                  icon: const Icon(Icons.download),
                  label: const Text('Xuất CSV'),
                  onPressed: _selectedAssignmentId == null ? null : _exportCsv,
                ),
              ],
            ),
          const SizedBox(height: 12),
          Expanded(
            child: Row(
              children: [
                SizedBox(
                  width: 280,
                  child: Card(
                    child: _submissions.isEmpty
                        ? const Center(child: Text('Chưa có học sinh nộp bài.'))
                        : ListView.builder(
                            itemCount: _submissions.length,
                            itemBuilder: (_, i) {
                              final s = _submissions[i] as Map<String, dynamic>;
                              return ListTile(
                                title: Text(s['studentName'].toString()),
                                subtitle: Text('${s['totalScore']}/${s['maxScore']} • Rời tab: ${s['violationCount']}'),
                                trailing: (s['pendingManualCount'] as num? ?? 0) > 0
                                    ? const Icon(Icons.pending_actions, color: Colors.orange)
                                    : const Icon(Icons.check_circle, color: Colors.green),
                                onTap: () => _openAttempt((s['attemptId'] as num).toInt()),
                              );
                            },
                          ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Card(
                    child: _detail == null
                        ? const Center(child: Text('Chọn 1 bài nộp bên trái để xem chi tiết, log giám sát & ghi đè điểm AI.'))
                        : ListView(
                            padding: const EdgeInsets.all(16),
                            children: [
                              Text('${_detail!['studentName']} — ${_detail!['totalScore']}/${_detail!['maxScore']}',
                                  style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                              if (((_detail!['proctorLogs'] as List?) ?? []).isNotEmpty) ...[
                                const SizedBox(height: 8),
                                Container(
                                  padding: const EdgeInsets.all(10),
                                  decoration: BoxDecoration(color: Colors.red.shade50, borderRadius: BorderRadius.circular(10)),
                                  child: Text(
                                    'Log giám sát Chế độ Đóng (${_detail!['violationCount']} lần): '
                                    '${(_detail!['proctorLogs'] as List).map((l) => '${(l as Map)['eventType']} (${l['clientPlatform']})').join(', ')}',
                                    style: TextStyle(color: Colors.red.shade900, fontSize: 12),
                                  ),
                                ),
                              ],
                              const Divider(height: 20),
                              ...((_detail!['answers'] as List?) ?? []).map((ar) {
                                final a = ar as Map<String, dynamic>;
                                return Card(
                                  margin: const EdgeInsets.only(bottom: 10),
                                  child: Padding(
                                    padding: const EdgeInsets.all(12),
                                    child: Column(
                                      crossAxisAlignment: CrossAxisAlignment.start,
                                      children: [
                                        Row(
                                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                          children: [
                                            Text('Câu ${a['orderIndex']} (${a['gradingMode']})', style: const TextStyle(fontWeight: FontWeight.bold)),
                                            Chip(label: Text('${a['awardedScore'] ?? '-'} / ${a['maxScore']} • ${a['gradingStatus']}')),
                                          ],
                                        ),
                                        MathTextRenderer(a['promptText'].toString()),
                                        if (a['referenceAnswer'] != null)
                                          Padding(
                                            padding: const EdgeInsets.only(top: 6),
                                            child: Text('Đáp án mẫu: ${a['referenceAnswer']}', style: TextStyle(color: Colors.green.shade800, fontSize: 13)),
                                          ),
                                        Padding(
                                          padding: const EdgeInsets.only(top: 6),
                                          child: Text('Bài làm HS: ${a['studentAnswerPayload']}', style: const TextStyle(fontSize: 13)),
                                        ),
                                        if (((a['studentMediaUrls'] as List?) ?? []).isNotEmpty) ...[
                                          const SizedBox(height: 6),
                                          Wrap(
                                            spacing: 8,
                                            runSpacing: 6,
                                            children: ((a['studentMediaUrls'] as List?) ?? []).map((url) {
                                              final u = url.toString();
                                              return InkWell(
                                                onTap: () => showDialog<void>(
                                                  context: context,
                                                  builder: (ctx) => Dialog(
                                                    child: SizedBox(
                                                      width: 680,
                                                      height: 520,
                                                      child: InteractiveViewer(
                                                        maxScale: 4.0,
                                                        child: Image.network(u, fit: BoxFit.contain),
                                                      ),
                                                    ),
                                                  ),
                                                ),
                                                child: Chip(
                                                  avatar: const Icon(Icons.zoom_in, size: 16),
                                                  label: const Text('Xem ảnh bài làm / nét vẽ'),
                                                ),
                                              );
                                            }).toList(),
                                          ),
                                        ],
                                        if (a['aiFeedback'] != null)
                                          Padding(
                                            padding: const EdgeInsets.only(top: 4),
                                            child: Text('AI (${a['aiConfidence'] ?? '-'}): ${a['aiFeedback']}', style: TextStyle(color: Colors.indigo.shade700, fontSize: 13)),
                                          ),
                                        Align(
                                          alignment: Alignment.centerRight,
                                          child: TextButton.icon(
                                            icon: const Icon(Icons.edit),
                                            label: const Text('Chấm / Ghi đè điểm'),
                                            onPressed: () => _overrideDialog(a),
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                );
                              }),
                            ],
                          ),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
