import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class ProfileScreen extends ConsumerStatefulWidget {
  const ProfileScreen({super.key});

  @override
  ConsumerState<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends ConsumerState<ProfileScreen> {
  final _nameCtrl = TextEditingController();
  final _oldPassCtrl = TextEditingController();
  final _newPassCtrl = TextEditingController();
  int? _gradeId;
  bool _saving = false;
  bool _changingPass = false;

  @override
  void initState() {
    super.initState();
    final user = ref.read(authProvider).user;
    _nameCtrl.text = user?.fullName ?? '';
    _gradeId = user?.defaultGradeId;
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _oldPassCtrl.dispose();
    _newPassCtrl.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    setState(() => _saving = true);
    try {
      await ref.read(dioClientProvider).patch('/me', body: {
        'fullName': _nameCtrl.text.trim(),
        if (_gradeId != null) 'defaultGradeId': _gradeId,
      });
      await ref.read(authProvider.notifier).refreshProfile();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã cập nhật hồ sơ!')));
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _changePassword() async {
    if (_oldPassCtrl.text.isEmpty || _newPassCtrl.text.length < 6) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Vui lòng nhập mật khẩu cũ và mật khẩu mới tối thiểu 6 ký tự.')),
      );
      return;
    }
    setState(() => _changingPass = true);
    try {
      await ref.read(dioClientProvider).post('/auth/change-password', body: {
        'currentPassword': _oldPassCtrl.text,
        'newPassword': _newPassCtrl.text,
      });
      _oldPassCtrl.clear();
      _newPassCtrl.clear();
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đổi mật khẩu thành công! Vui lòng đăng nhập lại.')),
        );
        await ref.read(authProvider.notifier).logout();
        if (mounted) context.go('/login');
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi đổi mật khẩu: $e')));
      }
    } finally {
      if (mounted) setState(() => _changingPass = false);
    }
  }

  Future<void> _logout() async {
    try {
      await ref.read(dioClientProvider).post('/auth/logout', body: {});
    } catch (_) {}
    await ref.read(authProvider.notifier).logout();
    if (mounted) context.go('/login');
  }

  @override
  Widget build(BuildContext context) {
    final user = ref.watch(authProvider).user;
    if (user == null) return const SizedBox.shrink();

    return Scaffold(
      appBar: AppBar(
        title: const Text('Hồ sơ cá nhân'),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () => context.go(user.isAdmin
              ? '/admin/dashboard'
              : user.isTeacher
                  ? '/teacher/classrooms'
                  : '/student/bank'),
        ),
      ),
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(20),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 520),
            child: Column(
              children: [
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        ListTile(
                          contentPadding: EdgeInsets.zero,
                          leading: CircleAvatar(radius: 26, child: Text(user.role[0])),
                          title: Text(user.username, style: const TextStyle(fontWeight: FontWeight.bold)),
                          subtitle: Text('${user.email} • Vai trò: ${user.role}'),
                        ),
                        const Divider(height: 24),
                        TextField(controller: _nameCtrl, decoration: const InputDecoration(labelText: 'Họ và tên')),
                        if (user.isStudent) ...[
                          const SizedBox(height: 14),
                          DropdownButtonFormField<int>(
                            initialValue: _gradeId ?? 6,
                            decoration: const InputDecoration(labelText: 'Khối lớp mặc định'),
                            items: const [
                              DropdownMenuItem(value: 1, child: Text('Lớp 1 — Giao diện trực quan chữ to')),
                              DropdownMenuItem(value: 6, child: Text('Lớp 6 — Giao diện THCS')),
                            ],
                            onChanged: (v) => setState(() => _gradeId = v),
                          ),
                        ],
                        const SizedBox(height: 18),
                        FilledButton(onPressed: _saving ? null : _save, child: const Text('Lưu thay đổi')),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 14),
                Card(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Text('Đổi mật khẩu', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                        const SizedBox(height: 12),
                        TextField(controller: _oldPassCtrl, obscureText: true, decoration: const InputDecoration(labelText: 'Mật khẩu hiện tại')),
                        const SizedBox(height: 10),
                        TextField(controller: _newPassCtrl, obscureText: true, decoration: const InputDecoration(labelText: 'Mật khẩu mới (tối thiểu 6 ký tự)')),
                        const SizedBox(height: 14),
                        FilledButton.tonal(onPressed: _changingPass ? null : _changePassword, child: const Text('Cập nhật mật khẩu')),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                OutlinedButton.icon(
                  icon: const Icon(Icons.logout),
                  label: const Text('Đăng xuất khỏi thiết bị'),
                  onPressed: _logout,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
