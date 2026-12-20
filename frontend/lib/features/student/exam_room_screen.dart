import 'dart:async';
import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../../core/proctor/exam_proctor_service.dart';
import '../../core/providers/app_providers.dart';
import '../../core/widgets/math/essay_answer_input.dart';
import '../../core/widgets/math/math_text_renderer.dart';

class ExamRoomScreen extends ConsumerStatefulWidget {
  final int? examId;
  final int? assignmentId;
  final int? attemptId;
  final String preferredMode;

  const ExamRoomScreen({
    super.key,
    this.examId,
    this.assignmentId,
    this.attemptId,
    this.preferredMode = 'OPEN',
  });

  @override
  ConsumerState<ExamRoomScreen> createState() => _ExamRoomScreenState();
}

class _ExamRoomScreenState extends ConsumerState<ExamRoomScreen> {
  final ExamProctorService _proctor = ExamProctorService();
  Map<String, dynamic>? _session;
  List<Map<String, dynamic>> _questions = [];
  final Map<int, Map<String, dynamic>> _answers = {};
  final Set<int> _flaggedQuestions = {};
  final Map<int, String?> _matchingSelectedLeft = {};
  int _currentIndex = 0;
  int _violationCount = 0;
  Duration? _remaining;
  Timer? _timer;
  bool _loading = true;
  bool _submitting = false;
  bool _offlineWarning = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    Future.microtask(_start);
  }

  @override
  void dispose() {
    _timer?.cancel();
    _proctor.stop();
    super.dispose();
  }

  Future<void> _start() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final Map<String, dynamic> data;
      if (widget.attemptId != null) {
        data = await ref.read(dioClientProvider).get('/attempts/${widget.attemptId}/session') as Map<String, dynamic>;
      } else {
        final body = <String, dynamic>{
          if (widget.assignmentId != null) 'assignmentId': widget.assignmentId,
          if (widget.examId != null) 'examId': widget.examId,
          'preferredMode': widget.preferredMode,
        };
        data = await ref.read(dioClientProvider).post('/attempts/start', body: body) as Map<String, dynamic>;
      }
      _session = data;
      _questions = ((data['questions'] as List?) ?? []).cast<Map<String, dynamic>>();
      _violationCount = (data['violationCount'] as num?)?.toInt() ?? 0;

      // Restore server-saved answers & fallback to local DraftCache for offline resilience
      final attemptId = (data['attemptId'] as num).toInt();
      final cache = ref.read(draftCacheProvider);
      for (final q in _questions) {
        final qId = (q['questionId'] as num).toInt();
        final serverAns = q['studentAnswerPayload'];
        if (serverAns is Map && serverAns.isNotEmpty) {
          _answers[qId] = Map<String, dynamic>.from(serverAns);
        } else {
          final cached = await cache.readAnswer(attemptId, qId);
          if (cached != null && cached.isNotEmpty) {
            _answers[qId] = cached;
          }
        }
      }

      final mode = data['examMode']?.toString() ?? 'OPEN';
      if (mode == 'CLOSED' && data['serverDeadlineAt'] != null) {
        final deadline = DateTime.parse(data['serverDeadlineAt'] as String).toUtc();
        _startCountdown(deadline);
      }

      // Activate proctoring strictly in CLOSED mode; disabled in OPEN mode (AGENTS.md §3.5)
      _proctor.startForMode(
        examMode: mode,
        onViolation: (eventType, platform) async {
          final attemptId = (data['attemptId'] as num).toInt();
          try {
            final res = await ref.read(dioClientProvider).post('/attempts/$attemptId/proctor-events', body: {
              'eventType': eventType,
              'clientPlatform': platform,
            }) as Map<String, dynamic>;
            if (mounted) {
              setState(() => _violationCount = (res['violationCount'] as num?)?.toInt() ?? _violationCount + 1);
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(
                  backgroundColor: Colors.deepOrange,
                  content: Text('Cảnh báo giám sát: Phát hiện rời màn hình ($eventType). Số lần: $_violationCount'),
                ),
              );
            }
          } catch (_) {}
        },
      );
    } catch (e) {
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  void _startCountdown(DateTime serverDeadlineUtc) {
    _timer?.cancel();
    void tick() {
      final diff = serverDeadlineUtc.difference(DateTime.now().toUtc());
      if (diff.isNegative || diff.inSeconds <= 0) {
        _timer?.cancel();
        if (mounted && !_submitting) {
          setState(() => _remaining = Duration.zero);
          _submit(auto: true);
        }
      } else if (mounted) {
        setState(() => _remaining = diff);
      }
    }
    tick();
    _timer = Timer.periodic(const Duration(seconds: 1), (_) => tick());
  }

  Future<void> _saveAnswer(int questionId, Map<String, dynamic> payload) async {
    _answers[questionId] = payload;
    setState(() {});
    final attemptId = (_session!['attemptId'] as num).toInt();
    // Always cache locally for offline resilience (FR-ATT-04, SRS §5)
    await ref.read(draftCacheProvider).saveAnswer(attemptId, questionId, payload);
    try {
      await ref.read(dioClientProvider).put('/attempts/$attemptId/answers/$questionId', body: {
        'studentAnswerPayload': payload,
      });
      if (_offlineWarning && mounted) setState(() => _offlineWarning = false);
    } catch (_) {
      if (mounted) setState(() => _offlineWarning = true);
    }
  }

  Future<void> _syncAllDrafts() async {
    if (_session == null) return;
    final attemptId = (_session!['attemptId'] as num).toInt();
    var okAll = true;
    for (final entry in _answers.entries) {
      try {
        await ref.read(dioClientProvider).put('/attempts/$attemptId/answers/${entry.key}', body: {
          'studentAnswerPayload': entry.value,
        });
      } catch (_) {
        okAll = false;
      }
    }
    if (mounted) {
      setState(() => _offlineWarning = !okAll);
      if (okAll) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Đã đồng bộ toàn bộ đáp án lên máy chủ!')),
        );
      }
    }
  }

  Future<String> _uploadImage(Uint8List bytes, String contentType) {
    return ref.read(dioClientProvider).uploadImageBytes(
          bytes: bytes,
          contentType: contentType,
          folder: 'attempts/${_session!['attemptId']}',
        );
  }

  Future<void> _submit({bool auto = false}) async {
    if (_submitting || _session == null) return;
    if (!auto) {
      final confirm = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('Nộp bài thi?'),
          content: Text('Bạn đã trả lời ${_answers.length}/${_questions.length} câu. Xác nhận nộp bài ngay?'),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Làm tiếp')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Nộp bài')),
          ],
        ),
      );
      if (confirm != true) return;
    }

    setState(() => _submitting = true);
    _timer?.cancel();
    _proctor.stop();
    final attemptId = (_session!['attemptId'] as num).toInt();
    try {
      await ref.read(dioClientProvider).post('/attempts/$attemptId/submit', body: {});
      await ref.read(draftCacheProvider).clearAttempt(attemptId);
      if (mounted) context.go('/student/attempts/$attemptId/result');
    } catch (e) {
      if (mounted) {
        setState(() => _submitting = false);
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Lỗi nộp bài: $e')));
      }
    }
  }

  String _formatDuration(Duration d) {
    final m = d.inMinutes.remainder(60).toString().padLeft(2, '0');
    final s = d.inSeconds.remainder(60).toString().padLeft(2, '0');
    final h = d.inHours;
    return h > 0 ? '$h:$m:$s' : '$m:$s';
  }

  @override
  Widget build(BuildContext context) {
    final user = ref.watch(authProvider).user;
    final isGrade1 = user?.isGrade1 == true;

    if (_loading) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    if (_error != null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Phòng làm bài')),
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(_error!, style: const TextStyle(color: Colors.red)),
                const SizedBox(height: 12),
                FilledButton(onPressed: () => context.go('/student/bank'), child: const Text('Quay lại')),
              ],
            ),
          ),
        ),
      );
    }

    final mode = _session!['examMode']?.toString() ?? 'OPEN';
    final isClosed = mode == 'CLOSED';
    final q = _questions.isNotEmpty ? _questions[_currentIndex] : null;

    return Scaffold(
      appBar: AppBar(
        title: Text(_session!['examTitle']?.toString() ?? 'Làm bài', maxLines: 1, overflow: TextOverflow.ellipsis),
        leading: IconButton(
          icon: const Icon(Icons.close),
          onPressed: () => context.go('/student/bank'),
        ),
        actions: [
          if (isClosed && _remaining != null)
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 8),
              child: Center(
                child: Chip(
                  avatar: const Icon(Icons.timer, size: 16, color: Colors.white),
                  backgroundColor: _remaining!.inMinutes < 2 ? Colors.red : Colors.deepOrange,
                  label: Text(
                    _formatDuration(_remaining!),
                    style: const TextStyle(color: Colors.white, fontWeight: FontWeight.bold),
                  ),
                ),
              ),
            )
          else
            const Padding(
              padding: EdgeInsets.symmetric(horizontal: 8),
              child: Center(child: Chip(label: Text('Chế độ Mở'))),
            ),
          Padding(
            padding: const EdgeInsets.only(right: 12),
            child: FilledButton(
              onPressed: _submitting ? null : () => _submit(),
              child: _submitting ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(color: Colors.white, strokeWidth: 2)) : const Text('Nộp bài'),
            ),
          ),
        ],
      ),
      body: Column(
        children: [
          if (isClosed)
            Container(
              width: double.infinity,
              color: _violationCount > 0 ? Colors.red.shade50 : Colors.orange.shade50,
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
              child: Text(
                _violationCount > 0
                    ? 'Chế độ Đóng • Đang giám sát cơ bản • Số lần rời màn hình ghi nhận: $_violationCount'
                    : 'Chế độ Đóng • Vui lòng không chuyển tab hoặc thoát ứng dụng khi đang làm bài.',
                style: TextStyle(fontSize: 12, color: _violationCount > 0 ? Colors.red.shade900 : Colors.orange.shade900),
              ),
            ),
          if (_offlineWarning)
            Container(
              width: double.infinity,
              color: Colors.amber.shade100,
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
              child: Row(
                children: [
                  const Expanded(child: Text('Mất kết nối — Đáp án đang được lưu tạm trên thiết bị.')),
                  TextButton(onPressed: _syncAllDrafts, child: const Text('Đồng bộ lại ngay')),
                ],
              ),
            ),
          // Question navigation strip (with answered & flagged indicators)
          SizedBox(
            height: 52,
            child: ListView.separated(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
              scrollDirection: Axis.horizontal,
              itemCount: _questions.length,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (_, idx) {
                final qid = (_questions[idx]['questionId'] as num).toInt();
                final answered = _answers.containsKey(qid);
                final flagged = _flaggedQuestions.contains(qid);
                final active = idx == _currentIndex;
                return ChoiceChip(
                  label: Text('Câu ${idx + 1}'),
                  selected: active,
                  avatar: flagged
                      ? const Icon(Icons.flag, size: 16, color: Colors.deepOrange)
                      : answered
                          ? const Icon(Icons.check_circle, size: 16, color: Colors.green)
                          : null,
                  onSelected: (_) => setState(() => _currentIndex = idx),
                );
              },
            ),
          ),
          const Divider(height: 1),
          Expanded(
            child: q == null
                ? const Center(child: Text('Đề thi chưa có câu hỏi.'))
                : SingleChildScrollView(
                    padding: const EdgeInsets.all(16),
                    child: Center(
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 820),
                        child: Card(
                          child: Padding(
                            padding: const EdgeInsets.all(20),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.stretch,
                              children: [
                                Row(
                                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                  children: [
                                    Text('Câu ${_currentIndex + 1} / ${_questions.length}',
                                        style: TextStyle(fontWeight: FontWeight.bold, fontSize: isGrade1 ? 20 : 16, color: Colors.indigo)),
                                    Row(
                                      mainAxisSize: MainAxisSize.min,
                                      children: [
                                        IconButton(
                                          tooltip: 'Gắn cờ xem lại',
                                          icon: Icon(
                                            _flaggedQuestions.contains((q['questionId'] as num).toInt())
                                                ? Icons.flag
                                                : Icons.outlined_flag,
                                            color: _flaggedQuestions.contains((q['questionId'] as num).toInt())
                                                ? Colors.deepOrange
                                                : Colors.grey,
                                          ),
                                          onPressed: () {
                                            final qid = (q['questionId'] as num).toInt();
                                            setState(() {
                                              if (!_flaggedQuestions.remove(qid)) {
                                                _flaggedQuestions.add(qid);
                                              }
                                            });
                                          },
                                        ),
                                        Chip(label: Text('${q['maxScore']} điểm • ${q['gradingMode'] == 'AI_ASSISTED' ? 'AI chấm' : q['gradingMode'] == 'MANUAL' ? 'GV chấm' : 'Tự chấm'}')),
                                      ],
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 12),
                                MathTextRenderer(
                                  q['promptText']?.toString() ?? '',
                                  style: TextStyle(fontSize: isGrade1 ? 21 : 17, height: 1.5),
                                ),
                                if (q['promptMediaUrls'] is List && (q['promptMediaUrls'] as List).isNotEmpty) ...[
                                  const SizedBox(height: 12),
                                  Wrap(
                                    spacing: 10,
                                    runSpacing: 8,
                                    children: (q['promptMediaUrls'] as List).map((u) => ClipRRect(
                                          borderRadius: BorderRadius.circular(10),
                                          child: Image.network(u.toString(), height: 180, fit: BoxFit.contain),
                                        )).toList(),
                                  ),
                                ],
                                const SizedBox(height: 20),
                                _buildAnswerArea(q, isGrade1),
                                const SizedBox(height: 24),
                                Row(
                                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                  children: [
                                    OutlinedButton.icon(
                                      icon: const Icon(Icons.chevron_left),
                                      label: const Text('Câu trước'),
                                      onPressed: _currentIndex > 0 ? () => setState(() => _currentIndex--) : null,
                                    ),
                                    if (_currentIndex < _questions.length - 1)
                                      FilledButton.icon(
                                        icon: const Icon(Icons.chevron_right),
                                        label: const Text('Câu tiếp'),
                                        onPressed: () => setState(() => _currentIndex++),
                                      )
                                    else
                                      FilledButton.icon(
                                        icon: const Icon(Icons.send),
                                        label: const Text('Hoàn thành & Nộp bài'),
                                        onPressed: _submitting ? null : () => _submit(),
                                      ),
                                  ],
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
          ),
        ],
      ),
    );
  }

  Widget _buildAnswerArea(Map<String, dynamic> q, bool isGrade1) {
    final qId = (q['questionId'] as num).toInt();
    final type = q['questionType']?.toString() ?? 'SINGLE_CHOICE';
    final payload = (q['questionPayload'] as Map<String, dynamic>?) ?? {};
    final saved = _answers[qId] ?? {};

    switch (type) {
      case 'SINGLE_CHOICE':
        final options = ((payload['options'] as List?) ?? []).cast<Map<String, dynamic>>();
        final selected = saved['selectedOption']?.toString();
        return Column(
          children: options.map((opt) {
            final key = opt['key']?.toString() ?? '';
            final isSel = selected == key;
            return Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: InkWell(
                borderRadius: BorderRadius.circular(14),
                onTap: () => _saveAnswer(qId, {'selectedOption': key}),
                child: Container(
                  width: double.infinity,
                  padding: EdgeInsets.all(isGrade1 ? 18 : 14),
                  decoration: BoxDecoration(
                    color: isSel ? Colors.indigo.shade50 : Colors.white,
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(color: isSel ? Colors.indigo : Colors.grey.shade300, width: isSel ? 2 : 1),
                  ),
                  child: Row(
                    children: [
                      CircleAvatar(
                        radius: isGrade1 ? 18 : 15,
                        backgroundColor: isSel ? Colors.indigo : Colors.grey.shade200,
                        child: Text(key, style: TextStyle(color: isSel ? Colors.white : Colors.black87, fontWeight: FontWeight.bold)),
                      ),
                      const SizedBox(width: 12),
                      Expanded(child: MathTextRenderer(opt['text']?.toString() ?? '', style: TextStyle(fontSize: isGrade1 ? 19 : 16))),
                    ],
                  ),
                ),
              ),
            );
          }).toList(),
        );

      case 'TRUE_FALSE':
        final items = ((payload['items'] as List?) ?? []).cast<Map<String, dynamic>>();
        final currentMap = Map<String, dynamic>.from((saved['items'] as Map?) ?? {});
        return Column(
          children: items.map((it) {
            final key = it['key']?.toString() ?? '';
            final val = currentMap[key] as bool?;
            return Card(
              margin: const EdgeInsets.only(bottom: 10),
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Row(
                  children: [
                    Expanded(child: MathTextRenderer('$key) ${it['text']}')),
                    const SizedBox(width: 8),
                    ChoiceChip(
                      label: const Text('Đúng'),
                      selected: val == true,
                      onSelected: (_) {
                        currentMap[key] = true;
                        _saveAnswer(qId, {'items': currentMap});
                      },
                    ),
                    const SizedBox(width: 6),
                    ChoiceChip(
                      label: const Text('Sai'),
                      selected: val == false,
                      onSelected: (_) {
                        currentMap[key] = false;
                        _saveAnswer(qId, {'items': currentMap});
                      },
                    ),
                  ],
                ),
              ),
            );
          }).toList(),
        );

      case 'MATCHING':
        final left = ((payload['left'] as List?) ?? []).cast<Map<String, dynamic>>();
        final right = ((payload['right'] as List?) ?? []).cast<Map<String, dynamic>>();
        final pairs = Map<String, dynamic>.from((saved['pairs'] as Map?) ?? {});
        final activeLeft = _matchingSelectedLeft[qId];
        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Chạm 1 ô bên trái rồi chạm ô tương ứng bên phải để nối:', style: TextStyle(fontSize: isGrade1 ? 16 : 13, color: Colors.grey.shade700)),
            const SizedBox(height: 10),
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Column(
                    children: left.map((l) {
                      final lid = l['id'].toString();
                      final pairedRight = pairs[lid]?.toString();
                      return Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: ElevatedButton(
                          style: ElevatedButton.styleFrom(
                            backgroundColor: activeLeft == lid ? Colors.orange.shade100 : (pairedRight != null ? Colors.green.shade50 : Colors.white),
                            foregroundColor: Colors.black87,
                            minimumSize: Size.fromHeight(isGrade1 ? 58 : 48),
                          ),
                          onPressed: () => setState(() => _matchingSelectedLeft[qId] = lid),
                          child: Text(pairedRight != null ? '${l['text']}  →  $pairedRight' : l['text'].toString()),
                        ),
                      );
                    }).toList(),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    children: right.map((r) {
                      final rid = r['id'].toString();
                      return Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: OutlinedButton(
                          style: OutlinedButton.styleFrom(minimumSize: Size.fromHeight(isGrade1 ? 58 : 48)),
                          onPressed: activeLeft == null
                              ? null
                              : () {
                                  pairs[activeLeft] = rid;
                                  _matchingSelectedLeft[qId] = null;
                                  _saveAnswer(qId, {'pairs': pairs});
                                },
                          child: Text('${r['text']} ($rid)'),
                        ),
                      );
                    }).toList(),
                  ),
                ),
              ],
            ),
          ],
        );

      case 'FILL_IN_BLANK':
        return TextFormField(
          key: ValueKey('fill_$qId'),
          initialValue: saved['text']?.toString() ?? '',
          style: TextStyle(fontSize: isGrade1 ? 22 : 17),
          decoration: InputDecoration(
            labelText: 'Điền đáp án của bạn',
            hintText: payload['placeholder']?.toString() ?? 'Nhập số hoặc đáp án ngắn...',
          ),
          onChanged: (v) => _saveAnswer(qId, {'text': v}),
        );

      case 'SHORT_ANSWER':
      case 'ESSAY':
      default:
        return EssayAnswerInput(
          key: ValueKey('essay_$qId'),
          initialText: saved['textLatex']?.toString() ?? '',
          canvasImageKey: saved['canvasImageKey']?.toString(),
          uploadedImageKeys: ((saved['uploadedImageKeys'] as List?) ?? []).map((e) => e.toString()).toList(),
          onUploadImage: _uploadImage,
          onChanged: (val) => _saveAnswer(qId, val),
        );
    }
  }
}
