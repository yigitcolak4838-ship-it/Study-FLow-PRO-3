import 'package:flutter_test/flutter_test.dart';
import 'package:studyflow_pro/main.dart';

void main() {
  testWidgets('StudyFlow PRO opens the cross-platform shell', (tester) async {
    await tester.pumpWidget(const StudyFlowApp());

    expect(find.text('studyflow'), findsOneWidget);
    expect(find.text('Ana Sayfa'), findsOneWidget);
    expect(find.text('Görevler'), findsOneWidget);
    expect(find.text('Program'), findsOneWidget);
    expect(find.text('Profil'), findsOneWidget);
  });
}
