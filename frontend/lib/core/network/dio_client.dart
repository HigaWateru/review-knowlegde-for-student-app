import 'dart:convert';
import 'dart:typed_data';
import 'package:dio/dio.dart';
import '../config/env_config.dart';
import '../storage/token_storage.dart';

class ApiException implements Exception {
  final String errorCode;
  final String message;
  final int? statusCode;

  ApiException(this.errorCode, this.message, {this.statusCode});

  @override
  String toString() => message;
}

class DioClient {
  final Dio dio;
  final TokenStorage tokenStorage;
  bool _refreshing = false;

  DioClient(this.tokenStorage)
      : dio = Dio(BaseOptions(
          baseUrl: EnvConfig.apiBaseUrl,
          connectTimeout: const Duration(seconds: 15),
          receiveTimeout: const Duration(seconds: 25),
          headers: {'Content-Type': 'application/json'},
        )) {
    dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) async {
        final token = await tokenStorage.getAccessToken();
        if (token != null && token.isNotEmpty) {
          options.headers['Authorization'] = 'Bearer $token';
        }
        handler.next(options);
      },
      onError: (err, handler) async {
        if (err.response?.statusCode == 401 &&
            !_refreshing &&
            !err.requestOptions.path.contains('/auth/')) {
          _refreshing = true;
          try {
            final refresh = await tokenStorage.getRefreshToken();
            if (refresh != null && refresh.isNotEmpty) {
              final res = await Dio(BaseOptions(baseUrl: EnvConfig.apiBaseUrl)).post(
                '/auth/refresh',
                data: {'refreshToken': refresh},
              );
              final data = res.data['data'] as Map<String, dynamic>;
              await tokenStorage.saveTokens(
                accessToken: data['accessToken'] as String,
                refreshToken: data['refreshToken'] as String,
                userJson: jsonEncode(data['user']),
              );
              err.requestOptions.headers['Authorization'] = 'Bearer ${data['accessToken']}';
              final retry = await dio.fetch(err.requestOptions);
              _refreshing = false;
              return handler.resolve(retry);
            }
          } catch (_) {
            await tokenStorage.clear();
          } finally {
            _refreshing = false;
          }
        }
        handler.next(err);
      },
    ));
  }

  Future<dynamic> get(String path, {Map<String, dynamic>? query}) async {
    try {
      final res = await dio.get(path, queryParameters: query);
      return res.data['data'];
    } on DioException catch (e) {
      throw _mapError(e);
    }
  }

  Future<dynamic> post(String path, {dynamic body, Map<String, dynamic>? query}) async {
    try {
      final res = await dio.post(path, data: body, queryParameters: query);
      return res.data['data'];
    } on DioException catch (e) {
      throw _mapError(e);
    }
  }

  Future<dynamic> put(String path, {dynamic body}) async {
    try {
      final res = await dio.put(path, data: body);
      return res.data['data'];
    } on DioException catch (e) {
      throw _mapError(e);
    }
  }

  Future<dynamic> patch(String path, {dynamic body}) async {
    try {
      final res = await dio.patch(path, data: body);
      return res.data['data'];
    } on DioException catch (e) {
      throw _mapError(e);
    }
  }

  Future<void> delete(String path) async {
    try {
      await dio.delete(path);
    } on DioException catch (e) {
      throw _mapError(e);
    }
  }

  /// Requests a Presigned URL from backend and uploads bytes directly to storage (AGENTS.md §6).
  Future<String> uploadImageBytes({
    required Uint8List bytes,
    required String contentType,
    String folder = 'attempts',
  }) async {
    final presign = await post('/storage/presigned-upload', body: {
      'folder': folder,
      'contentType': contentType,
      'fileSizeBytes': bytes.length,
    }) as Map<String, dynamic>;
    final uploadUrl = presign['uploadUrl'] as String;
    final objectKey = presign['objectKey'] as String;

    final rawDio = Dio();
    await rawDio.put(
      uploadUrl,
      data: Stream.fromIterable([bytes]),
      options: Options(headers: {
        'Content-Type': contentType,
        'Content-Length': bytes.length,
      }),
    );
    return objectKey;
  }

  ApiException _mapError(DioException e) {
    final data = e.response?.data;
    if (data is Map<String, dynamic>) {
      return ApiException(
        data['errorCode']?.toString() ?? 'ERROR',
        data['message']?.toString() ?? 'Đã xảy ra lỗi khi gọi máy chủ.',
        statusCode: e.response?.statusCode,
      );
    }
    return ApiException('NETWORK_ERROR', 'Không thể kết nối tới máy chủ (${EnvConfig.apiBaseUrl}).');
  }
}
