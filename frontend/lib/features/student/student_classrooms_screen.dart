import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class StudentClassroomsScreen extends ConsumerStatefulWidget {
  const StudentClassroomsScreen({super.key});

  @override
  ConsumerState<StudentClassroomsScreen> createState() => _StudentClassroomsScreenState();
}

class _StudentClassroomsScreenState extends ConsumerState<StudentClassroomsScreen> {
  final _codeCtrl = TextEditingController();
  List<dynamic> _classrooms = [];
  final Map<int, List<dynamic>> _assignmentsByClass = {};
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _codeCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final list = await ref.read(dioClientProvider).get('/classrooms/enrolled') as List;
      _classrooms = list;
      _assignmentsByClass.clear();
      for (final raw in list) {
        final cid = ((raw as Map<String, dynamic>)['id'] as num).toInt();
        final assigns = await ref.read(dioClientProvider).get('/classrooms/$cid/assignments') as List;
        _assignmentsByClass[cid] = assigns;
      }
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi tải lớp: $e')));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _joinClass() async {
    final code = _codeCtrl.text.trim();
    if (code.isEmpty) return;
    try {
      await ref.read(dioClientProvider).post('/classrooms/join', body: {'joinCode': code});
      _codeCtrl.clear();
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Tham gia lớp học thành công!')));
      await _load();
    } catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
    }
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _codeCtrl,
                    textCapitalization: TextCapitalization.characters,
                    decoration: const InputDecoration(
                      labelText: 'Nhập mã tham gia lớp học (vd: TOAN6A, TOAN1A)',
                      prefixIcon: Icon(Icons.group_add),
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                FilledButton(onPressed: _joinClass, child: const Text('Tham gia')),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        if (_loading)
          const Center(child: Padding(padding: EdgeInsets.all(24), child: CircularProgressIndicator()))
        else if (_classrooms.isEmpty)
          const Card(child: Padding(padding: EdgeInsets.all(24), child: Center(child: Text('Bạn chưa tham gia lớp học nào.'))))
        else
          ..._classrooms.map((raw) {
            final c = raw as Map<String, dynamic>;
            final cid = (c['id'] as num).toInt();
            final assigns = _assignmentsByClass[cid] ?? [];
            return Card(
              margin: const EdgeInsets.only(bottom: 14),
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Expanded(
                          child: Text(c['name']?.toString() ?? '', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                        ),
                        Chip(label: Text('GV: ${c['teacherName']}')),
                      ],
                    ),
                    const Divider(height: 20),
                    if (assigns.isEmpty)
                      const Text('Chưa có bài tập nào được giao.')
                    else
                      ...assigns.map((ar) {
                        final a = ar as Map<String, dynamic>;
                        final isClosed = a['examMode'] == 'CLOSED';
                        return ListTile(
                          contentPadding: EdgeInsets.zero,
                          leading: Icon(
                            isClosed ? Icons.timer : Icons.menu_book,
                            color: isClosed ? Colors.deepOrange : Colors.green,
                          ),
                          title: Text(a['title']?.toString() ?? '', style: const TextStyle(fontWeight: FontWeight.w600)),
                          subtitle: Text(
                            isClosed
                                ? 'Chế độ Đóng • ${a['durationMinutes']} phút • Giám sát cơ bản'
                                : 'Chế độ Mở • Tự do tra cứu',
                          ),
                          trailing: FilledButton(
                            onPressed: () => context.go('/student/exam-room?assignmentId=${a['id']}&mode=${a['examMode']}'),
                            child: const Text('Làm bài'),
                          ),
                        );
                      }),
                  ],
                ),
              ),
            );
          }),
      ],
    );
  }
}
