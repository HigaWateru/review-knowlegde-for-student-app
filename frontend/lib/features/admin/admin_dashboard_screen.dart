import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class AdminDashboardScreen extends ConsumerStatefulWidget {
  const AdminDashboardScreen({super.key});

  @override
  ConsumerState<AdminDashboardScreen> createState() => _AdminDashboardScreenState();
}

class _AdminDashboardScreenState extends ConsumerState<AdminDashboardScreen> {
  Map<String, dynamic>? _overview;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _overview = await ref.read(dioClientProvider).get('/admin/analytics/overview') as Map<String, dynamic>;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    final o = _overview ?? {};
    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          Text('Tổng quan Hệ thống', style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold)),
          const SizedBox(height: 12),
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: [
              _kpi('Học sinh', '${o['totalStudents'] ?? 0}', Icons.face, Colors.indigo, () => context.go('/admin/users')),
              _kpi('Giáo viên', '${o['totalTeachers'] ?? 0}', Icons.menu_book, Colors.teal, () => context.go('/admin/users')),
              _kpi('GV chờ duyệt', '${o['pendingTeachers'] ?? 0}', Icons.person_add, Colors.orange, () => context.go('/admin/users')),
              _kpi('Đề chờ duyệt', '${o['pendingReviewExams'] ?? 0}', Icons.rate_review, Colors.deepOrange, () => context.go('/admin/review-queue')),
              _kpi('Đề Kho chung', '${o['publishedPublicExams'] ?? 0}', Icons.library_books, Colors.green, () => context.go('/admin/review-queue')),
              _kpi('AI hôm nay', '${o['aiUsedToday'] ?? 0} / ${o['aiDailyLimit'] ?? 0}', Icons.auto_awesome, Colors.purple, () => context.go('/admin/ai-quota')),
            ],
          ),
        ],
      ),
    );
  }

  Widget _kpi(String title, String val, IconData icon, Color color, VoidCallback onTap) => SizedBox(
        width: 220,
        child: Card(
          child: InkWell(
            borderRadius: BorderRadius.circular(14),
            onTap: onTap,
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(icon, color: color, size: 28),
                  const SizedBox(height: 10),
                  Text(val, style: const TextStyle(fontSize: 22, fontWeight: FontWeight.bold)),
                  Text(title, style: TextStyle(color: Colors.grey.shade700)),
                ],
              ),
            ),
          ),
        ),
      );
}
