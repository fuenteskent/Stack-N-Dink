import com.stackanddink.core.StackingMode;
import com.stackanddink.core.SchedulePlan;
import com.stackanddink.desktop.StackAndDinkApp;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

/** Development smoke check through the real JavaFX scene and dialogs. */
public class LiveAlgorithmsGuiSmoke {
    public static void main(String[] args) {
        Application.launch(Runner.class, args);
        System.exit(Runner.exitCode);
    }

    public static class Runner extends Application {
        private static int exitCode = 1;

        @Override
        public void start(Stage stage) {
            new StackAndDinkApp().start(stage);
            Platform.runLater(() -> {
                try {
                    if (getParameters().getRaw().contains("core-usability")) {
                        coreUsability(stage);
                    } else {
                        smoke(stage);
                        scheduledSmoke();
                    }
                    exitCode = 0;
                } catch (Throwable error) {
                    error.printStackTrace();
                } finally {
                    Platform.exit();
                }
            });
        }
    }

    private static void coreUsability(Stage stage) {
        Parent root = stage.getScene().getRoot();
        dialog("Add Players", pane -> {
            TextArea names = (TextArea) pane.lookup(".text-area");
            names.setText("A");
            names.positionCaret(1);
            names.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, KeyEvent.CHAR_UNDEFINED, "", KeyCode.ENTER,
                false, false, false, false));
            equal("A\n", names.getText());
            names.appendText("B\nC\nD");
            click(pane, "Add Players");
        }, () -> click(root, "+ Add Player"));
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));
        check(root.lookupAll(".button").stream().map(Button.class::cast)
            .noneMatch(button -> List.of("Start Game", "Cancel Game").contains(button.getText())), "Only Finish Game is offered");
        dialog("Finish Game — Court 1", pane -> click(pane, "Cancel"), () -> click(court(root, 0), "Finish Game"));
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));
        dialog("Player Options", options -> dialog("Rename Player", pane -> {
            ((TextField) pane.lookup(".text-field")).setText("Renamed A");
            click(pane, "OK");
        }, () -> click(options, "Rename Player")), () -> openPaddle(court(root, 0), "A"));
        equal(List.of("Renamed A", "B", "C", "D"), paddles(root, 0));
        click(root, "Undo");
        dialog("Reset Session", pane -> click(pane, "Cancel"), () -> click(root, "Reset Session"));
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));
        click(root, "Viewing Mode");
        check(!button(root, "Reset Session").isVisible(), "Reset is private to the organizer");
        click(root, "Exit Viewing Mode");
        dialog("Reset Session", pane -> click(pane, "Reset Session"), () -> click(root, "Reset Session"));
        equal(List.of(), paddles(root, 0));
        check(button(root, "Undo").isDisabled(), "Reset clears Undo");

        @SuppressWarnings("unchecked")
        ComboBox<StackingMode> mode = (ComboBox<StackingMode>) root.lookup(".mode-picker");
        select(mode, StackingMode.SKILL_BASED);
        dialog("Add Players", pane -> {
            TextArea names = (TextArea) pane.lookup(".text-area");
            names.setText("Anne-Marie - 3.25\nB - NR\nC\nD - Bad");
            click(pane, "Add Players");
            containsLabel(pane, "Line 4");
            check(names.getText().endsWith("D - Bad"), "Invalid text stays open for editing");
            names.setText("Anne-Marie - 3.25\nB - NR\nC\nD - 6.5");
            click(pane, "Add Players");
        }, () -> click(root, "+ Add Player"));
        equal(4, paddles(root, 0).size());
        click(root, "Viewing Mode");
        var tiles = court(root, 0).lookupAll(".player-tile");
        check(tiles.stream().allMatch(tile -> tile.getOnMouseClicked() == null), "Presentation omits private player actions");
        check(tiles.stream().map(Node::getAccessibleText).noneMatch(text -> text.contains("3.25") || text.contains("6.5")),
            "Presentation omits estimates");
        click(root, "Exit Viewing Mode");
        click(root, "Undo");
        equal(List.of(), paddles(root, 0));
        System.out.println("PASS synthetic JavaFX Finish Game, multiline FIFO and M6 registration, validation, Reset and Undo");
    }

    private static void scheduledSmoke() {
        Stage stage = new Stage();
        new StackAndDinkApp().start(stage);
        stage.setWidth(820);
        stage.setHeight(690);
        Parent root = stage.getScene().getRoot();
        @SuppressWarnings("unchecked")
        ComboBox<StackingMode> mode = (ComboBox<StackingMode>) root.lookup(".mode-picker");
        select(mode, StackingMode.ROTATING_PARTNERS);
        dialog("Add Players", pane -> {
            ((TextArea) pane.lookup(".text-area")).setText("A\nB\nC\nD\nE\nF\nG\nH");
            click(pane, "OK");
        }, () -> click(root, "+ Add Player"));
        root.lookupAll(".add-court-button").stream().map(Button.class::cast).findFirst().orElseThrow().fire();
        ScrollPane courtScroll = (ScrollPane) root.lookup(".courts-scroll");
        if (courtScroll == null) {
            courtScroll = root.lookupAll(".scroll-pane").stream().map(ScrollPane.class::cast)
                .filter(pane -> pane.getContent().lookup(".court-card") != null).findFirst().orElseThrow();
        }
        root.applyCss();
        root.layout();
        check(courtScroll.getContent().getLayoutBounds().getHeight() > courtScroll.getViewportBounds().getHeight(),
            "vertical court content exceeds the minimum-size viewport");
        courtScroll.setVvalue(1);
        equal(1.0, courtScroll.getVvalue());
        courtScroll.setVvalue(0);
        var queueScroll = (ScrollPane) root.lookup(".queue-scroll");
        check(queueScroll.getContent().getLayoutBounds().getWidth() > queueScroll.getViewportBounds().getWidth(),
            "horizontal paddle content exceeds the minimum-size viewport");
        queueScroll.setHvalue(1);
        equal(1.0, queueScroll.getHvalue());
        queueScroll.setHvalue(0);
        dialog("Generate Schedule", pane -> {
            containsLabel(pane, "Automatic Fairness Checkpoints");
            check(pane.lookupAll(".text-area").stream().map(TextArea.class::cast).noneMatch(TextArea::isEditable),
                "checkpoint input removed");
            var participants = list(pane, "Participating players").getSelectionModel();
            participants.clearSelection();
            participants.selectIndices(0, 1, 2, 3);
            list(pane, "Courts for the schedule").getSelectionModel().selectAll();
            combo(pane, "Schedule length unit").getSelectionModel().select(SchedulePlan.Length.ROUNDS.ordinal());
            var requestedLength = (TextField) pane.lookupAll(".text-field").stream()
                .filter(node -> "Requested schedule length".equals(node.getAccessibleText())).findFirst().orElseThrow();
            requestedLength.setText("none");
            click(pane, "Generate Schedule");
            containsLabel(pane, "Enter a whole number for the schedule length.");
            requestedLength.setText("3");
            click(pane, "Generate Schedule");
            awaitEnabled(button(pane, "Find Shorter Plan"));
            click(pane, "Find Shorter Plan");
            awaitEnabled(button(pane, "Approve and Start"));
            containsTextArea(pane, "2 matches in 2 rounds");
            participants.selectAll();
            containsLabel(pane, "actual fixture count after generation");
            click(pane, "Generate Schedule");
            containsLabel(pane, "Generating the schedule");
            check(button(pane, "Approve and Start").isDisabled(), "approval waits for the worker");
            awaitEnabled(button(pane, "Approve and Start"));
            containsTextArea(pane, "4 matches in 2 rounds");
            containsLabel(pane, "4 matches");
            containsTextArea(pane, "Final match 4 · round 2 · target 2–2 · planned 2–2 · achieved");
            click(pane, "Approve and Start");
        }, () -> click(root, "Generate Schedule"));
        equal(4, paddles(root, 0).size());
        equal(4, paddles(root, 1).size());
        click(court(root, 0), "Start Game");
        click(court(root, 1), "Start Game");
        click(root, "Viewing Mode");
        scoredResult(court(root, 1), "End Game", true);
        equal(0, paddles(root, 1).size());
        containsLabel(root, "Round 1 · 1 match complete");
        dialog("Scheduled Fixtures", pane -> {
            containsTextArea(pane, "Team A won");
            containsTextArea(pane, "Completed participation · 1 match · 0–1 games each · round in progress");
            click(pane, "Close");
        }, () -> click(root, "View Schedule"));
        scoredResult(court(root, 0), "End Game", false);
        containsLabel(root, "Round 2");
        dialog("Scheduled Fixtures", pane -> {
            containsTextArea(pane, "Completed participation · 2 matches · 1–1 games each · round boundary");
            click(pane, "Close");
        }, () -> click(root, "View Schedule"));
        click(root, "Exit Viewing Mode");
        click(root, "Undo");
        containsLabel(root, "Round 1");
        scoredResult(court(root, 0), "End Game", false);
        finishScheduledUi(root, 2);
        containsLabel(root, "Schedule complete");

        select(mode, StackingMode.ROUND_ROBIN);
        dialog("Add Players", pane -> {
            ((TextArea) pane.lookup(".text-area")).setText("Guest");
            click(pane, "OK");
        }, () -> click(root, "+ Add Player"));
        dialog("Generate Schedule", pane -> {
            createFourTeams(pane);
            click(pane, "Generate Schedule");
            containsLabel(pane, "explicitly exclude");
            ((CheckBox) pane.lookup(".check-box")).fire();
            containsLabel(pane, "Match 2 · 1 game each");
            click(pane, "Generate Schedule");
            awaitEnabled(button(pane, "Approve and Start"));
            containsTextArea(pane, "cycle 1");
            containsTextArea(pane, "Team schedules");
            containsTextArea(pane, "Final match 2 · round 2 · target 1–1 · planned 1–1 · achieved");
            click(pane, "Approve and Start");
        }, () -> click(root, "Generate Schedule"));
        finishScheduledUi(root, 2);
        containsLabel(root, "Schedule complete");

        select(mode, StackingMode.TOURNAMENT);
        dialog("Set Up Tournament", pane -> {
            createFourTeams(pane);
            ((CheckBox) pane.lookup(".check-box")).fire();
            click(pane, "Preview Random Draw");
            containsTextArea(pane, "Final");
            click(pane, "Arrange Matchups");
            var top = combo(pane, "Opening game 1 top team");
            var bottom = combo(pane, "Opening game 1 bottom team");
            int first = top.getSelectionModel().getSelectedIndex();
            int second = bottom.getSelectionModel().getSelectedIndex();
            top.getSelectionModel().select(second);
            bottom.getSelectionModel().select(first);
            click(pane, "Preview Manual Draw");
            containsTextArea(pane, "Winner of R1 game 1");
            click(pane, "Approve and Start");
        }, () -> click(root, "Set Up Tournament"));
        dialog("Tournament Bracket", pane -> {
            containsTextArea(pane, "Court 1");
            containsTextArea(pane, "Upcoming");
            click(pane, "Close");
        }, () -> click(root, "View Bracket"));
        click(root, "Viewing Mode");
        finishScheduledUi(root, 3);
        containsLabel(root, "Champion");
        click(root, "Exit Viewing Mode");
        click(root, "Undo");
        containsLabel(root, "2 of 3 matches complete");
        scoredResult(court(root, 0), "End Game", false);
        containsLabel(root, "Champion");
        click(root, "History");
        Stage history = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast)
            .filter(window -> window.getOwner() == stage && "Stack-N-Dink Match History".equals(window.getTitle()))
            .findFirst().orElseThrow();
        containsLabel(history.getScene().getRoot(), "Stacking mode: Tournament");
        stage.close();
        System.out.println("PASS: scheduled inputs, scroll viewport, approvals, team setup, draws, bracket, modes, results and Undo");
    }

    private static void finishScheduledUi(Parent root, int matches) {
        for (int i = 0; i < matches; i++) {
            Parent current = List.of(court(root, 0), court(root, 1)).stream().filter(card ->
                card.lookupAll(".button").stream().map(Button.class::cast).anyMatch(b -> "Start Game".equals(b.getText())))
                .findFirst().orElseThrow();
            click(current, "Start Game");
            String title = current.lookupAll(".court-title").stream().map(Label.class::cast).findFirst().orElseThrow().getText();
            int index = title.endsWith(" 1") ? 0 : 1;
            scoredResult(court(root, index), "End Game", false);
        }
    }

    private static void createFourTeams(DialogPane pane) {
        for (int i = 0; i < 4; i++) {
            combo(pane, "First player").getSelectionModel().select(0);
            combo(pane, "Second player").getSelectionModel().select(1);
            click(pane, "Add Team");
        }
        equal(4, list(pane, "Participating teams").getSelectionModel().getSelectedItems().size());
    }

    private static ComboBox<?> combo(Parent root, String accessibleText) {
        return root.lookupAll(".combo-box").stream().filter(node -> accessibleText.equals(node.getAccessibleText()))
            .map(node -> (ComboBox<?>) node).findFirst().orElseThrow();
    }

    private static ListView<?> list(Parent root, String accessibleText) {
        return root.lookupAll(".list-view").stream().filter(node -> accessibleText.equals(node.getAccessibleText()))
            .map(node -> (ListView<?>) node).findFirst().orElseThrow();
    }

    private static void containsTextArea(Parent root, String text) {
        check(root.lookupAll(".text-area").stream().map(TextArea.class::cast).anyMatch(area -> area.getText().contains(text)),
            "Expected document text: " + text);
    }

    private static void awaitEnabled(Button button) {
        BooleanSupplier ready = () -> !button.isDisabled();
        if (ready.getAsBoolean()) {
            return;
        }
        Object key = new Object();
        int[] pulses = {0};
        var timeline = new Timeline(new KeyFrame(Duration.millis(50), event -> {
            if (ready.getAsBoolean() || ++pulses[0] >= 140) {
                Platform.exitNestedEventLoop(key, null);
            }
        }));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
        Platform.enterNestedEventLoop(key);
        timeline.stop();
        check(ready.getAsBoolean(), "schedule proposal was approved for review within the timeout");
    }

    private static void smoke(Stage stage) {
        Parent root = stage.getScene().getRoot();
        @SuppressWarnings("unchecked")
        ComboBox<StackingMode> mode = (ComboBox<StackingMode>) root.lookup(".mode-picker");
        equal(StackingMode.FIFO, mode.getValue());
        equal(4L, mode.getItems().stream().filter(StackingMode::isLive).count());
        equal(3L, mode.getItems().stream().filter(StackingMode::isScheduled).count());
        check(mode.getItems().stream().allMatch(value -> value.isAvailable()
            && !value.toString().endsWith("(Coming Soon)")), "all seven modes are available");
        select(mode, StackingMode.SKILL_BASED);
        equal(StackingMode.SKILL_BASED, mode.getValue());
        select(mode, StackingMode.FIFO);
        equal(StackingMode.FIFO, mode.getValue());
        for (String player : List.of("A", "B", "C", "D")) {
            dialog("Add Player | Stack-N-Dink", pane -> {
                ((TextField) pane.lookup(".text-field")).setText(player);
                click(pane, "OK");
            }, () -> click(root, "+ Add Player"));
        }
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));
        click(court(root, 0), "Start Game");
        click(root, "Viewing Mode");
        equal(null, root.lookup(".queue-panel"));
        scoredResult(court(root, 0), "End Game", true);
        equal(List.of("A", "B", "C", "D"), paddles(root, 0).stream().sorted().toList());
        click(root, "Exit Viewing Mode");
        click(root, "Undo");
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));
        dialog("Cancel game", pane -> click(pane, "OK"), () -> click(court(root, 0), "Cancel Game"));
        check(button(court(root, 0), "Start Game") != null, "Cancel returns the court to Ready");

        root.lookupAll(".add-court-button").stream().map(Button.class::cast).findFirst().orElseThrow().fire();
        equal(2, root.lookupAll(".court-card").size());
        Node remove = root.lookupAll(".remove-court").stream()
            .filter(node -> "Remove Court 2".equals(node.getAccessibleText())).findFirst().orElseThrow();
        dialog("Remove Court 2", pane -> click(pane, "OK"), () -> ((Button) remove).fire());
        equal(1, root.lookupAll(".court-card").size());
        root.lookupAll(".add-court-button").stream().map(Button.class::cast).findFirst().orElseThrow().fire();

        select(mode, StackingMode.WIN_WIN_LOSE_LOSE);
        dialog("Add Players", pane -> {
            ((TextArea) pane.lookup(".text-area")).setText("E\nF\nG\nH\nI\nJ\nK\nL");
            click(pane, "OK");
        }, () -> click(root, "+ Add Player"));
        equal(4, paddles(root, 1).size());
        dialog("Player Options", pane -> dialog("Fix Pair", choices -> {
            ((TextField) choices.lookup(".text-field")).setText("b");
            ListView<?> list = (ListView<?>) choices.lookup(".list-view");
            equal(1, list.getItems().size());
            list.getSelectionModel().select(0);
            click(choices, "Fix Pair");
        }, () -> click(pane, "Fix Pair")), () -> openPaddle(root, "A"));
        check(paddles(root, 0).containsAll(List.of("A, fixed partner", "B, fixed partner")), "both paddles linked");
        dialog("Player Options", pane -> dialog("Fixed Pair", pair -> click(pair, "OK"),
            () -> click(pane, "Manage Fixed Pair")), () -> openPaddle(root, "A, fixed partner"));
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));

        for (int i = 0; i < 75; i++) {
            scoredResult(court(root, 0), "Finish Game", i == 0);
            if (i == 0) {
                containsLabel(root, "Pending\nwinners");
                containsLabel(root, "Pending\nlosers");
            }
        }
        click(root, "Viewing Mode");
        for (int i = 0; i < 75; i++) {
            scoredResult(court(root, 0), "Finish Game", false);
            equal(null, root.lookup(".queue-panel"));
        }
        for (int i = 0; i < 75; i++) {
            click(root, i % 2 == 0 ? "Exit Viewing Mode" : "Viewing Mode");
            scoredResult(court(root, 0), "Finish Game", false);
        }
        System.out.println("PASS: 75 organizer, 75 Viewing Mode, and 75 alternating-view WWLL finishes");

        select(mode, StackingMode.WINNER_STAYS);
        dialog("Winner Stays Win Limit", pane -> {
            ((TextField) pane.lookup(".text-field")).setText("2");
            click(pane, "OK");
        }, () -> click(root, "Win Limit"));
        var winningPair = paddles(root, 0).subList(0, 2);
        click(court(root, 0), "Start Game");
        click(root, "Viewing Mode");
        scoredResult(court(root, 0), "End Game", false);
        equal(winningPair, paddles(root, 0).subList(0, 2));
        click(root, "Exit Viewing Mode");
        click(court(root, 0), "Start Game");
        scoredResult(court(root, 0), "End Game", false);
        check(!winningPair.equals(paddles(root, 0).subList(0, 2)), "Win Limit rotates the retained pair");
        click(root, "History");
        Stage history = Window.getWindows().stream().filter(Stage.class::isInstance).map(Stage.class::cast)
            .filter(value -> "Stack-N-Dink Match History".equals(value.getTitle())).findFirst().orElseThrow();
        Parent historyRoot = history.getScene().getRoot();
        containsLabel(historyRoot, "Stacking mode: Winner Stays");
        containsLabel(historyRoot, "Stacking mode: Win-Win-Lose-Lose");
        containsLabel(historyRoot, "Score 11");
        click(root, "Undo");
        check(button(court(root, 0), "End Game") != null, "Undo restores the active match");
        System.out.println("PASS: startup, modes, registration, courts, pair controls, scores, win cap, history, and Undo");
    }

    private static void select(ComboBox<StackingMode> mode, StackingMode selection) {
        mode.getSelectionModel().select(selection);
    }

    private static Parent court(Parent root, int index) {
        root.applyCss();
        root.layout();
        return root.lookupAll(".court-card").stream().map(Parent.class::cast).toList().get(index);
    }

    private static List<String> paddles(Parent root, int index) {
        return court(root, index).lookupAll(".player-tile").stream().map(Node::getAccessibleText).toList();
    }

    private static void openPaddle(Parent root, String accessibleText) {
        Node paddle = root.lookupAll(".player-tile").stream()
            .filter(node -> accessibleText.equals(node.getAccessibleText())).findFirst().orElseThrow();
        paddle.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 2,
            false, false, false, false, false, false, false, false, false, true, null));
    }

    private static void scoredResult(Parent court, String action, boolean scored) {
        String number = court.lookupAll(".court-title").stream().map(Label.class::cast)
            .findFirst().orElseThrow().getText().replace("COURT ", "");
        dialog("End Game — Court " + number, pane -> {
            if (scored) {
                var fields = pane.lookupAll(".text-field").stream().map(TextField.class::cast).toList();
                fields.get(0).setText("7");
                fields.get(1).setText("11");
                click(pane, "Team A Wins");
                containsLabel(pane, "Enter nonnegative scores that agree with the winning team.");
                fields.get(0).setText("11");
                fields.get(1).setText("7");
            }
            click(pane, "Team A Wins");
        }, () -> click(court, action));
    }

    private static void dialog(String title, Consumer<DialogPane> interact, Runnable show) {
        var failure = new AtomicReference<Throwable>();
        Platform.runLater(() -> {
            var windows = Window.getWindows().stream().filter(Window::isShowing).filter(Stage.class::isInstance)
                .map(Stage.class::cast).filter(stage -> stage.getScene() != null
                    && stage.getScene().getRoot() instanceof DialogPane).toList();
            Stage dialog = windows.stream().filter(stage -> title.equals(stage.getTitle())).findFirst().orElse(null);
            try {
                check(dialog != null, "Dialog appeared: " + title + ", found " + windows.stream().map(Stage::getTitle).toList());
                DialogPane pane = (DialogPane) dialog.getScene().getRoot();
                pane.applyCss();
                pane.layout();
                interact.accept(pane);
            } catch (Throwable error) {
                failure.set(error);
                if (dialog != null) {
                    dialog.hide();
                } else if (!windows.isEmpty()) {
                    windows.getLast().hide();
                }
            }
        });
        show.run();
        if (failure.get() != null) {
            throw new AssertionError("Dialog smoke check failed for " + title, failure.get());
        }
    }

    private static void containsLabel(Parent root, String text) {
        root.applyCss();
        root.layout();
        check(root.lookupAll(".label").stream().map(Label.class::cast).anyMatch(label -> label.getText().contains(text)),
            "Expected text: " + text);
    }

    private static Button button(Parent parent, String text) {
        if (parent instanceof DialogPane pane) {
            var footer = pane.getButtonTypes().stream().filter(type -> text.equals(type.getText())).map(pane::lookupButton)
                .map(Button.class::cast).findFirst();
            if (footer.isPresent()) {
                return footer.get();
            }
        }
        return parent.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    private static void click(Parent parent, String text) {
        Button button = button(parent, text);
        check(!button.isDisabled(), "Enabled button: " + text);
        button.fire();
    }

    private static void check(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
