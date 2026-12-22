import 'package:flutter/material.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const StudyFlowApp());
}

const _background = Color(0xFF090711);
const _surface = Color(0xFF171322);
const _purple = Color(0xFFB69AFF);
const _muted = Color(0xFFAAA3BB);

class StudyFlowApp extends StatelessWidget {
  const StudyFlowApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'StudyFlow PRO',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        useMaterial3: true,
        brightness: Brightness.dark,
        scaffoldBackgroundColor: _background,
        colorScheme: ColorScheme.fromSeed(
          seedColor: _purple,
          brightness: Brightness.dark,
          surface: _surface,
        ),
        fontFamily: 'Roboto',
      ),
      home: const CrossPlatformShell(),
    );
  }
}

class CrossPlatformShell extends StatefulWidget {
  const CrossPlatformShell({super.key});

  @override
  State<CrossPlatformShell> createState() => _CrossPlatformShellState();
}

class _CrossPlatformShellState extends State<CrossPlatformShell> {
  int _selectedIndex = 0;

  static const _pages = [
    _FoundationPage(
      icon: Icons.auto_awesome_rounded,
      title: 'Ana Sayfa',
      description:
          'StudyFlow PRO’nun Android ve iPhone için ortak uygulama altyapısı hazırlanıyor.',
    ),
    _FoundationPage(
      icon: Icons.check_circle_outline_rounded,
      title: 'Görevler',
      description:
          'Görevler ve tamamlanma durumları ortak hesap üzerinden eşitlenecek.',
    ),
    _FoundationPage(
      icon: Icons.calendar_month_rounded,
      title: 'Program',
      description:
          'Haftalık Excel planlarının iki cihazda da kullanılabilmesi için aktarım katmanı hazırlanacak.',
    ),
    _FoundationPage(
      icon: Icons.person_outline_rounded,
      title: 'Profil',
      description:
          'Profil ve çalışma istatistikleri bulut hesabına bağlanacak.',
    ),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: DecoratedBox(
        decoration: const BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [Color(0xFF211632), Color(0xFF100D19), _background],
          ),
        ),
        child: SafeArea(
          child: Column(
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(22, 18, 22, 14),
                child: Row(
                  children: [
                    Container(
                      width: 46,
                      height: 46,
                      decoration: BoxDecoration(
                        gradient: const LinearGradient(
                          colors: [Color(0xFFD1B8FF), Color(0xFF7045C7)],
                        ),
                        borderRadius: BorderRadius.circular(16),
                      ),
                      alignment: Alignment.center,
                      child: const Text(
                        'S',
                        style: TextStyle(
                          color: Color(0xFF211532),
                          fontSize: 26,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),
                    const Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'studyflow',
                            style: TextStyle(
                              fontSize: 21,
                              letterSpacing: -0.6,
                              fontWeight: FontWeight.w900,
                            ),
                          ),
                          Text(
                            'YOUR PERSONAL STUDY SPACE',
                            style: TextStyle(
                              color: _muted,
                              fontSize: 8,
                              letterSpacing: 1.25,
                            ),
                          ),
                        ],
                      ),
                    ),
                    DecoratedBox(
                      decoration: BoxDecoration(
                        color: const Color(0xFF281D37),
                        border: Border.all(color: const Color(0xFF49345F)),
                        borderRadius: BorderRadius.circular(14),
                      ),
                      child: const Padding(
                        padding:
                            EdgeInsets.symmetric(horizontal: 12, vertical: 9),
                        child: Text(
                          'PRO 4.1',
                          style: TextStyle(
                            color: _purple,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              Expanded(
                child: AnimatedSwitcher(
                  duration: const Duration(milliseconds: 220),
                  child: _pages[_selectedIndex],
                ),
              ),
            ],
          ),
        ),
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _selectedIndex,
        onDestinationSelected: (index) =>
            setState(() => _selectedIndex = index),
        backgroundColor: _surface,
        indicatorColor: _purple.withValues(alpha: 0.18),
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.home_rounded),
            label: 'Ana Sayfa',
          ),
          NavigationDestination(
            icon: Icon(Icons.task_alt_rounded),
            label: 'Görevler',
          ),
          NavigationDestination(
            icon: Icon(Icons.calendar_month_rounded),
            label: 'Program',
          ),
          NavigationDestination(
            icon: Icon(Icons.person_rounded),
            label: 'Profil',
          ),
        ],
      ),
    );
  }
}

class _FoundationPage extends StatelessWidget {
  const _FoundationPage({
    required this.icon,
    required this.title,
    required this.description,
  });

  final IconData icon;
  final String title;
  final String description;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: SingleChildScrollView(
        padding: const EdgeInsets.all(24),
        child: Container(
          width: double.infinity,
          constraints: const BoxConstraints(maxWidth: 520),
          padding: const EdgeInsets.all(24),
          decoration: BoxDecoration(
            color: _surface.withValues(alpha: 0.94),
            border: Border.all(color: const Color(0xFF342944)),
            borderRadius: BorderRadius.circular(26),
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 76,
                height: 76,
                decoration: BoxDecoration(
                  color: _purple.withValues(alpha: 0.13),
                  borderRadius: BorderRadius.circular(24),
                ),
                child: Icon(icon, color: _purple, size: 38),
              ),
              const SizedBox(height: 22),
              Text(
                title,
                style: const TextStyle(
                  fontSize: 25,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 12),
              Text(
                description,
                textAlign: TextAlign.center,
                style: const TextStyle(
                  color: _muted,
                  height: 1.55,
                  fontSize: 15,
                ),
              ),
              const SizedBox(height: 22),
              const Chip(
                avatar: Icon(Icons.construction_rounded, size: 17),
                label: Text('Çapraz platform altyapısı hazırlanıyor'),
                side: BorderSide(color: Color(0xFF49345F)),
                backgroundColor: Color(0xFF281D37),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
