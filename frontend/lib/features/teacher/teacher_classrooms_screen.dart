import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/providers/app_providers.dart';

class TeacherClassroomsScreen extends ConsumerStatefulWidget {
  const TeacherClassroomsScreen({super.key});

  @override
  ConsumerState<TeacherClassroomsScreen> createState() => _TeacherClassroomsScreenState();
}

class _TeacherClassroomsScreenState extends ConsumerState<TeacherClassroomsScreen> {
  List<dynamic> _classrooms = [];
  final Map<int, List<dynamic>> _assignmentsByClass = {};
  List<dynamic> _myExams = [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final cls = await ref.read(dioClientProvider).get('/classrooms/teaching') as List;
      final exams = await ref.read(dioClientProvider).get('/exams/mine') as List;
      _assignmentsByClass.clear();
      for (final c in cls) {
        final cid = ((c as Map)['id'] as num).toInt();
        _assignmentsByClass[cid] = await ref.read(dioClientProvider).get('/classrooms/$cid/assignments') as List;
      }
      setState(() {
        _classrooms = cls;
        _myExams = exams;
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _createClassroomDialog() async {
    final nameCtrl = TextEditingController();
    int gsId = 6;
    final grades = await ref.read(activeGradesProvider.future);
    final options = <DropdownMenuItem<int>>[];
    for (final g in grades) {
      for (final s in g.subjects) {
        options.add(DropdownMenuItem(value: s.gradeSubjectId, child: Text('${g.name} — ${s.subjectName}')));
      }
    }
    if (options.isNotEmpty) gsId = options.first.value!;
    if (!mounted) return;

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('Tạo lớp học mới'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Tên lớp (vd: Toán 6B1)')),
              const SizedBox(height: 12),
              DropdownButtonFormField<int>(
                initialValue: gsId,
                decoration: const InputDecoration(labelText: 'Khối & Môn'),
                items: options,
                onChanged: (v) => setS(() => gsId = v ?? gsId),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Tạo lớp')),
          ],
        ),
      ),
    );
    if (ok == true && nameCtrl.text.trim().isNotEmpty) {
      await ref.read(dioClientProvider).post('/classrooms', body: {
        'gradeSubjectId': gsId,
        'name': nameCtrl.text.trim(),
      });
      await _load();
    }
  }

  Future<void> _rotateCode(int classroomId) async {
    await ref.read(dioClientProvider).post('/classrooms/$classroomId/rotate-code', body: {});
    await _load();
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã làm mới mã tham gia lớp!')));
  }

  Future<void> _manageMembersDialog(Map<String, dynamic> classroom) async {
    final cid = (classroom['id'] as num).toInt();
    final addCtrl = TextEditingController();
    List<dynamic> members = await ref.read(dioClientProvider).get('/classrooms/$cid/members') as List;
    if (!mounted) return;

    await showDialog<void>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: Text('Thành viên lớp ${classroom['name']}'),
          content: SizedBox(
            width: 440,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: addCtrl,
                        decoration: const InputDecoration(labelText: 'Username / Email học sinh'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    FilledButton(
                      onPressed: () async {
                        if (addCtrl.text.trim().isEmpty) return;
                        try {
                          await ref.read(dioClientProvider).post('/classrooms/$cid/members', body: {
                            'usernameOrEmail': addCtrl.text.trim(),
                          });
                          addCtrl.clear();
                          final updated = await ref.read(dioClientProvider).get('/classrooms/$cid/members') as List;
                          setS(() => members = updated);
                        } catch (e) {
                          if (context.mounted) {
                            ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
                          }
                        }
                      },
                      child: const Text('Thêm'),
                    ),
                  ],
                ),
                const Divider(height: 20),
                if (members.isEmpty)
                  const Padding(padding: EdgeInsets.all(12), child: Text('Lớp chưa có học sinh nào.'))
                else
                  ConstrainedBox(
                    constraints: const BoxConstraints(maxHeight: 260),
                    child: ListView.builder(
                      shrinkWrap: true,
                      itemCount: members.length,
                      itemBuilder: (_, i) {
                        final m = members[i] as Map<String, dynamic>;
                        return ListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          leading: const Icon(Icons.person_outline),
                          title: Text('${m['fullName']} (@${m['username']})'),
                          subtitle: Text(m['email']?.toString() ?? ''),
                          trailing: IconButton(
                            tooltip: 'Xóa khỏi lớp',
                            icon: const Icon(Icons.remove_circle_outline, color: Colors.red),
                            onPressed: () async {
                              await ref.read(dioClientProvider).delete('/classrooms/$cid/members/${m['studentId']}');
                              final updated = await ref.read(dioClientProvider).get('/classrooms/$cid/members') as List;
                              setS(() => members = updated);
                            },
                          ),
                        );
                      },
                    ),
                  ),
              ],
            ),
          ),
          actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Đóng'))],
        ),
      ),
    );
    await _load();
  }

  Future<void> _assignExamDialog(Map<String, dynamic> classroom) async {
    if (_myExams.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Bạn chưa có đề thi nào. Hãy tạo đề ở tab Soạn đề trước.')),
      );
      return;
    }
    int examId = ((_myExams.first as Map<String, dynamic>)['id'] as num).toInt();
    String mode = 'CLOSED';
    String releasePolicy = 'IMMEDIATE';
    final titleCtrl = TextEditingController(text: 'Kiểm tra lớp ${classroom['name']}');
    final durationCtrl = TextEditingController(text: '15');

    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: Text('Giao đề cho ${classroom['name']}'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Tiêu đề bài giao')),
                const SizedBox(height: 10),
                DropdownButtonFormField<int>(
                  initialValue: examId,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Chọn đề thi'),
                  items: _myExams.map((er) {
                    final e = er as Map<String, dynamic>;
                    return DropdownMenuItem<int>(
                      value: (e['id'] as num).toInt(),
                      child: Text('[${e['bankType'] == 'CLASS_BANK' ? 'Lớp' : 'Chung'}] ${e['title']}', overflow: TextOverflow.ellipsis),
                    );
                  }).toList(),
                  onChanged: (v) => setS(() => examId = v ?? examId),
                ),
                const SizedBox(height: 10),
                SegmentedButton<String>(
                  segments: const [
                    ButtonSegment(value: 'OPEN', label: Text('Mở (Tự do)')),
                    ButtonSegment(value: 'CLOSED', label: Text('Đóng (Giám sát)')),
                  ],
                  selected: {mode},
                  onSelectionChanged: (s) => setS(() => mode = s.first),
                ),
                if (mode == 'CLOSED') ...[
                  const SizedBox(height: 10),
                  TextField(
                    controller: durationCtrl,
                    keyboardType: TextInputType.number,
                    decoration: const InputDecoration(labelText: 'Thời gian làm bài (phút — bắt buộc)'),
                  ),
                ],
                const SizedBox(height: 10),
                DropdownButtonFormField<String>(
                  initialValue: releasePolicy,
                  decoration: const InputDecoration(labelText: 'Công bố đáp án/lời giải'),
                  items: const [
                    DropdownMenuItem(value: 'IMMEDIATE', child: Text('Ngay sau khi nộp bài')),
                    DropdownMenuItem(value: 'AFTER_DUE_DATE', child: Text('Sau khi hết hạn nộp toàn lớp')),
                  ],
                  onChanged: (v) => setS(() => releasePolicy = v ?? 'IMMEDIATE'),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Hủy')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Giao bài ngay')),
          ],
        ),
      ),
    );
    if (ok == true) {
      try {
        await ref.read(dioClientProvider).post('/classrooms/${classroom['id']}/assignments', body: {
          'examId': examId,
          'title': titleCtrl.text.trim(),
          'examMode': mode,
          if (mode == 'CLOSED') 'durationMinutes': int.tryParse(durationCtrl.text.trim()) ?? 15,
          'maxAttempts': mode == 'CLOSED' ? 1 : 0,
          'solutionReleasePolicy': releasePolicy,
        });
        if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã giao bài cho lớp!')));
        await _load();
      } catch (e) {
        if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi: $e')));
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        icon: const Icon(Icons.add),
        label: const Text('Tạo lớp học'),
        onPressed: _createClassroomDialog,
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                if (_classrooms.isEmpty)
                  const Card(child: Padding(padding: EdgeInsets.all(24), child: Text('Chưa có lớp học nào. Nhấn "Tạo lớp học" để bắt đầu.')))
                else
                  ..._classrooms.map((raw) {
                    final c = raw as Map<String, dynamic>;
                    final cid = (c['id'] as num).toInt();
                    return Card(
                      margin: const EdgeInsets.only(bottom: 12),
                      child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Expanded(
                                  child: Text(c['name']?.toString() ?? '', style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
                                ),
                                ActionChip(
                                  avatar: const Icon(Icons.copy, size: 16),
                                  label: Text('Mã lớp: ${c['joinCode']}'),
                                  onPressed: () {
                                    Clipboard.setData(ClipboardData(text: c['joinCode'].toString()));
                                    ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã sao chép mã lớp!')));
                                  },
                                ),
                                IconButton(
                                  tooltip: 'Đổi mã tham gia lớp',
                                  icon: const Icon(Icons.refresh, size: 18),
                                  onPressed: () => _rotateCode(cid),
                                ),
                              ],
                            ),
                            const SizedBox(height: 6),
                            Text('Năm học: ${c['schoolYear']} • Sĩ số: ${c['memberCount']} học sinh'),
                            const SizedBox(height: 12),
                            Wrap(
                              spacing: 8,
                              runSpacing: 8,
                              children: [
                                FilledButton.icon(
                                  icon: const Icon(Icons.assignment_add),
                                  label: const Text('Giao đề'),
                                  onPressed: () => _assignExamDialog(c),
                                ),
                                OutlinedButton.icon(
                                  icon: const Icon(Icons.people_outline),
                                  label: const Text('Thành viên'),
                                  onPressed: () => _manageMembersDialog(c),
                                ),
                                OutlinedButton.icon(
                                  icon: const Icon(Icons.analytics_outlined),
                                  label: const Text('Thống kê'),
                                  onPressed: () => context.go('/teacher/analytics?classroomId=$cid'),
                                ),
                                OutlinedButton.icon(
                                  icon: Icon(c['status'] == 'ACTIVE' ? Icons.archive_outlined : Icons.unarchive_outlined),
                                  label: Text(c['status'] == 'ACTIVE' ? 'Lưu trữ lớp' : 'Mở lại lớp'),
                                  onPressed: () async {
                                    await ref.read(dioClientProvider).patch('/classrooms/$cid', body: {
                                      'status': c['status'] == 'ACTIVE' ? 'ARCHIVED' : 'ACTIVE',
                                    });
                                    await _load();
                                  },
                                ),
                              ],
                            ),
                            if ((_assignmentsByClass[cid] ?? []).isNotEmpty) ...[
                              const Divider(height: 18),
                              ...(_assignmentsByClass[cid] ?? []).map((ar) {
                                final a = ar as Map<String, dynamic>;
                                return ListTile(
                                  dense: true,
                                  contentPadding: EdgeInsets.zero,
                                  leading: Icon(a['examMode'] == 'CLOSED' ? Icons.timer : Icons.menu_book, size: 18),
                                  title: Text(a['title'].toString()),
                                  subtitle: Text('${a['examMode']} • ${a['durationMinutes'] ?? 'Không giới hạn'} phút'),
                                  trailing: IconButton(
                                    tooltip: 'Xóa bài giao (chỉ khi chưa có bài nộp)',
                                    icon: const Icon(Icons.delete_outline, color: Colors.red, size: 18),
                                    onPressed: () async {
                                      try {
                                        await ref.read(dioClientProvider).delete('/classrooms/$cid/assignments/${a['id']}');
                                        await _load();
                                      } catch (e) {
                                        if (context.mounted) {
                                          ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$e')));
                                        }
                                      }
                                    },
                                  ),
                                );
                              }),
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
