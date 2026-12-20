import 'dart:convert';
import 'package:shared_preferences/shared_preferences.dart';

/// Local draft cache for temporary offline resilience during exams (FR-ATT-04, SRS §5).
class DraftCache {
  String _key(int attemptId, int questionId) => 'draft_${attemptId}_$questionId';

  Future<void> saveAnswer(int attemptId, int questionId, Map<String, dynamic> payload) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_key(attemptId, questionId), jsonEncode(payload));
  }

  Future<Map<String, dynamic>?> readAnswer(int attemptId, int questionId) async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(_key(attemptId, questionId));
    if (raw == null || raw.isEmpty) return null;
    try {
      return jsonDecode(raw) as Map<String, dynamic>;
    } catch (_) {
      return null;
    }
  }

  Future<void> clearAttempt(int attemptId) async {
    final prefs = await SharedPreferences.getInstance();
    final prefix = 'draft_${attemptId}_';
    for (final k in prefs.getKeys().where((k) => k.startsWith(prefix)).toList()) {
      await prefs.remove(k);
    }
  }
}
