import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import '../providers/app_providers.dart';

class NavDestinationItem {
  final String label;
  final IconData icon;
  final String route;

  const NavDestinationItem({required this.label, required this.icon, required this.route});
}

/// Adaptive shell switching between Desktop NavigationRail (>= 1024px)
/// and Mobile BottomNavigationBar (< 1024px) (SPEC §3.3).
class ResponsiveShell extends ConsumerWidget {
  final String title;
  final List<NavDestinationItem> items;
  final String currentRoute;
  final Widget child;
  final List<Widget>? actions;

  const ResponsiveShell({
    super.key,
    required this.title,
    required this.items,
    required this.currentRoute,
    required this.child,
    this.actions,
  });

  int _selectedIndex() {
    final idx = items.indexWhere((i) => currentRoute.startsWith(i.route));
    return idx >= 0 ? idx : 0;
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final user = ref.watch(authProvider).user;
    final width = MediaQuery.sizeOf(context).width;
    final isDesktop = width >= 1024;
    final selectedIdx = _selectedIndex();

    if (isDesktop) {
      return Scaffold(
        body: Row(
          children: [
            NavigationRail(
              extended: width >= 1280,
              selectedIndex: selectedIdx,
              onDestinationSelected: (i) => context.go(items[i].route),
              leading: Padding(
                padding: const EdgeInsets.symmetric(vertical: 16),
                child: Column(
                  children: [
                    CircleAvatar(
                      radius: 22,
                      backgroundColor: Theme.of(context).colorScheme.primaryContainer,
                      child: Icon(Icons.school, color: Theme.of(context).colorScheme.primary),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      user?.role ?? '',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(fontWeight: FontWeight.bold),
                    ),
                  ],
                ),
              ),
              trailing: Expanded(
                child: Align(
                  alignment: Alignment.bottomCenter,
                  child: Padding(
                    padding: const EdgeInsets.only(bottom: 16),
                    child: IconButton(
                      tooltip: 'Đăng xuất',
                      icon: const Icon(Icons.logout),
                      onPressed: () async {
                        await ref.read(authProvider.notifier).logout();
                        if (context.mounted) context.go('/login');
                      },
                    ),
                  ),
                ),
              ),
              destinations: items
                  .map((it) => NavigationRailDestination(
                        icon: Icon(it.icon),
                        label: Text(it.label),
                      ))
                  .toList(),
            ),
            const VerticalDivider(width: 1),
            Expanded(
              child: Column(
                children: [
                  AppBar(
                    title: Text(title, style: const TextStyle(fontWeight: FontWeight.w600)),
                    actions: [
                      ...?actions,
                      if (user != null)
                        Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 12),
                          child: Center(
                            child: ActionChip(
                              avatar: const Icon(Icons.person, size: 16),
                              label: Text(user.fullName),
                              onPressed: () => context.go('/profile'),
                            ),
                          ),
                        ),
                    ],
                  ),
                  Expanded(child: child),
                ],
              ),
            ),
          ],
        ),
      );
    }

    return Scaffold(
      appBar: AppBar(
        title: Text(title, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 18)),
        actions: [
          ...?actions,
          IconButton(
            tooltip: 'Hồ sơ',
            icon: const Icon(Icons.person_outline),
            onPressed: () => context.go('/profile'),
          ),
          IconButton(
            tooltip: 'Đăng xuất',
            icon: const Icon(Icons.logout),
            onPressed: () async {
              await ref.read(authProvider.notifier).logout();
              if (context.mounted) context.go('/login');
            },
          ),
        ],
      ),
      body: child,
      bottomNavigationBar: NavigationBar(
        selectedIndex: selectedIdx,
        onDestinationSelected: (i) => context.go(items[i].route),
        destinations: items
            .map((it) => NavigationDestination(icon: Icon(it.icon), label: it.label))
            .toList(),
      ),
    );
  }
}
