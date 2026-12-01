import com.stackanddink.core.StackingMode;
import com.stackanddink.desktop.StackAndDinkApp;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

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
                    smoke(stage);
                    exitCode = 0;
                } catch (Throwable error) {
                    error.printStackTrace();
                } finally {
                    Platform.exit();
                }
            });
        }
    }

    private static void smoke(Stage stage) {
        Parent root = stage.getScene().getRoot();
        @SuppressWarnings("unchecked")
        ComboBox<StackingMode> mode = (ComboBox<StackingMode>) root.lookup(".mode-picker");
        equal(StackingMode.FIFO, mode.getValue());
        equal(3L, mode.getItems().stream().filter(StackingMode::isLive).count());
        equal(4L, mode.getItems().stream().filter(value -> value.toString().endsWith("(Coming Soon)")).count());
        select(mode, StackingMode.TOURNAMENT);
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
        equal(List.of("A", "B", "C", "D"), paddles(root, 0));
        click(root, "Exit Viewing Mode");
        click(root, "Undo");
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
            return pane.getButtonTypes().stream().filter(type -> text.equals(type.getText())).map(pane::lookupButton)
                .map(Button.class::cast).findFirst().orElseThrow();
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
