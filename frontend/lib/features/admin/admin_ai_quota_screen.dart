import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';

class AdminAiQuotaScreen extends ConsumerStatefulWidget {
  const AdminAiQuotaScreen({super.key});

  @override
  ConsumerState<AdminAiQuotaScreen> createState() => _AdminAiQuotaScreenState();
}

class _AdminAiQuotaScreenState extends ConsumerState<AdminAiQuotaScreen> {
  final _dailyCtrl = TextEditingController();
  final _monthlyCtrl = TextEditingController();
  Map<String, dynamic>? _quota;
  Map<String, dynamic>? _jobsMonitor;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _dailyCtrl.dispose();
    _monthlyCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final q = await ref.read(dioClientProvider).get('/admin/ai-quota') as Map<String, dynamic>;
      final m = await ref.read(dioClientProvider).get('/admin/ai-jobs') as Map<String, dynamic>;
      _quota = q;
      _jobsMonitor = m;
      _dailyCtrl.text = q['dailyLimit'].toString();
      _monthlyCtrl.text = q['monthlyLimit'].toString();
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _save() async {
    await ref.read(dioClientProvider).put('/admin/ai-quota', body: {
      'dailyLimit': int.tryParse(_dailyCtrl.text) ?? 500,
      'monthlyLimit': int.tryParse(_monthlyCtrl.text) ?? 10000,
    });
    await _load();
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã cập nhật hạn mức AI!')));
  }

  Future<void> _retryJob(int jobId) async {
    await ref.read(dioClientProvider).post('/admin/ai-jobs/$jobId/retry', body: {});
    await _load();
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Đã chạy lại AI Job #$jobId!')));
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    final jobs = ((_jobsMonitor?['jobs'] as List?) ?? []).cast<Map<String, dynamic>>();

    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 820),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(20),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Text('Quản lý Hạn mức AI chấm bài', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                          const SizedBox(height: 10),
                          Text('Đã dùng hôm nay: ${_quota?['usedToday']} / ${_quota?['dailyLimit']} • Tháng này: ${_quota?['usedMonth']} / ${_quota?['monthlyLimit']}'),
                          const SizedBox(height: 14),
                          Wrap(
                            spacing: 12,
                            runSpacing: 12,
                            children: [
                              SizedBox(
                                width: 220,
                                child: TextField(controller: _dailyCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Giới hạn / ngày')),
                              ),
                              SizedBox(
                                width: 220,
                                child: TextField(controller: _monthlyCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Giới hạn / tháng')),
                              ),
                              FilledButton(onPressed: _save, child: const Text('Lưu cấu hình Quota')),
                            ],
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 14),
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(20),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('Giám sát Hàng đợi AI Grading Jobs', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                          const SizedBox(height: 8),
                          Wrap(
                            spacing: 8,
                            runSpacing: 6,
                            children: [
                              Chip(label: Text('Chờ: ${_jobsMonitor?['pendingCount'] ?? 0}')),
                              Chip(backgroundColor: Colors.green.shade100, label: Text('Thành công: ${_jobsMonitor?['succeededCount'] ?? 0}')),
                              Chip(backgroundColor: Colors.orange.shade100, label: Text('Fallback GV: ${_jobsMonitor?['fallbackCount'] ?? 0}')),
                              Chip(backgroundColor: Colors.red.shade100, label: Text('Lỗi: ${_jobsMonitor?['failedCount'] ?? 0}')),
                              Chip(label: Text('Tổng token: ${_jobsMonitor?['totalTokensUsed'] ?? 0}')),
                            ],
                          ),
                          const Divider(height: 20),
                          if (jobs.isEmpty)
                            const Text('Chưa có AI job nào được ghi nhận.')
                          else
                            ...jobs.map((j) {
                              final st = j['status']?.toString() ?? '';
                              final canRetry = st == 'FAILED' || st == 'FALLBACK_MANUAL';
                              return ListTile(
                                contentPadding: EdgeInsets.zero,
                                title: Text('Job #${j['id']} • Answer #${j['attemptAnswerId']} • $st'),
                                subtitle: Text(
                                  'Provider: ${j['providerName'] ?? '-'} • Tokens: ${j['tokensUsed'] ?? 0} • Retry: ${j['retryCount']}'
                                  '${(j['errorMessage']?.toString() ?? '').isNotEmpty ? '\nLỗi: ${j['errorMessage']}' : ''}',
                                ),
                                trailing: canRetry
                                    ? OutlinedButton.icon(
                                        icon: const Icon(Icons.replay, size: 16),
                                        label: const Text('Thử lại'),
                                        onPressed: () => _retryJob((j['id'] as num).toInt()),
                                      )
                                    : null,
                              );
                            }),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
