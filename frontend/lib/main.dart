import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'core/providers/app_providers.dart';
import 'core/theme/app_theme.dart';
import 'core/widgets/responsive_shell.dart';
import 'features/admin/admin_ai_quota_screen.dart';
import 'features/admin/admin_curriculum_screen.dart';
import 'features/admin/admin_dashboard_screen.dart';
import 'features/admin/admin_review_queue_screen.dart';
import 'features/admin/admin_users_screen.dart';
import 'features/auth/login_screen.dart';
import 'features/auth/profile_screen.dart';
import 'features/auth/register_screen.dart';
import 'features/student/attempt_history_screen.dart';
import 'features/student/attempt_result_screen.dart';
import 'features/student/exam_room_screen.dart';
import 'features/student/public_bank_screen.dart';
import 'features/student/student_classrooms_screen.dart';
import 'features/student/weakness_analytics_screen.dart';
import 'features/teacher/exam_builder_screen.dart';
import 'features/teacher/grading_review_screen.dart';
import 'features/teacher/teacher_analytics_screen.dart';
import 'features/teacher/teacher_classrooms_screen.dart';

void main() {
  runApp(const ProviderScope(child: EduReviewApp()));
}

const _studentNav = [
  NavDestinationItem(label: 'Kho đề', icon: Icons.library_books, route: '/student/bank'),
  NavDestinationItem(label: 'Lớp học', icon: Icons.groups, route: '/student/classrooms'),
  NavDestinationItem(label: 'Lịch sử', icon: Icons.history, route: '/student/history'),
  NavDestinationItem(label: 'Điểm yếu', icon: Icons.insights, route: '/student/weaknesses'),
];

const _teacherNav = [
  NavDestinationItem(label: 'Lớp học', icon: Icons.groups, route: '/teacher/classrooms'),
  NavDestinationItem(label: 'Soạn đề', icon: Icons.edit_note, route: '/teacher/exams'),
  NavDestinationItem(label: 'Chấm bài', icon: Icons.fact_check, route: '/teacher/grading'),
  NavDestinationItem(label: 'Thống kê', icon: Icons.bar_chart, route: '/teacher/analytics'),
];

const _adminNav = [
  NavDestinationItem(label: 'Tổng quan', icon: Icons.dashboard, route: '/admin/dashboard'),
  NavDestinationItem(label: 'Tài khoản', icon: Icons.manage_accounts, route: '/admin/users'),
  NavDestinationItem(label: 'Chương trình', icon: Icons.account_tree, route: '/admin/curriculum'),
  NavDestinationItem(label: 'Duyệt đề', icon: Icons.rate_review, route: '/admin/review-queue'),
  NavDestinationItem(label: 'AI Quota', icon: Icons.auto_awesome, route: '/admin/ai-quota'),
];

final routerProvider = Provider<GoRouter>((ref) {
  final auth = ref.watch(authProvider);
  return GoRouter(
    initialLocation: '/login',
    redirect: (context, state) {
      if (!auth.initialized) return null;
      final user = auth.user;
      final loc = state.matchedLocation;
      final onAuthPage = loc == '/login' || loc == '/register';
      if (user == null) return onAuthPage ? null : '/login';
      if (onAuthPage) {
        if (user.isAdmin) return '/admin/dashboard';
        if (user.isTeacher) return '/teacher/classrooms';
        return '/student/bank';
      }
      if (loc.startsWith('/admin') && !user.isAdmin) return '/student/bank';
      if (loc.startsWith('/teacher') && !user.isTeacher && !user.isAdmin) return '/student/bank';
      return null;
    },
    routes: [
      GoRoute(path: '/login', builder: (_, __) => const LoginScreen()),
      GoRoute(path: '/register', builder: (_, __) => const RegisterScreen()),
      GoRoute(path: '/profile', builder: (_, __) => const ProfileScreen()),
      GoRoute(
        path: '/student/bank',
        builder: (_, state) => ResponsiveShell(
          title: 'Kho đề ôn tập chung',
          items: _studentNav,
          currentRoute: state.matchedLocation,
          child: const PublicBankScreen(),
        ),
      ),
      GoRoute(
        path: '/student/classrooms',
        builder: (_, state) => ResponsiveShell(
          title: 'Lớp học của tôi',
          items: _studentNav,
          currentRoute: state.matchedLocation,
          child: const StudentClassroomsScreen(),
        ),
      ),
      GoRoute(
        path: '/student/history',
        builder: (_, state) => ResponsiveShell(
          title: 'Lịch sử làm bài',
          items: _studentNav,
          currentRoute: state.matchedLocation,
          child: const AttemptHistoryScreen(),
        ),
      ),
      GoRoute(
        path: '/student/weaknesses',
        builder: (_, state) => ResponsiveShell(
          title: 'Phân tích Điểm yếu',
          items: _studentNav,
          currentRoute: state.matchedLocation,
          child: const WeaknessAnalyticsScreen(),
        ),
      ),
      GoRoute(
        path: '/student/exam-room',
        builder: (_, state) => ExamRoomScreen(
          examId: int.tryParse(state.uri.queryParameters['examId'] ?? ''),
          assignmentId: int.tryParse(state.uri.queryParameters['assignmentId'] ?? ''),
          attemptId: int.tryParse(state.uri.queryParameters['attemptId'] ?? ''),
          preferredMode: state.uri.queryParameters['mode'] ?? 'OPEN',
        ),
      ),
      GoRoute(
        path: '/student/attempts/:id/result',
        builder: (_, state) => AttemptResultScreen(
          attemptId: int.parse(state.pathParameters['id']!),
        ),
      ),
      GoRoute(
        path: '/teacher/classrooms',
        builder: (_, state) => ResponsiveShell(
          title: 'Quản lý Lớp học',
          items: _teacherNav,
          currentRoute: state.matchedLocation,
          child: const TeacherClassroomsScreen(),
        ),
      ),
      GoRoute(
        path: '/teacher/exams',
        builder: (_, state) => ResponsiveShell(
          title: 'Ngân hàng & Soạn đề thi',
          items: _teacherNav,
          currentRoute: state.matchedLocation,
          child: const ExamBuilderScreen(),
        ),
      ),
      GoRoute(
        path: '/teacher/grading',
        builder: (_, state) => ResponsiveShell(
          title: 'Chấm bài & Ghi đè điểm AI',
          items: _teacherNav,
          currentRoute: state.matchedLocation,
          child: const GradingReviewScreen(),
        ),
      ),
      GoRoute(
        path: '/teacher/analytics',
        builder: (_, state) => ResponsiveShell(
          title: 'Thống kê Lớp học',
          items: _teacherNav,
          currentRoute: state.matchedLocation,
          child: TeacherAnalyticsScreen(
            classroomId: int.tryParse(state.uri.queryParameters['classroomId'] ?? ''),
          ),
        ),
      ),
      GoRoute(
        path: '/admin/dashboard',
        builder: (_, state) => ResponsiveShell(
          title: 'Quản trị Hệ thống',
          items: _adminNav,
          currentRoute: state.matchedLocation,
          child: const AdminDashboardScreen(),
        ),
      ),
      GoRoute(
        path: '/admin/users',
        builder: (_, state) => ResponsiveShell(
          title: 'Quản lý Tài khoản & Duyệt GV',
          items: _adminNav,
          currentRoute: state.matchedLocation,
          child: const AdminUsersScreen(),
        ),
      ),
      GoRoute(
        path: '/admin/curriculum',
        builder: (_, state) => ResponsiveShell(
          title: 'Khung chương trình 12 lớp',
          items: _adminNav,
          currentRoute: state.matchedLocation,
          child: const AdminCurriculumScreen(),
        ),
      ),
      GoRoute(
        path: '/admin/review-queue',
        builder: (_, state) => ResponsiveShell(
          title: 'Duyệt Kho đề chung',
          items: _adminNav,
          currentRoute: state.matchedLocation,
          child: const AdminReviewQueueScreen(),
        ),
      ),
      GoRoute(
        path: '/admin/ai-quota',
        builder: (_, state) => ResponsiveShell(
          title: 'Cấu hình Hạn mức AI',
          items: _adminNav,
          currentRoute: state.matchedLocation,
          child: const AdminAiQuotaScreen(),
        ),
      ),
    ],
  );
});

class EduReviewApp extends ConsumerWidget {
  const EduReviewApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final auth = ref.watch(authProvider);
    final router = ref.watch(routerProvider);
    final isGrade1 = auth.user?.isStudent == true && auth.user?.isGrade1 == true;

    return MaterialApp.router(
      title: 'Ôn tập Kiến thức & Luyện thi',
      debugShowCheckedModeBanner: false,
      theme: isGrade1 ? AppTheme.grade1Friendly() : AppTheme.standard(),
      routerConfig: router,
    );
  }
}
