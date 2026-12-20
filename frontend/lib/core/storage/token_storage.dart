import 'package:shared_preferences/shared_preferences.dart';

/// Cross-platform token storage safe on both Flutter Web and Mobile (no dart:io).
class TokenStorage {
  static const _kAccess = 'edu_access_token';
  static const _kRefresh = 'edu_refresh_token';
  static const _kUserJson = 'edu_user_json';

  Future<void> saveTokens({required String accessToken, required String refreshToken, required String userJson}) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_kAccess, accessToken);
    await prefs.setString(_kRefresh, refreshToken);
    await prefs.setString(_kUserJson, userJson);
  }

  Future<String?> getAccessToken() async => (await SharedPreferences.getInstance()).getString(_kAccess);
  Future<String?> getRefreshToken() async => (await SharedPreferences.getInstance()).getString(_kRefresh);
  Future<String?> getUserJson() async => (await SharedPreferences.getInstance()).getString(_kUserJson);

  Future<void> clear() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_kAccess);
    await prefs.remove(_kRefresh);
    await prefs.remove(_kUserJson);
  }
}
