import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../core/providers/app_providers.dart';

class AdminUsersScreen extends ConsumerStatefulWidget {
  const AdminUsersScreen({super.key});

  @override
  ConsumerState<AdminUsersScreen> createState() => _AdminUsersScreenState();
}

class _AdminUsersScreenState extends ConsumerState<AdminUsersScreen> {
  List<dynamic> _users = [];
  String? _roleFilter;
  String? _statusFilter;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final q = <String, dynamic>{
        if (_roleFilter != null) 'role': _roleFilter,
        if (_statusFilter != null) 'status': _statusFilter,
      };
      _users = await ref.read(dioClientProvider).get('/admin/users', query: q) as List;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _setStatus(int userId, String status) async {
    await ref.read(dioClientProvider).patch('/admin/users/$userId/status', body: {'status': status});
    await _load();
  }

  Future<void> _createUserDialog() async {
    final uCtrl = TextEditingController();
    final eCtrl = TextEditingController();
    final nCtrl = TextEditingController();
    final pCtrl = TextEditingController();
    String role = 'TEACHER';

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('Tạo tài khoản mới'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: nCtrl, decoration: const InputDecoration(labelText: 'Họ và tên')),
                const SizedBox(height: 8),
                TextField(controller: uCtrl, decoration: const InputDecoration(labelText: 'Tên đăng nhập')),
                const SizedBox(height: 8),
                TextField(controller: eCtrl, decoration: const InputDecoration(labelText: 'Email')),
                const SizedBox(height: 8),
                TextField(controller: pCtrl, obscureText: true, decoration: const InputDecoration(labelText: 'Mật khẩu')),
                const SizedBox(height: 8),
                DropdownButtonFormField<String>(
                  initialValue: role,
                  decoration: const InputDecoration(labelText: 'Vai trò'),
                  items: const [
                    DropdownMenuItem(value: 'STUDENT', child: Text('Học sinh')),
                    DropdownMenuItem(value: 'TEACHER', child: Text('Giáo viên')),
                    DropdownMenuItem(value: 'ADMIN', child: Text('Admin')),
                  ],
                  onChanged: (v) => setS(() => role = v ?? 'TEACHER'),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Tạo tài khoản')),
          ],
        ),
      ),
    );
    if (ok == true) {
      try {
        await ref.read(dioClientProvider).post('/admin/users', body: {
          'username': uCtrl.text.trim(),
          'email': eCtrl.text.trim(),
          'fullName': nCtrl.text.trim(),
          'password': pCtrl.text,
          'role': role,
        });
        await _load();
        if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã tạo tài khoản thành công!')));
      } catch (e) {
        if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        icon: const Icon(Icons.person_add),
        label: const Text('Tạo tài khoản'),
        onPressed: _createUserDialog,
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
            child: Wrap(
              spacing: 8,
              runSpacing: 6,
              children: [
                ChoiceChip(
                  label: const Text('Tất cả'),
                  selected: _roleFilter == null && _statusFilter == null,
                  onSelected: (_) {
                    _roleFilter = null;
                    _statusFilter = null;
                    _load();
                  },
                ),
                ChoiceChip(
                  label: const Text('GV chờ duyệt'),
                  selected: _statusFilter == 'PENDING_APPROVAL',
                  onSelected: (_) {
                    _roleFilter = 'TEACHER';
                    _statusFilter = 'PENDING_APPROVAL';
                    _load();
                  },
                ),
                ChoiceChip(
                  label: const Text('Giáo viên'),
                  selected: _roleFilter == 'TEACHER' && _statusFilter == null,
                  onSelected: (_) {
                    _roleFilter = 'TEACHER';
                    _statusFilter = null;
                    _load();
                  },
                ),
                ChoiceChip(
                  label: const Text('Học sinh'),
                  selected: _roleFilter == 'STUDENT',
                  onSelected: (_) {
                    _roleFilter = 'STUDENT';
                    _statusFilter = null;
                    _load();
                  },
                ),
                ChoiceChip(
                  label: const Text('Đã khóa'),
                  selected: _statusFilter == 'LOCKED',
                  onSelected: (_) {
                    _roleFilter = null;
                    _statusFilter = 'LOCKED';
                    _load();
                  },
                ),
              ],
            ),
          ),
          Expanded(
            child: _loading
                ? const Center(child: CircularProgressIndicator())
                : ListView.builder(
                    padding: const EdgeInsets.all(16),
                    itemCount: _users.length,
                    itemBuilder: (_, i) {
                      final u = _users[i] as Map<String, dynamic>;
                      final id = (u['id'] as num).toInt();
                      final status = u['status'].toString();
                      return Card(
                        margin: const EdgeInsets.only(bottom: 10),
                        child: ListTile(
                          leading: CircleAvatar(child: Text(u['role'].toString()[0])),
                          title: Text('${u['fullName']} (@${u['username']})'),
                          subtitle: Text('${u['email']} • ${u['role']} • $status'),
                          trailing: Wrap(
                            spacing: 6,
                            children: [
                              if (status == 'PENDING_APPROVAL') ...[
                                FilledButton(onPressed: () => _setStatus(id, 'ACTIVE'), child: const Text('Duyệt')),
                                OutlinedButton(onPressed: () => _setStatus(id, 'REJECTED'), child: const Text('Từ chối')),
                              ] else if (status == 'ACTIVE' && u['role'] != 'ADMIN')
                                OutlinedButton(onPressed: () => _setStatus(id, 'LOCKED'), child: const Text('Khóa'))
                              else if (status == 'LOCKED')
                                FilledButton(onPressed: () => _setStatus(id, 'ACTIVE'), child: const Text('Mở khóa')),
                            ],
                          ),
                        ),
                      );
                    },
                  ),
          ),
        ],
      ),
    );
  }
}
