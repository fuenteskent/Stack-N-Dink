package com.stackanddink.desktop;

import com.stackanddink.core.Match;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.OpenPlaySession.CourtSlot;
import com.stackanddink.core.OpenPlaySession.CourtView;
import com.stackanddink.core.OpenPlaySession.Location;
import com.stackanddink.core.OpenPlaySession.QueuePosition;
import com.stackanddink.core.OpenPlaySession.Snapshot;
import com.stackanddink.core.OpenPlaySession.Status;
import com.stackanddink.core.StackingMode;
import com.stackanddink.core.model.Player;

import java.net.URL;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.geometry.Bounds;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextField;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.DragEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

/** JavaFX organizer and viewing interfaces for one shared open-play session. */
public class StackAndDinkApp extends Application {
    private static final double COURT_CARD_WIDTH = 688;
    private static final double COURT_CARD_HEIGHT = 460;
    private static final double FIELD_WIDTH = 590;
    private static final double FIELD_HEIGHT = 292;
    private static final double DRAG_EDGE = 32;
    private static final double DRAG_SCROLL_PIXELS_PER_SECOND = 510;
    private static final PseudoClass DROP_TARGET = PseudoClass.getPseudoClass("drop-target");
    private static final DataFormat PADDLE = new DataFormat("application/x-stack-n-dink-paddle");
    private static final DateTimeFormatter HISTORY_TIME = DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault());

    private final OpenPlaySession session = OpenPlaySession.withInitialCourt();
    private final BorderPane root = new BorderPane();
    private final VBox courtsColumn = new VBox(24);
    private final HBox waitingRow = new HBox();
    private final ScrollPane courtsScroll = new ScrollPane(courtsColumn);
    private final ScrollPane queueScroll = new ScrollPane(waitingRow);
    private final Label waitingCount = new Label();
    private final Label feedback = new Label();
    private final Button undo = new Button("Undo");
    private final Button viewing = new Button("Viewing Mode");
    private final ComboBox<StackingMode> modes = new ComboBox<>(
        FXCollections.observableArrayList(StackingMode.values()));
    private final VBox historyRows = new VBox(10);
    private Stage stage;
    private Stage historyWindow;
    private VBox queuePanel;
    private DraggedPaddle drag;
    private boolean viewingMode;
    private int courtScrollDirection;
    private int queueScrollDirection;
    private long previousScrollPulse;
    private final AnimationTimer dragScroll = new AnimationTimer() {
        @Override
        public void handle(long now) {
            if (previousScrollPulse != 0) {
                double distance = DRAG_SCROLL_PIXELS_PER_SECOND
                    * Math.min(0.05, (now - previousScrollPulse) / 1_000_000_000.0);
                scrollOnDrag(courtsScroll, courtScrollDirection * distance, false);
                scrollOnDrag(queueScroll, queueScrollDirection * distance, true);
            }
            previousScrollPulse = now;
        }
    };

    private record DraggedPaddle(UUID id, Location source, long revision) {}

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        root.getStyleClass().add("app-root");

        VBox top = buildHeader();
        root.setTop(top);

        courtsColumn.setAlignment(Pos.TOP_CENTER);
        courtsColumn.setPadding(new Insets(16, 12, 24, 12));
        courtsColumn.getStyleClass().add("courts-column");

        courtsScroll.getStyleClass().add("courts-scroll");
        courtsScroll.setFitToWidth(true);
        courtsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        courtsScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        root.setCenter(courtsScroll);
        root.addEventFilter(DragEvent.DRAG_OVER, this::updateDragScroll);
        root.setOnDragExited(event -> {
            courtScrollDirection = 0;
            queueScrollDirection = 0;
        });

        queuePanel = buildQueuePanel();
        root.setBottom(queuePanel);
        refresh();

        Scene scene = new Scene(root, 1000, 870);
        URL stylesheet = getClass().getResource("/com/stackanddink/desktop/app.css");
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        } else {
            System.err.println("Warning: CSS not found in src/main/resources.");
        }

        stage.setTitle("Stack-N-Dink");
        stage.setMinWidth(820);
        stage.setMinHeight(690);
        stage.setScene(scene);
        stage.show();
    }

    private VBox buildHeader() {
        Label title = new Label("Stack-N-Dink");
        title.getStyleClass().add("app-title");
        Label subtitle = new Label("your courts, your rotation.");
        subtitle.getStyleClass().add("app-subtitle");
        VBox brand = new VBox(0, title, subtitle);

        Button history = actionButton("History", this::showHistory);
        undo.getStyleClass().add("outline-button");
        undo.setOnAction(event -> runCommand(session::undo));
        viewing.getStyleClass().add("outline-button");
        viewing.setOnAction(event -> {
            viewingMode = !viewingMode;
            viewing.setText(viewingMode ? "Exit Viewing Mode" : "Viewing Mode");
            root.setBottom(viewingMode ? null : queuePanel);
            if (viewingMode) {
                root.getStyleClass().add("viewing-mode");
            } else {
                root.getStyleClass().remove("viewing-mode");
            }
            refresh();
        });

        HBox actions = new HBox(10, history, undo, viewing);
        actions.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(brand, Priority.ALWAYS);
        HBox heading = new HBox(20, brand, actions);
        heading.setAlignment(Pos.CENTER_LEFT);

        modes.setAccessibleText("Stacking mode");
        modes.setTooltip(new Tooltip("Preview only. The selection does not change match rotation."));
        modes.getStyleClass().add("mode-picker");
        modes.setMaxWidth(Double.MAX_VALUE);
        modes.setOnAction(event -> {
            StackingMode selected = modes.getValue();
            if (selected != null && selected != session.snapshot().mode()) {
                runCommand(() -> session.setStackingMode(selected));
            }
        });

        feedback.setWrapText(true);
        feedback.getStyleClass().add("court-footnote");
        feedback.managedProperty().bind(feedback.visibleProperty());
        feedback.visibleProperty().bind(feedback.textProperty().isNotEmpty());
        Label modeNote = new Label("Stacking modes are previews. Completed players return to the back of the queue.");
        modeNote.getStyleClass().add("helper-note");
        VBox top = new VBox(10, heading, modes, modeNote, feedback);
        top.getStyleClass().add("app-header");
        return top;
    }

    private VBox buildQueuePanel() {
        waitingCount.getStyleClass().add("section-heading");
        Button addPlayer = new Button("+ Add Player");
        addPlayer.getStyleClass().addAll("outline-button", "add-player-button");
        addPlayer.setOnAction(e -> promptAddPlayer());
        HBox header = new HBox(20, waitingCount, new Pane(), addPlayer);
        HBox.setHgrow(header.getChildren().get(1), Priority.ALWAYS);
        header.setAlignment(Pos.CENTER_LEFT);

        waitingRow.setAlignment(Pos.TOP_LEFT);
        waitingRow.setPadding(new Insets(12, 12, 10, 10));
        queueScroll.getStyleClass().add("queue-scroll");
        queueScroll.setFitToHeight(true);
        queueScroll.setFitToWidth(true);
        queueScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        queueScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        queueScroll.setPrefHeight(166);
        queueScroll.setMinHeight(166);
        queueScroll.setMaxHeight(166);

        Label help = new Label("Drop on a paddle to swap, or between paddles to insert. Double-click a waiting paddle for options.");
        help.getStyleClass().add("helper-note");
        VBox queuePanel = new VBox(8, header, queueScroll, help);
        queuePanel.setPadding(new Insets(18, 26, 10, 26));
        queuePanel.getStyleClass().add("queue-panel");
        return queuePanel;
    }

    private void promptAddPlayer() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Add Player | Stack-N-Dink");
        dialog.setHeaderText("Register a player");
        dialog.setContentText("Player name:");
        dialog.initOwner(stage);
        dialog.showAndWait().ifPresent(name -> runCommand(() -> session.addPlayer(name)));
    }

    private void refresh() {
        Snapshot snapshot = session.snapshot();
        modes.setValue(snapshot.mode());
        undo.setDisable(!snapshot.canUndo());
        if (!viewingMode) {
            refreshQueue(snapshot);
        }
        refreshCourts(snapshot);
        if (historyWindow != null && historyWindow.isShowing()) {
            refreshHistory();
        }
    }

    private void refreshQueue(Snapshot snapshot) {
        List<Player> players = snapshot.waiting();
        waitingCount.setText("WAITING QUEUE (" + players.size() + ")");
        waitingRow.getChildren().clear();
        for (int i = 0; i < players.size(); i++) {
            waitingRow.getChildren().add(queueGap(i));
            Player player = players.get(i);
            QueuePosition position = new QueuePosition(i);
            VBox tile = PaddleView.playerTile(player, paddleColor(player));
            wireDrag(tile, player, position, snapshot.revision());
            wirePositionDrop(tile, position);
            tile.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                    && event.isStillSincePress() && drag == null) {
                    showPlayerOptions(player);
                }
            });
            waitingRow.getChildren().add(tile);
        }
        StackPane tail = queueGap(players.size());
        HBox.setHgrow(tail, Priority.ALWAYS);
        if (players.isEmpty()) {
            Label empty = new Label("No players waiting");
            empty.getStyleClass().add("empty-queue-message");
            empty.setMouseTransparent(true);
            tail.getChildren().add(empty);
        }
        waitingRow.getChildren().add(tail);
    }

    private StackPane queueGap(int index) {
        StackPane gap = new StackPane();
        gap.setMinWidth(16);
        gap.setPrefWidth(16);
        gap.setMaxWidth(Double.MAX_VALUE);
        gap.setMaxHeight(Double.MAX_VALUE);
        gap.setPickOnBounds(true);
        gap.getStyleClass().add("queue-gap");
        wireDrop(gap, paddle -> session.insertIntoQueue(paddle.revision(), paddle.id(), paddle.source(), index));
        return gap;
    }

    private void refreshCourts(Snapshot snapshot) {
        courtsColumn.getChildren().clear();
        for (CourtView court : snapshot.courts()) {
            courtsColumn.getChildren().add(buildCourtCard(court, snapshot.revision()));
        }
        if (!viewingMode) {
            Button addCourt = new Button("＋   Add Court");
            addCourt.getStyleClass().add("add-court-button");
            addCourt.setMinSize(COURT_CARD_WIDTH, 76);
            addCourt.setPrefSize(COURT_CARD_WIDTH, 76);
            addCourt.setMaxSize(COURT_CARD_WIDTH, 76);
            addCourt.setOnAction(event -> runCommand(session::addCourt));
            courtsColumn.getChildren().add(addCourt);
        }
        if (snapshot.courts().isEmpty()) {
            Label hint = new Label(viewingMode ? "No courts in this session."
                : "Create your first court to get started.");
            hint.getStyleClass().add("helper-note");
            courtsColumn.getChildren().addFirst(hint);
        }
    }

    private VBox buildCourtCard(CourtView court, long revision) {
        int number = court.court().number();
        Label name = new Label("COURT " + number);
        name.getStyleClass().add("court-title");
        Label status = new Label(court.status().name().replace('_', ' '));
        status.getStyleClass().add("court-status");

        Pane spacer = new Pane();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(12, name, spacer, status);
        header.setAlignment(Pos.CENTER_LEFT);

        if (!viewingMode) {
            Button remove = new Button("×");
            remove.getStyleClass().addAll("icon-button", "remove-court");
            remove.setAccessibleText("Remove Court " + number);
            remove.setTooltip(new Tooltip("Remove Court " + number));
            remove.setDisable(court.slots().stream().anyMatch(slot -> slot.isPresent()));
            remove.setOnAction(event -> {
                if (confirm("Remove Court " + number, "Remove this empty court from the session?")) {
                    runCommand(() -> {
                        if (!session.removeCourt(number)) {
                            throw new IllegalArgumentException("Only an existing empty court can be removed.");
                        }
                    });
                }
            });
            header.getChildren().add(remove);
        }

        HBox footer = new HBox(12);
        footer.setAlignment(Pos.CENTER);
        footer.getStyleClass().add("court-footer");
        footer.setMinHeight(42);
        footer.setPrefHeight(42);
        if (court.status() == Status.READY) {
            footer.getChildren().add(actionButton("Start Game", () -> runCommand(() -> session.startMatch(number))));
        }
        court.activeMatch().ifPresent(match -> {
            footer.getChildren().add(actionButton("End Game", () -> showEndGame(match)));
            if (!viewingMode) {
                footer.getChildren().add(actionButton("Cancel Game", () -> {
                    if (confirm("Cancel game", "Cancel without recording a result? The players will stay on court.")) {
                        runCommand(() -> session.cancelMatch(number, match.id()));
                    }
                }));
            }
        });
        if (court.autofillPaused() && !viewingMode && court.status() != Status.PLAYING) {
            footer.getChildren().add(actionButton("Resume Autofill", () -> runCommand(() -> session.resumeAutofill(number))));
        }
        if (footer.getChildren().isEmpty()) {
            Label note = new Label(court.autofillPaused() ? "Autofill paused" : "Waiting for players");
            note.getStyleClass().add("court-footnote");
            footer.getChildren().add(note);
        }

        VBox card = new VBox(15, header, buildCourtField(court, revision), footer);
        card.getStyleClass().add("court-card");
        card.setPadding(new Insets(20, 24, 18, 24));
        card.setMinSize(COURT_CARD_WIDTH, COURT_CARD_HEIGHT);
        card.setPrefSize(COURT_CARD_WIDTH, COURT_CARD_HEIGHT);
        card.setMaxSize(COURT_CARD_WIDTH, COURT_CARD_HEIGHT);
        card.setAlignment(Pos.TOP_CENTER);
        return card;
    }

    private Pane buildCourtField(CourtView court, long revision) {
        Pane field = new Pane();
        field.getStyleClass().add("court-field");
        field.setMinSize(FIELD_WIDTH, FIELD_HEIGHT);
        field.setPrefSize(FIELD_WIDTH, FIELD_HEIGHT);
        field.setMaxSize(FIELD_WIDTH, FIELD_HEIGHT);

        // A doubles court from the top: white lines, central net, four empty slots.
        Rectangle courtOutline = new Rectangle(24, 20, 542, 250);
        courtOutline.getStyleClass().add("court-outline");
        Line middle = new Line(295, 20, 295, 270);
        middle.getStyleClass().add("court-line");
        Line netCenter = new Line(24, 145, 566, 145);
        netCenter.getStyleClass().add("court-line");

        field.getChildren().addAll(courtOutline, middle, netCenter);
        // Decorative net grid across center of court.
        Rectangle netBg = new Rectangle(16, 135, 558, 22);
        netBg.getStyleClass().add("net-background");
        field.getChildren().add(netBg);
        for (int x = 18; x <= 572; x += 12) {
            Line thread = new Line(x, 135, x, 157);
            thread.getStyleClass().add("net-thread");
            field.getChildren().add(thread);
        }
        for (int y = 140; y <= 153; y += 7) {
            Line thread = new Line(16, y, 574, y);
            thread.getStyleClass().add("net-thread");
            field.getChildren().add(thread);
        }
        Rectangle leftPost = new Rectangle(10, 131, 8, 30);
        Rectangle rightPost = new Rectangle(572, 131, 8, 30);
        leftPost.getStyleClass().add("net-post");
        rightPost.getStyleClass().add("net-post");
        field.getChildren().addAll(leftPost, rightPost);

        for (int index = 0; index < OpenPlaySession.SLOT_COUNT; index++) {
            CourtSlot position = new CourtSlot(court.court().number(), index);
            Player player = court.slots().get(index).orElse(null);
            Node occupant = player == null ? PaddleView.emptySlotArt()
                : PaddleView.playerTile(player, paddleColor(player));
            StackPane target = new StackPane(occupant);
            target.setPickOnBounds(true);
            target.getStyleClass().add("court-slot");
            target.setPrefSize(166, 117);
            target.relocate(index % 2 == 0 ? 87 : 337, index < 2 ? 20 : 156);
            if (!viewingMode && court.status() != Status.PLAYING) {
                wirePositionDrop(target, position);
                if (player != null) {
                    wireDrag(occupant, player, position, revision);
                }
            }
            field.getChildren().add(target);
        }
        Label teamA = teamLabel("TEAM A", 43);
        Label teamB = teamLabel("TEAM B", 180);
        field.getChildren().addAll(teamA, teamB);
        return field;
    }

    private static Label teamLabel(String name, double y) {
        Label label = new Label(name);
        label.getStyleClass().add("team-label");
        label.relocate(34, y);
        label.setMouseTransparent(true);
        return label;
    }

    private static int paddleColor(Player player) {
        return Math.floorMod(player.id().hashCode(), 24);
    }

    private void wireDrag(Node node, Player player, Location position, long revision) {
        node.getStyleClass().add("draggable-paddle");
        node.setOnDragDetected(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                var board = node.startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.put(PADDLE, player.id().toString());
                if (board.setContent(content)) {
                    drag = new DraggedPaddle(player.id(), position, revision);
                    dragScroll.start();
                }
                event.consume();
            }
        });
        node.setOnDragDone(event -> finishDrag());
    }

    private void wirePositionDrop(Node node, Location target) {
        wireDrop(node, paddle -> session.movePlayer(paddle.revision(), paddle.id(), paddle.source(), target));
    }

    private void wireDrop(Node node, Consumer<DraggedPaddle> command) {
        node.setOnDragOver(event -> {
            if (isPaddleDrag(event)) {
                event.acceptTransferModes(TransferMode.MOVE);
                node.pseudoClassStateChanged(DROP_TARGET, true);
                event.consume();
            }
        });
        node.setOnDragExited(event -> node.pseudoClassStateChanged(DROP_TARGET, false));
        node.setOnDragDropped(event -> {
            if (!isPaddleDrag(event)) {
                return;
            }
            boolean completed = false;
            try {
                command.accept(drag);
                feedback.setText("");
                completed = true;
                Platform.runLater(this::refresh);
            } catch (IllegalArgumentException exception) {
                feedback.setText(exception.getMessage());
            }
            node.pseudoClassStateChanged(DROP_TARGET, false);
            finishDrag();
            event.setDropCompleted(completed);
            event.consume();
        });
    }

    private boolean isPaddleDrag(DragEvent event) {
        return drag != null && drag.id().toString().equals(event.getDragboard().getContent(PADDLE));
    }

    private void finishDrag() {
        drag = null;
        dragScroll.stop();
        courtScrollDirection = 0;
        queueScrollDirection = 0;
        previousScrollPulse = 0;
    }

    private void updateDragScroll(DragEvent event) {
        if (!isPaddleDrag(event)) {
            return;
        }
        int nextCourtDirection = dragEdge(courtsScroll, event, false);
        int nextQueueDirection = dragEdge(queueScroll, event, true);
        if (nextCourtDirection != courtScrollDirection) {
            scrollOnDrag(courtsScroll, nextCourtDirection * 16, false);
        }
        if (nextQueueDirection != queueScrollDirection) {
            scrollOnDrag(queueScroll, nextQueueDirection * 16, true);
        }
        courtScrollDirection = nextCourtDirection;
        queueScrollDirection = nextQueueDirection;
    }

    private static int dragEdge(ScrollPane pane, DragEvent event, boolean horizontal) {
        Node viewport = pane.lookup(".viewport");
        if (viewport == null || viewport.getScene() == null) {
            return 0;
        }
        Bounds bounds = viewport.localToScene(viewport.getBoundsInLocal());
        if (!bounds.contains(event.getSceneX(), event.getSceneY())) {
            return 0;
        }
        double position = horizontal ? event.getSceneX() : event.getSceneY();
        double leading = horizontal ? bounds.getMinX() : bounds.getMinY();
        double trailing = horizontal ? bounds.getMaxX() : bounds.getMaxY();
        if (position - leading < DRAG_EDGE) {
            return -1;
        }
        return trailing - position < DRAG_EDGE ? 1 : 0;
    }

    private static void scrollOnDrag(ScrollPane pane, double distance, boolean horizontal) {
        if (distance == 0) {
            return;
        }
        Bounds content = pane.getContent().getLayoutBounds();
        Bounds viewport = pane.getViewportBounds();
        double overflow = horizontal ? content.getWidth() - viewport.getWidth()
            : content.getHeight() - viewport.getHeight();
        if (overflow > 0) {
            double value = horizontal ? pane.getHvalue() : pane.getVvalue();
            double next = Math.max(0, Math.min(1, value + distance / overflow));
            if (horizontal) {
                pane.setHvalue(next);
            } else {
                pane.setVvalue(next);
            }
        }
    }

    private void showPlayerOptions(Player player) {
        ButtonType rename = new ButtonType("Rename Player");
        ButtonType remove = new ButtonType("Remove Player");
        Alert options = new Alert(Alert.AlertType.NONE, "Choose an action for " + player.name() + ".",
            rename, remove, ButtonType.CANCEL);
        options.initOwner(stage);
        options.setTitle("Player Options");
        options.showAndWait().ifPresent(choice -> {
            if (choice == rename) {
                TextInputDialog prompt = new TextInputDialog(player.name());
                prompt.initOwner(stage);
                prompt.setTitle("Rename Player");
                prompt.setHeaderText("Enter the new player name");
                prompt.showAndWait().ifPresent(name -> runCommand(() -> session.renameWaitingPlayer(player.id(), name)));
            } else if (choice == remove && confirm("Remove Player", "Remove " + player.name() + " from this session?")) {
                runCommand(() -> session.removeWaitingPlayer(player.id()));
            }
        });
    }

    private void showEndGame(Match match) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("End Game — Court " + match.courtNumber());
        dialog.setHeaderText("Choose the winning team");
        ButtonType aWins = new ButtonType("Team A Wins");
        ButtonType bWins = new ButtonType("Team B Wins");
        dialog.getDialogPane().getButtonTypes().addAll(aWins, bWins, ButtonType.CANCEL);

        TextField scoreA = new TextField();
        scoreA.setAccessibleText("Team A score");
        scoreA.setPromptText("Team A score");
        TextField scoreB = new TextField();
        scoreB.setAccessibleText("Team B score");
        scoreB.setPromptText("Team B score");
        Label error = new Label();
        error.setWrapText(true);
        VBox details = new VBox(8, new Label("Team A — " + names(match.team(Match.Team.A))),
            new Label("Team B — " + names(match.team(Match.Team.B))),
            new Label("Optional scores"), new HBox(8, scoreA, scoreB), error);
        dialog.getDialogPane().setContent(details);

        for (ButtonType button : List.of(aWins, bWins)) {
            dialog.getDialogPane().lookupButton(button).addEventFilter(ActionEvent.ACTION, event -> {
                try {
                    Match.Score score = scoreA.getText().isBlank() && scoreB.getText().isBlank() ? null
                        : new Match.Score(Integer.parseInt(scoreA.getText().strip()),
                            Integer.parseInt(scoreB.getText().strip()));
                    session.completeMatch(match.courtNumber(), match.id(),
                        button == aWins ? Match.Team.A : Match.Team.B, score);
                    refresh();
                } catch (NumberFormatException exception) {
                    error.setText("Enter whole numbers for both scores, or leave both blank.");
                    event.consume();
                } catch (IllegalArgumentException exception) {
                    error.setText(exception.getMessage());
                    event.consume();
                }
            });
        }
        dialog.showAndWait();
    }

    private void showHistory() {
        if (historyWindow == null) {
            historyWindow = new Stage();
            historyWindow.initOwner(stage);
            historyWindow.setTitle("Stack-N-Dink Match History");
            historyRows.setPadding(new Insets(16));
            ScrollPane scroll = new ScrollPane(historyRows);
            scroll.setFitToWidth(true);
            Scene scene = new Scene(scroll, 635, 460);
            scene.getStylesheets().setAll(root.getScene().getStylesheets());
            historyWindow.setScene(scene);
        }
        refreshHistory();
        historyWindow.show();
        historyWindow.toFront();
    }

    private void refreshHistory() {
        historyRows.getChildren().clear();
        List<Match.Result> results = session.getMatchHistory();
        if (results.isEmpty()) {
            historyRows.getChildren().add(new Label("No completed games yet."));
            return;
        }
        for (Match.Result result : results) {
            Match match = result.match();
            Label heading = new Label("Court " + match.courtNumber() + " · " + HISTORY_TIME.format(result.completedAt()));
            heading.getStyleClass().add("section-heading");
            String score = result.score().map(value -> " · Score " + value.teamA() + "–" + value.teamB()).orElse("");
            Label details = new Label("Team A — " + names(match.team(Match.Team.A))
                + "\nTeam B — " + names(match.team(Match.Team.B))
                + "\nWinner: Team " + result.winner() + " · Loser: Team " + result.winner().opponent()
                + score + "\nTemporary rotation · Selected preview: " + match.mode() + "\nMatch ID: " + match.id());
            details.setWrapText(true);
            historyRows.getChildren().add(new VBox(4, heading, details));
        }
    }

    private static String names(List<Player> players) {
        return players.stream().map(Player::name).collect(Collectors.joining(" / "));
    }

    private static Button actionButton(String caption, Runnable action) {
        Button button = new Button(caption);
        button.getStyleClass().add("outline-button");
        button.setOnAction(event -> action.run());
        return button;
    }

    private void runCommand(Runnable command) {
        try {
            command.run();
            feedback.setText("");
            refresh();
        } catch (IllegalArgumentException exception) {
            feedback.setText(exception.getMessage());
        }
    }

    private boolean confirm(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.CANCEL, ButtonType.OK);
        alert.initOwner(stage);
        alert.setTitle(title);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(choice -> choice == ButtonType.OK).isPresent();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
