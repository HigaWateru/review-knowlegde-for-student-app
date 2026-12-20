/// Runtime environment config read via `--dart-define=API_BASE_URL=...` (AGENTS.md §4.3, SPEC §7.4).
class EnvConfig {
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://localhost:8080/api/v1',
  );
}
