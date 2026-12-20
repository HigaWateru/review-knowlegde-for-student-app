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
      _quota = q;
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

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 520),
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Card(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text('Quản lý Hạn mức AI chấm bài', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 12),
                  Text('Đã dùng hôm nay: ${_quota?['usedToday']} / ${_quota?['dailyLimit']}'),
                  Text('Đã dùng tháng này: ${_quota?['usedMonth']} / ${_quota?['monthlyLimit']}'),
                  const Divider(height: 24),
                  TextField(controller: _dailyCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Giới hạn lượt AI / ngày')),
                  const SizedBox(height: 12),
                  TextField(controller: _monthlyCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Giới hạn lượt AI / tháng')),
                  const SizedBox(height: 18),
                  FilledButton(onPressed: _save, child: const Text('Lưu cấu hình Quota')),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
