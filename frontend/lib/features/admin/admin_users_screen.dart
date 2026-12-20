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
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      _users = await ref.read(dioClientProvider).get('/admin/users') as List;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _setStatus(int userId, String status) async {
    await ref.read(dioClientProvider).patch('/admin/users/$userId/status', body: {'status': status});
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    return ListView.builder(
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
    );
  }
}
