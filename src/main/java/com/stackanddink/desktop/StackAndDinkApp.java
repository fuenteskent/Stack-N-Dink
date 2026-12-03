package com.stackanddink.desktop;

import com.stackanddink.core.Match;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.OpenPlaySession.CourtSlot;
import com.stackanddink.core.OpenPlaySession.CourtView;
import com.stackanddink.core.OpenPlaySession.Location;
import com.stackanddink.core.OpenPlaySession.PendingPosition;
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
import java.util.Locale;
import java.util.Optional;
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
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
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
    private final Label eventStatus = new Label();
    private final Button undo = new Button("Undo");
    private final Button viewing = new Button("Viewing Mode");
    private final Button fillCourts = actionButton("Fill Courts", () -> runCommand(session::fillAvailableCourts));
    private final Button winLimit = actionButton("Win Limit", this::promptWinLimit);
    private final Button scheduleSetup = actionButton("Generate Schedule", this::openScheduleSetup);
    private final Button scheduleView = actionButton("View Schedule", this::viewScheduledPlay);
    private final Button endSchedule = actionButton("End Schedule", this::endScheduledPlay);
    private final Button assignTournament = actionButton("Assign Court",
        () -> TournamentDialog.chooseAssignment(this.stage, session, this::runCommand));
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
        Button reset = actionButton("Reset Session", this::confirmResetSession);
        reset.managedProperty().bind(reset.visibleProperty());
        undo.getStyleClass().add("outline-button");
        undo.managedProperty().bind(undo.visibleProperty());
        undo.setOnAction(event -> runCommand(session::undo));
        viewing.getStyleClass().add("outline-button");
        viewing.setOnAction(event -> {
            viewingMode = !viewingMode;
            reset.setVisible(!viewingMode);
            undo.setVisible(!viewingMode);
            modes.setVisible(!viewingMode);
            viewing.setText(viewingMode ? "Exit Viewing Mode" : "Viewing Mode");
            root.setBottom(viewingMode ? null : queuePanel);
            if (viewingMode) {
                root.getStyleClass().add("viewing-mode");
            } else {
                root.getStyleClass().remove("viewing-mode");
            }
            refresh();
        });

        HBox actions = new HBox(10, history, undo, reset, viewing);
        actions.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(brand, Priority.ALWAYS);
        HBox heading = new HBox(20, brand, actions);
        heading.setAlignment(Pos.CENTER_LEFT);

        modes.setAccessibleText("Stacking mode");
        modes.managedProperty().bind(modes.visibleProperty());
        modes.setTooltip(new Tooltip("Choose the stacking mode for upcoming games."));
        modes.getStyleClass().add("mode-picker");
        modes.setPrefWidth(360);
        modes.setMaxWidth(380);
        HBox.setHgrow(modes, Priority.NEVER);
        modes.setOnAction(event -> {
            StackingMode selected = modes.getValue();
            if (selected != null && selected != session.snapshot().mode()) {
                if (selected.isAvailable()) {
                    runCommand(() -> session.setStackingMode(selected));
                }
                modes.setValue(session.snapshot().mode());
            }
        });

        feedback.setWrapText(true);
        feedback.getStyleClass().add("court-footnote");
        feedback.managedProperty().bind(feedback.visibleProperty());
        feedback.visibleProperty().bind(feedback.textProperty().isNotEmpty());
        for (Button button : List.of(winLimit, scheduleSetup, scheduleView, endSchedule, assignTournament)) {
            button.managedProperty().bind(button.visibleProperty());
        }
        eventStatus.setWrapText(true);
        eventStatus.getStyleClass().add("court-footnote");
        eventStatus.visibleProperty().bind(eventStatus.textProperty().isNotEmpty());
        eventStatus.managedProperty().bind(eventStatus.visibleProperty());
        HBox modeControls = new HBox(10, modes, winLimit, scheduleSetup, scheduleView, assignTournament, endSchedule);
        VBox top = new VBox(10, heading, modeControls, eventStatus, feedback);
        top.getStyleClass().add("app-header");
        return top;
    }

    private void confirmResetSession() {
        var reset = new ButtonType("Reset Session", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        var dialog = new Alert(Alert.AlertType.CONFIRMATION,
            "Clear all players, courts, matches, schedules, and session history?", ButtonType.CANCEL, reset);
        dialog.initOwner(stage);
        dialog.setTitle("Reset Session");
        dialog.setHeaderText("Start a new session with one empty court?");
        ((Button) dialog.getDialogPane().lookupButton(reset)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        dialog.showAndWait().filter(reset::equals).ifPresent(choice -> runCommand(session::resetSession));
    }

    private VBox buildQueuePanel() {
        waitingCount.getStyleClass().add("section-heading");
        Button addPlayer = new Button("+ Add Player");
        addPlayer.getStyleClass().addAll("outline-button", "add-player-button");
        addPlayer.setOnAction(e -> promptAddPlayer());
        fillCourts.managedProperty().bind(fillCourts.visibleProperty());
        HBox header = new HBox(20, waitingCount, new Pane(), fillCourts, addPlayer);
        HBox.setHgrow(header.getChildren().get(1), Priority.ALWAYS);
        header.setAlignment(Pos.CENTER_LEFT);

        waitingRow.setAlignment(Pos.TOP_LEFT);
        waitingRow.setPadding(new Insets(12, 12, 10, 10));
        queueScroll.getStyleClass().add("queue-scroll");
        queueScroll.setFitToHeight(true);
        queueScroll.setFitToWidth(true);
        queueScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        queueScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        queueScroll.setPrefHeight(82);
        queueScroll.setMinHeight(82);
        queueScroll.setMaxHeight(82);

        Label help = new Label("Drop on a paddle to swap, or between paddles to insert. Double-click a waiting paddle for options.");
        help.getStyleClass().add("helper-note");
        VBox queuePanel = new VBox(8, header, queueScroll, help);
        queuePanel.setPadding(new Insets(16, 26, 14, 26));
        queuePanel.getStyleClass().add("queue-panel");
        return queuePanel;
    }

    private void promptAddPlayer() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Add Players");
        dialog.setHeaderText(adaptiveSkill()
            ? "Enter one player per line. Use Name - Rating for known skill, or leave it blank or enter NR."
            : "Enter one player name per line.");
        TextArea names = new TextArea();
        names.setAccessibleText("Player names");
        names.setPrefRowCount(5);
        var error = new Label();
        error.setWrapText(true);
        dialog.getDialogPane().setContent(new VBox(8, names, error));
        var add = new ButtonType("Add Players", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(add, ButtonType.CANCEL);
        var submit = dialog.getDialogPane().lookupButton(add);
        submit.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
            () -> names.getText().isBlank(), names.textProperty()));
        submit.addEventFilter(ActionEvent.ACTION, event -> {
            try {
                session.registerPlayerLines(names.getText());
                feedback.setText("");
                refresh();
            } catch (IllegalArgumentException invalid) {
                error.setText(invalid.getMessage());
                event.consume();
            }
        });
        dialog.setOnShown(event -> names.requestFocus());
        dialog.showAndWait();
    }

    private boolean adaptiveSkill() {
        return session.snapshot().mode() == StackingMode.SKILL_BASED;
    }

    private void promptPrivateSkill(Player player) {
        if (viewingMode) {
            return;
        }
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Private Skill Estimate");
        dialog.setHeaderText("Edit " + player.name());
        TextField estimate = new TextField();
        estimate.setAccessibleText("Private skill estimate");
        estimate.setPromptText("2.0 to 7.0");
        session.skillEstimate(player.id()).ifPresent(value -> estimate.setText(Double.toString(value)));
        var content = new VBox(8);
        var error = new Label();
        error.setWrapText(true);
        content.getChildren().addAll(new Label("Private skill estimate"), estimate, error);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                String input = estimate.getText().strip();
                session.setSkillEstimate(player.id(), Double.parseDouble(input));
                feedback.setText("");
                refresh();
            } catch (NumberFormatException invalid) {
                event.consume();
                error.setText("Enter a number from 2.0 to 7.0.");
            } catch (IllegalArgumentException invalid) {
                event.consume();
                error.setText(invalid.getMessage());
            }
        });
        dialog.showAndWait();
    }

    private void promptWinLimit() {
        TextInputDialog dialog = new TextInputDialog(Integer.toString(session.getWinnerStaysLimit()));
        dialog.initOwner(stage);
        dialog.setTitle("Winner Stays Win Limit");
        dialog.setHeaderText("Consecutive wins before both teams rotate");
        dialog.setContentText("Limit (0 for unlimited):");
        dialog.showAndWait().ifPresent(value -> runCommand(() -> {
            int limit;
            try {
                limit = Integer.parseInt(value.strip());
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Enter a whole number for the win limit.");
            }
            session.setWinnerStaysLimit(limit);
        }));
    }

    private void refresh() {
        Snapshot snapshot = session.snapshot();
        modes.setValue(snapshot.mode());
        undo.setDisable(!snapshot.canUndo());
        fillCourts.setVisible(snapshot.mode().isLive());
        winLimit.setVisible(!viewingMode && snapshot.mode() == StackingMode.WINNER_STAYS);
        refreshEventControls(snapshot.mode());
        if (!viewingMode) {
            refreshQueue(snapshot);
        }
        refreshCourts(snapshot);
        if (historyWindow != null && historyWindow.isShowing()) {
            refreshHistory();
        }
    }

    private void openScheduleSetup() {
        try {
            if (tournamentMode()) {
                TournamentDialog.open(stage, session, this::runCommand);
            } else {
                ScheduleDialog.open(stage, session, session.scheduledLineupsLocked(), this::runCommand);
            }
        } catch (IllegalArgumentException exception) {
            feedback.setText(exception.getMessage());
        }
    }

    private void refreshEventControls(StackingMode mode) {
        boolean tournament = mode == StackingMode.TOURNAMENT;
        boolean locked = session.scheduledLineupsLocked();
        scheduleSetup.setVisible(!viewingMode && mode.isScheduled() && (!tournament || !locked));
        scheduleSetup.setText(tournament ? "Set Up Tournament" : locked ? "Replan" : "Generate Schedule");
        scheduleView.setText(tournament ? "View Bracket" : "View Schedule");
        scheduleView.setVisible(session.scheduleProgress().isPresent() || session.tournamentProgress().isPresent());
        endSchedule.setText(tournament ? "End Tournament" : "End Schedule");
        endSchedule.setVisible(!viewingMode && locked);
        assignTournament.setVisible(!viewingMode && tournament && locked && !session.tournamentAssignableGames().isEmpty()
            && !session.tournamentAssignableCourts().isEmpty());
        String scheduleStatus = session.scheduleProgress().map(progress -> progress.finished() ? "Schedule complete"
            : "Round " + (progress.played().size() + 1) + " · " + progress.results().size()
                + (progress.results().size() == 1 ? " match complete" : " matches complete")).orElse("");
        String status = session.tournamentProgress().map(progress -> progress.champion()
            .map(team -> "Champion · " + TournamentDialog.name(team, TournamentDialog.nameMap(session)))
            .orElse(progress.results().size() + " of " + (progress.bracket().teams().size() - 1) + " matches complete"))
            .orElse(scheduleStatus);
        eventStatus.setText(status);
    }

    private boolean tournamentMode() {
        return session.snapshot().mode() == StackingMode.TOURNAMENT;
    }

    private void viewScheduledPlay() {
        if (tournamentMode()) {
            TournamentDialog.showProgress(stage, session);
        } else {
            ScheduleDialog.showProgress(stage, session);
        }
    }

    private void endScheduledPlay() {
        String event = tournamentMode() ? "Tournament" : "Schedule";
        if (confirm("End " + event, "Release the remaining fixtures and keep completed games?")) {
            runCommand(session::endScheduledPlay);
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
            VBox tile = playerTile(player);
            wireDrag(tile, player, position, snapshot.revision());
            wirePositionDrop(tile, position);
            wireOptions(tile, player, true);
            waitingRow.getChildren().add(tile);
        }
        StackPane tail = queueGap(players.size());
        HBox.setHgrow(tail, Priority.ALWAYS);
        List<Player> pending = session.getPendingPlayers();
        boolean isEmpty = players.isEmpty() && pending.isEmpty();
        double targetQueueHeight = isEmpty ? 82 : 166;
        queueScroll.setPrefHeight(targetQueueHeight);
        queueScroll.setMinHeight(targetQueueHeight);
        queueScroll.setMaxHeight(targetQueueHeight);
       if (players.isEmpty() && pending.isEmpty()) {
            Label empty = new Label("No players waiting");
            empty.getStyleClass().add("empty-queue-message");
            empty.setStyle("-fx-text-fill: #40533f; -fx-font-size: 15px; -fx-font-weight: bold;");
            empty.setMouseTransparent(true);
            StackPane.setAlignment(empty, Pos.CENTER);
            tail.getChildren().add(empty);
        }
        waitingRow.getChildren().add(tail);
        for (int i = 0; i < pending.size(); i++) {
            if (i % 2 == 0) {
                Label label = new Label(i == 0 ? "Pending\nwinners" : "Pending\nlosers");
                label.getStyleClass().add("helper-note");
                label.setMinWidth(64);
                waitingRow.getChildren().add(label);
            }
            Player player = pending.get(i);
            PendingPosition position = new PendingPosition(i);
            VBox tile = playerTile(player);
            wireDrag(tile, player, position, snapshot.revision());
            wirePositionDrop(tile, position);
            wireOptions(tile, player, true);
            waitingRow.getChildren().add(tile);
        }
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
            boolean occupied = court.slots().stream().anyMatch(Optional::isPresent);
            remove.setDisable((occupied && !wwll()) || session.courtReservedForEvent(number));
            remove.setOnAction(event -> {
                String question = occupied ? "Remove this court and return its players to the waiting queue?"
                    : "Remove this empty court from the session?";
                if (confirm("Remove Court " + number, question)) {
                    runCommand(() -> {
                        if (!session.removeCourt(number)) {
                            throw new IllegalArgumentException("That court cannot be removed in its current state.");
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
        boolean planned = session.snapshot().mode().isScheduled();
        court.activeMatch().ifPresent(match ->
            footer.getChildren().add(actionButton("Finish Game", () -> showEndGame(match))));
        if (court.autofillPaused() && !viewingMode && court.status() != Status.PLAYING) {
            footer.getChildren().add(actionButton("Resume Autofill", () -> runCommand(() -> session.resumeAutofill(number))));
        }
        if (footer.getChildren().isEmpty()) {
            Label note = new Label(planned && session.fixtureOnCourt(number).isPresent()
                ? "Restore the fixture lineup to finish"
                : court.autofillPaused() ? "Autofill paused"
                : planned ? "Waiting for scheduled fixture" : "Waiting for players");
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
            Node occupant = player == null ? PaddleView.emptySlotArt() : playerTile(player);
            StackPane target = new StackPane(occupant);
            target.setPickOnBounds(true);
            target.getStyleClass().add("court-slot");
            target.setPrefSize(166, 117);
            target.relocate(index % 2 == 0 ? 87 : 337, index < 2 ? 20 : 156);
            if (!viewingMode) {
                wirePositionDrop(target, position);
                if (player != null) {
                    wireDrag(occupant, player, position, revision);
                }
            }
            if (!viewingMode && player != null) {
                wireOptions(occupant, player, true);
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

    private boolean wwll() {
        return modes.getValue() == StackingMode.WIN_WIN_LOSE_LOSE;
    }

    private VBox playerTile(Player player) {
        return PaddleView.playerTile(player, paddleColor(player), wwll() && session.getFixedPartner(player.id()).isPresent());
    }

    private void wireOptions(Node tile, Player player, boolean canRemove) {
        tile.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                && event.isStillSincePress() && drag == null) {
                showPlayerOptions(player, canRemove);
            }
        });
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

    private void showPlayerOptions(Player player, boolean canRemove) {
        if (viewingMode) {
            return;
        }
        ButtonType editSkill = new ButtonType("Edit Private Skill");
        ButtonType rename = new ButtonType("Rename Player");
        ButtonType remove = new ButtonType("Remove Player");
        ButtonType fix = new ButtonType("Fix Pair");
        ButtonType manage = new ButtonType("Manage Fixed Pair");
        ButtonType unfix = new ButtonType("Unfix Pair");
        Alert options = new Alert(Alert.AlertType.NONE, "Choose an action for " + player.name() + ".",
            rename);
        if (canRemove) {
            options.getButtonTypes().add(remove);
        }
        if (wwll()) {
            if (session.getFixedPartner(player.id()).isPresent()) {
                options.getButtonTypes().addAll(manage, unfix);
            } else {
                options.getButtonTypes().add(fix);
            }
        }
        if (adaptiveSkill()) {
            options.getButtonTypes().add(editSkill);
        }
        options.getButtonTypes().add(ButtonType.CANCEL);
        options.initOwner(stage);
        options.setTitle("Player Options");
        options.showAndWait().ifPresent(choice -> {
            if (choice == rename) {
                TextInputDialog prompt = new TextInputDialog(player.name());
                prompt.initOwner(stage);
                prompt.setTitle("Rename Player");
                prompt.setHeaderText("Enter the new player name");
                prompt.showAndWait().ifPresent(name -> runCommand(() -> session.renamePlayer(player.id(), name)));
            } else if (choice == remove && confirm("Remove Player", "Remove " + player.name() + " from this session?")) {
                runCommand(() -> session.removePlayer(player.id()));
            } else if (choice == editSkill) {
                promptPrivateSkill(player);
            } else if (choice == fix) {
                showFixPair(player);
            } else if (choice == manage || choice == unfix) {
                session.getFixedPartner(player.id()).flatMap(id ->
                    session.getPlayers().stream().filter(candidate -> candidate.id().equals(id)).findFirst())
                    .ifPresent(partner -> {
                        if (confirm("Fixed Pair", "Unfix " + player.name() + " and " + partner.name() + "?")) {
                            runCommand(() -> session.unfixPair(player.id()));
                        }
                    });
            }
        });
    }

    private void showFixPair(Player player) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Fix Pair");
        dialog.setHeaderText("Choose a fixed partner for " + player.name());
        TextField search = new TextField();
        search.setPromptText("Search player names");
        search.setAccessibleText("Search player names");
        ListView<Player> players = new ListView<>();
        players.setPrefHeight(230);
        players.setAccessibleText("Available partners");
        List<Player> choices = session.getPlayers().stream().filter(candidate -> !candidate.id().equals(player.id())
            && session.getFixedPartner(candidate.id()).isEmpty()).toList();
        players.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Player candidate, boolean empty) {
                super.updateItem(candidate, empty);
                if (empty || candidate == null) {
                    setText(null);
                } else {
                    boolean duplicate = choices.stream().filter(other -> other.name().equalsIgnoreCase(candidate.name()))
                        .limit(2).count() > 1;
                    setText(duplicate ? candidate.name() + " · " + candidate.id().toString().substring(0, 8)
                        : candidate.name());
                }
            }
        });
        players.getItems().setAll(choices);
        search.textProperty().addListener((property, old, next) -> {
            String query = next.strip().toLowerCase(Locale.ROOT);
            players.getSelectionModel().clearSelection();
            players.getItems().setAll(choices.stream()
                .filter(candidate -> candidate.name().toLowerCase(Locale.ROOT).contains(query)).toList());
        });
        ButtonType fix = new ButtonType("Fix Pair");
        dialog.getDialogPane().getButtonTypes().addAll(fix, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(fix).disableProperty().bind(
            players.getSelectionModel().selectedItemProperty().isNull());
        dialog.getDialogPane().setContent(new VBox(8, search, players));
        dialog.showAndWait().filter(fix::equals).ifPresent(choice ->
            runCommand(() -> session.fixPair(player.id(), players.getSelectionModel().getSelectedItem().id())));
    }

    private void showEndGame(Match match) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle("Finish Game — Court " + match.courtNumber());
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
                + score + "\nStacking mode: " + match.mode() + "\nMatch ID: " + match.id());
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
