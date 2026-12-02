# M8 development incidents

The production simulation passed all eight brackets. JavaFX verification with synthetic events passed.

## M8-01

- The actual JavaFX application launched and Computer Use listed one `Stack-N-Dink` window. Taking control for the requested physical smoke twice returned `Computer Use app approval timed out`.
- The expected outcome was a targetable window for mouse and keyboard input. The window remained visible in the inventory. The approval step prevented access before any input, so no production handler was implicated.
- The development smoke exercised the application's JavaFX controls and dialogs with synthetic events. The report distinguishes those checks from native input. The same physical checklist can be repeated once Computer Use access is available.
- Status. Physical desktop interaction remains pending for independent QA.
