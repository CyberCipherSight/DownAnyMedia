import 'package:down_any_media/widgets/engine_startup_panel.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('startup progress displays native milestones', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: EngineStartupPanel(
            message: 'Preparing FFmpeg libraries…',
            progress: 0.55,
          ),
        ),
      ),
    );
    expect(find.text('Preparing download engine'), findsOneWidget);
    expect(find.text('Preparing FFmpeg libraries…'), findsOneWidget);
    expect(
      tester
          .widget<LinearProgressIndicator>(find.byType(LinearProgressIndicator))
          .value,
      0.55,
    );
    expect(
      find.text('You can paste a link while setup finishes.'),
      findsOneWidget,
    );
  });

  testWidgets('unknown startup progress uses an indeterminate indicator', (
    tester,
  ) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: EngineStartupPanel(
            message: 'Checking installed media tools…',
            progress: null,
          ),
        ),
      ),
    );
    expect(
      tester
          .widget<LinearProgressIndicator>(find.byType(LinearProgressIndicator))
          .value,
      isNull,
    );
  });
}
