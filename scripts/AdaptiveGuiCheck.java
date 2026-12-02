import com.stackanddink.desktop.StackAndDinkApp;
import com.stackanddink.core.StackingMode;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.application.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.stage.*;

class AdaptiveGuiCheck {
    static int exitCode = 1;
    public static void main(String[] args) {
        Application.launch(Runner.class, args);
        System.exit(exitCode);
    }
    public static class Runner extends Application {
        public void start(Stage stage) {
            new StackAndDinkApp().start(stage);
            Platform.runLater(() -> {
                try {
                    Parent root = stage.getScene().getRoot();
                    @SuppressWarnings("unchecked")
                    var mode = (ComboBox<StackingMode>) root.lookup(".mode-picker");
                    mode.getSelectionModel().select(StackingMode.SKILL_BASED);
                    add(root, "Known", "6.125", true);
                    add(root, "Blank", "", false);
                    add(root, "Unrated", "NR", false);
                    add(root, "Fourth", "3.4", false);
                    require(root.lookupAll(".player-tile").size() == 4, "M6 auto-filled court");
                    require(root.lookupAll(".player-tile").stream().noneMatch(tile -> tile.getAccessibleText().contains("6.125")),
                        "paddle exposed skill");
                    dialog("Player Options", pane -> dialog("Private Skill Estimate", editor -> {
                        var estimate = field(editor, "Private skill estimate");
                        require(estimate.getText().equals("6.125"), "private estimate not displayed");
                        estimate.setText("5.75");
                        click(editor, "OK");
                    }, () -> click(pane, "Edit Private Skill")), () -> openOptions(root, "Known"));
                    click(root, "Start Game");
                    click(root, "Viewing Mode");
                    require(root.lookup(".queue-panel") == null, "viewing mode exposes organizer queue");
                    openOptions(root, "Known");
                    require(Window.getWindows().stream().filter(Window::isShowing).count() == 1, "viewing mode opened player options");
                    dialog("End Game — Court 1", pane -> click(pane, "Team A Wins"), () -> click(root, "End Game"));
                    click(root, "Exit Viewing Mode");
                    click(root, "Undo");
                    require(button(root, "End Game") != null, "undo should restore active match");
                    System.out.println("PASS: synthetic registration with known, blank and NR skill; invalid value; private edit; Viewing Mode, finish and Undo");
                    exitCode = 0;
                } catch (Throwable failure) {
                    failure.printStackTrace();
                } finally {
                    Platform.exit();
                }
            });
        }
    }

    static void add(Parent root, String name, String estimate, boolean invalidFirst) {
        dialog("Add Player", pane -> {
            field(pane, "Player name").setText(name);
            if (invalidFirst) {
                field(pane, "Private skill estimate").setText("NaN");
                click(pane, "OK");
                require(pane.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l && l.getText().contains("2.0 to 7.0")), "missing range error");
            }
            field(pane, "Private skill estimate").setText(estimate);
            click(pane, "OK");
        }, () -> click(root, "+ Add Player"));
    }

    static TextField field(Parent root, String label) {
        return root.lookupAll(".text-field").stream().filter(n -> label.equals(n.getAccessibleText()))
            .map(TextField.class::cast).findFirst().orElseThrow();
    }

    static void openOptions(Parent root, String name) {
        root.lookupAll(".player-tile").stream().filter(n -> name.equals(n.getAccessibleText())).findFirst().orElseThrow()
            .fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 2,
                false, false, false, false, false, false, false, false, false, true, null));
    }

    static void dialog(String title, Consumer<DialogPane> action, Runnable open) {
        var error = new AtomicReference<Throwable>();
        Platform.runLater(() -> {
            var dialogs = Window.getWindows().stream().filter(Window::isShowing).filter(Stage.class::isInstance)
                .map(Stage.class::cast).filter(w -> w.getScene().getRoot() instanceof DialogPane).toList();
            Stage found = dialogs.stream().filter(w -> title.equals(w.getTitle())).findFirst().orElse(null);
            try {
                require(found != null, "missing dialog " + title);
                var pane = (DialogPane) found.getScene().getRoot();
                pane.applyCss();
                pane.layout();
                action.accept(pane);
            } catch (Throwable failure) {
                error.set(failure);
                if (found != null) found.hide();
                else if (!dialogs.isEmpty()) dialogs.getLast().hide();
            }
        });
        open.run();
        if (error.get() != null) throw new AssertionError(title, error.get());
    }

    static Button button(Parent parent, String label) {
        if (parent instanceof DialogPane pane) {
            return pane.getButtonTypes().stream().filter(type -> label.equals(type.getText()))
                .map(pane::lookupButton).map(Button.class::cast).findFirst().orElseThrow();
        }
        return parent.lookupAll(".button").stream().filter(n -> n instanceof Button b && label.equals(b.getText()))
            .map(Button.class::cast).findFirst().orElseThrow();
    }

    static void click(Parent root, String label) { button(root, label).fire(); }
    static void require(boolean pass, String error) { if (!pass) throw new AssertionError(error); }
}