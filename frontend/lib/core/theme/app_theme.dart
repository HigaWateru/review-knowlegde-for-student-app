import 'package:flutter/material.dart';

/// Adaptive Material 3 themes:
/// - Standard clean theme for Grade 6+, Teacher & Admin (Desktop/Mobile)
/// - Kid-friendly Grade 1 theme with larger typography & touch targets (FR-ATT-02)
class AppTheme {
  static const Color primaryIndigo = Color(0xFF3F51B5);
  static const Color accentTeal = Color(0xFF00897B);
  static const Color warmOrange = Color(0xFFFF8F00);
  static const Color softBg = Color(0xFFF6F8FC);

  static ThemeData standard() {
    final scheme = ColorScheme.fromSeed(
      seedColor: primaryIndigo,
      brightness: Brightness.light,
      secondary: accentTeal,
    );
    return ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      scaffoldBackgroundColor: softBg,
      appBarTheme: AppBarTheme(
        backgroundColor: Colors.white,
        foregroundColor: scheme.onSurface,
        elevation: 0,
        scrolledUnderElevation: 1,
      ),
      cardTheme: CardThemeData(
        color: Colors.white,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(14),
          side: BorderSide(color: Colors.grey.shade200),
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: Colors.white,
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12)),
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      ),
    );
  }

  static ThemeData grade1Friendly() {
    final base = standard();
    return base.copyWith(
      colorScheme: ColorScheme.fromSeed(
        seedColor: warmOrange,
        brightness: Brightness.light,
        secondary: const Color(0xFF43A047),
      ),
      scaffoldBackgroundColor: const Color(0xFFFFFBF2),
      textTheme: base.textTheme.copyWith(
        bodyLarge: const TextStyle(fontSize: 20, height: 1.4, color: Color(0xFF212121)),
        bodyMedium: const TextStyle(fontSize: 18, height: 1.4, color: Color(0xFF212121)),
        titleLarge: const TextStyle(fontSize: 24, fontWeight: FontWeight.bold),
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          minimumSize: const Size(140, 56),
          textStyle: const TextStyle(fontSize: 19, fontWeight: FontWeight.w600),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
        ),
      ),
    );
  }
}
