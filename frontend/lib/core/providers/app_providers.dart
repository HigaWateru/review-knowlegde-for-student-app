import 'dart:convert';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../models/app_models.dart';
import '../network/dio_client.dart';
import '../storage/draft_cache.dart';
import '../storage/token_storage.dart';

final tokenStorageProvider = Provider<TokenStorage>((ref) => TokenStorage());
final draftCacheProvider = Provider<DraftCache>((ref) => DraftCache());
final dioClientProvider = Provider<DioClient>((ref) => DioClient(ref.watch(tokenStorageProvider)));

class AuthState {
  final AppUser? user;
  final bool loading;
  final bool initialized;
  final String? error;

  const AuthState({
    this.user,
    this.loading = false,
    this.initialized = false,
    this.error,
  });

  AuthState copyWith({AppUser? user, bool clearUser = false, bool? loading, bool? initialized, String? error}) {
    return AuthState(
      user: clearUser ? null : (user ?? this.user),
      loading: loading ?? this.loading,
      initialized: initialized ?? this.initialized,
      error: error,
    );
  }
}

class AuthNotifier extends StateNotifier<AuthState> {
  final DioClient client;
  final TokenStorage storage;

  AuthNotifier(this.client, this.storage) : super(const AuthState()) {
    _restore();
  }

  Future<void> _restore() async {
    try {
      final token = await storage.getAccessToken();
      final userRaw = await storage.getUserJson();
      if (token != null && token.isNotEmpty && userRaw != null && userRaw.isNotEmpty) {
        final user = AppUser.fromJson(jsonDecode(userRaw) as Map<String, dynamic>);
        state = AuthState(user: user, initialized: true);
        return;
      }
    } catch (_) {
      await storage.clear();
    }
    state = const AuthState(initialized: true);
  }

  Future<bool> login(String usernameOrEmail, String password) async {
    state = state.copyWith(loading: true, error: null);
    try {
      final data = await client.post('/auth/login', body: {
        'usernameOrEmail': usernameOrEmail,
        'password': password,
      }) as Map<String, dynamic>;
      final user = AppUser.fromJson(data['user'] as Map<String, dynamic>);
      await storage.saveTokens(
        accessToken: data['accessToken'] as String,
        refreshToken: data['refreshToken'] as String,
        userJson: jsonEncode(user.toJson()),
      );
      state = AuthState(user: user, initialized: true);
      return true;
    } catch (e) {
      state = state.copyWith(loading: false, error: e.toString());
      return false;
    }
  }

  Future<AppUser?> register({
    required String username,
    required String email,
    required String password,
    required String fullName,
    required String role,
    int? defaultGradeId,
  }) async {
    state = state.copyWith(loading: true, error: null);
    try {
      final data = await client.post('/auth/register', body: {
        'username': username,
        'email': email,
        'password': password,
        'fullName': fullName,
        'role': role,
        if (defaultGradeId != null) 'defaultGradeId': defaultGradeId,
      }) as Map<String, dynamic>;
      state = state.copyWith(loading: false);
      return AppUser.fromJson(data);
    } catch (e) {
      state = state.copyWith(loading: false, error: e.toString());
      return null;
    }
  }

  Future<void> refreshProfile() async {
    try {
      final data = await client.get('/me') as Map<String, dynamic>;
      final user = AppUser.fromJson(data);
      final access = await storage.getAccessToken() ?? '';
      final refresh = await storage.getRefreshToken() ?? '';
      await storage.saveTokens(accessToken: access, refreshToken: refresh, userJson: jsonEncode(user.toJson()));
      state = AuthState(user: user, initialized: true);
    } catch (_) {}
  }

  Future<void> logout() async {
    await storage.clear();
    state = const AuthState(initialized: true);
  }
}

final authProvider = StateNotifierProvider<AuthNotifier, AuthState>((ref) {
  return AuthNotifier(ref.watch(dioClientProvider), ref.watch(tokenStorageProvider));
});

final activeGradesProvider = FutureProvider<List<GradeView>>((ref) async {
  final user = ref.watch(authProvider).user;
  if (user == null) return [];
  final data = await ref.watch(dioClientProvider).get('/curriculum/grades') as List;
  return data.map((e) => GradeView.fromJson(e as Map<String, dynamic>)).toList();
});
