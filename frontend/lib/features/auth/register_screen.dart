import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class RegisterScreen extends ConsumerStatefulWidget {
  const RegisterScreen({super.key});

  @override
  ConsumerState<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends ConsumerState<RegisterScreen> {
  final _usernameCtrl = TextEditingController();
  final _emailCtrl = TextEditingController();
  final _fullNameCtrl = TextEditingController();
  final _passCtrl = TextEditingController();
  String _role = 'STUDENT';
  int _gradeId = 6; // Default Grade 6 (or 1)

  @override
  void dispose() {
    _usernameCtrl.dispose();
    _emailCtrl.dispose();
    _fullNameCtrl.dispose();
    _passCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final created = await ref.read(authProvider.notifier).register(
          username: _usernameCtrl.text.trim(),
          email: _emailCtrl.text.trim(),
          password: _passCtrl.text,
          fullName: _fullNameCtrl.text.trim(),
          role: _role,
          defaultGradeId: _role == 'STUDENT' ? _gradeId : null,
        );
    if (created != null && mounted) {
      final msg = created.status == 'PENDING_APPROVAL'
          ? 'Đăng ký Giáo viên thành công! Vui lòng chờ Admin phê duyệt trước khi đăng nhập.'
          : 'Đăng ký Học sinh thành công! Bạn có thể đăng nhập ngay.';
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
      context.go('/login');
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = ref.watch(authProvider);
    return Scaffold(
      appBar: AppBar(title: const Text('Đăng ký tài khoản')),
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 460),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    SegmentedButton<String>(
                      segments: const [
                        ButtonSegment(value: 'STUDENT', icon: Icon(Icons.face), label: Text('Học sinh')),
                        ButtonSegment(value: 'TEACHER', icon: Icon(Icons.menu_book), label: Text('Giáo viên')),
                      ],
                      selected: {_role},
                      onSelectionChanged: (s) => setState(() => _role = s.first),
                    ),
                    if (_role == 'TEACHER')
                      Padding(
                        padding: const EdgeInsets.only(top: 8),
                        child: Text(
                          'Lưu ý: Tài khoản Giáo viên cần Admin phê duyệt trước khi sử dụng (FR-AUTH-01).',
                          style: TextStyle(fontSize: 12, color: Colors.orange.shade800),
                        ),
                      ),
                    const SizedBox(height: 16),
                    TextField(controller: _fullNameCtrl, decoration: const InputDecoration(labelText: 'Họ và tên')),
                    const SizedBox(height: 12),
                    TextField(controller: _usernameCtrl, decoration: const InputDecoration(labelText: 'Tên đăng nhập')),
                    const SizedBox(height: 12),
                    TextField(controller: _emailCtrl, decoration: const InputDecoration(labelText: 'Email')),
                    const SizedBox(height: 12),
                    TextField(
                      controller: _passCtrl,
                      obscureText: true,
                      decoration: const InputDecoration(labelText: 'Mật khẩu (tối thiểu 6 ký tự)'),
                    ),
                    if (_role == 'STUDENT') ...[
                      const SizedBox(height: 12),
                      DropdownButtonFormField<int>(
                        initialValue: _gradeId,
                        decoration: const InputDecoration(labelText: 'Khối lớp mặc định'),
                        items: const [
                          DropdownMenuItem(value: 1, child: Text('Lớp 1 — Toán (Giao diện trực quan)')),
                          DropdownMenuItem(value: 6, child: Text('Lớp 6 — Toán (THCS chuẩn mới)')),
                        ],
                        onChanged: (v) => setState(() => _gradeId = v ?? 6),
                      ),
                    ],
                    if (auth.error != null) ...[
                      const SizedBox(height: 12),
                      Text(auth.error!, style: TextStyle(color: Colors.red.shade700)),
                    ],
                    const SizedBox(height: 20),
                    FilledButton(
                      onPressed: auth.loading ? null : _submit,
                      style: FilledButton.styleFrom(minimumSize: const Size.fromHeight(48)),
                      child: auth.loading ? const CircularProgressIndicator(color: Colors.white) : const Text('Tạo tài khoản'),
                    ),
                    TextButton(
                      onPressed: () => context.go('/login'),
                      child: const Text('Quay lại đăng nhập'),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
