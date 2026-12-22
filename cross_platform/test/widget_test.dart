import 'package:flutter_test/flutter_test.dart';
import 'package:studyflow_pro/main.dart';

void main() {
  testWidgets('StudyFlow PRO opens the cross-platform shell', (tester) async {
    await tester.pumpWidget(const StudyFlowApp());

    expect(find.text('studyflow'), findsOneWidget);
    expect(find.text('YOUR PERSONAL STUDY SPACE'), findsOneWidget);
    expect(find.text('Çapraz platform altyapısı hazırlanıyor'), findsOneWidget);
    expect(find.byType(NavigationBar), findsOneWidget);
  });
}
