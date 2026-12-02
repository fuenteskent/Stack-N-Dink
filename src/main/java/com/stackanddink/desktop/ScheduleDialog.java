package com.stackanddink.desktop;

import com.stackanddink.core.DoublesTeam;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.SchedulePlan;
import com.stackanddink.core.ScheduleRules;
import com.stackanddink.core.ScheduleSearch;
import com.stackanddink.core.StackingMode;
import com.stackanddink.core.model.Player;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.concurrent.Task;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** The organizer edits a proposal here. The session receives only the approved plan. */
final class ScheduleDialog {
    private record PlayerChoice(int number, Player player) {
        @Override public String toString() {
            return number + ". " + player.name();
        }
    }

    private final OpenPlaySession session;
    private final Dialog<ButtonType> dialog = new Dialog<>();
    private final ListView<PlayerChoice> players = new ListView<>();
    private final TeamPicker teams;
    private final ListView<Integer> courts = new ListView<>();
    private final ComboBox<SchedulePlan.Length> length = new ComboBox<>();
    private final TextField count = new TextField("2");
    private final TextArea targets = new TextArea();
    private final TextArea preview = output();
    private final Label status = new Label();
    private final Button generate = new Button("Generate Schedule");
    private final Button shorter = new Button("Find Shorter Plan");
    private final ButtonType approve = new ButtonType("Approve and Start", ButtonBar.ButtonData.OK_DONE);
    private final List<SchedulePlan.PlayedRound> completed;
    private final long revision;
    private final VBox inputs;
    private SchedulePlan proposal;
    private Task<ScheduleSearch.Result> worker;
    private boolean closing;

    static void open(Window owner, OpenPlaySession session, boolean replan, Consumer<Runnable> command) {
        var setup = new ScheduleDialog(owner, session, replan);
        setup.dialog.showAndWait().filter(setup.approve::equals).ifPresent(button ->
            command.accept(() -> session.approveSchedule(setup.revision, setup.proposal, replan)));
    }

    private ScheduleDialog(Window owner, OpenPlaySession session, boolean replan) {
        this.session = session;
        completed = replan ? session.scheduleHistoryForReplan() : List.of();
        revision = session.snapshot().revision();
        dialog.initOwner(owner);
        dialog.setTitle(replan ? "Replan Remaining Schedule" : "Generate Schedule");
        boolean fixed = session.snapshot().mode() == StackingMode.ROUND_ROBIN;
        dialog.setHeaderText(replan ? "Review and replace the remaining rounds" : session.snapshot().mode().toString());
        dialog.setResizable(true);
        var roster = session.getPlayers();
        teams = fixed ? new TeamPicker(roster, replan ? session.scheduleProgress().orElseThrow().plan().request().teams()
            : List.of(), this::clearPreview) : null;
        for (int index = 0; index < roster.size(); index++) {
            players.getItems().add(new PlayerChoice(index + 1, roster.get(index)));
        }
        players.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        players.setAccessibleText("Participating players");
        players.setPrefHeight(104);
        courts.getItems().setAll(session.availableScheduledCourts());
        courts.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        courts.setAccessibleText("Courts for the schedule");
        courts.setPrefHeight(104);
        length.getItems().setAll(SchedulePlan.Length.values());
        length.setValue(SchedulePlan.Length.MATCHES);
        length.setAccessibleText("Schedule length unit");
        count.setAccessibleText("Requested schedule length");
        count.setPrefColumnCount(6);
        targets.setPromptText("Example: 5 2 3");
        targets.setPrefRowCount(2);
        targets.setAccessibleText("Checkpoint targets");
        List<UUID> previousRoster = replan ? session.scheduleProgress().orElseThrow().plan().request().roster()
            : roster.stream().map(Player::id).toList();
        for (int i = 0; i < players.getItems().size(); i++) {
            if (previousRoster.contains(players.getItems().get(i).player().id())) {
                players.getSelectionModel().select(i);
            }
        }
        if (replan) {
            var progress = session.scheduleProgress().orElseThrow();
            count.setText(Integer.toString(progress.plan().rounds().subList(progress.currentRound(),
                progress.plan().rounds().size()).stream().mapToInt(round -> round.fixtures().size()).sum()));
            progress.plan().request().courts().forEach(court -> courts.getSelectionModel().select(court));
        } else {
            courts.getSelectionModel().selectFirst();
        }
        var playerInput = fixed ? teams : new VBox(4, new Label("Participants (Ctrl-click to select)"), players);
        HBox.setHgrow(playerInput, Priority.ALWAYS);
        var courtInput = new VBox(4, new Label("Courts (Ctrl-click to select)"), courts);
        inputs = new VBox(6, new HBox(12, playerInput, courtInput), new HBox(8, length, count),
            new Label("Optional checkpoints, one line each: round minimum maximum"), targets);
        status.setWrapText(true);
        shorter.setDisable(true);
        generate.setOnAction(event -> generate(false));
        shorter.setOnAction(event -> generate(true));
        var note = new Label("Approval releases current unstarted lineups. Held courts stay held.");
        note.setWrapText(true);
        var content = new VBox(8, inputs, new HBox(8, generate, shorter), status, preview, note);
        VBox.setVgrow(preview, Priority.ALWAYS);
        var scroll = new javafx.scene.control.ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(fixed ? 560 : 475);
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().addAll(approve, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(approve).setDisable(true);
        dialog.setOnHidden(event -> {
            closing = true;
            if (worker != null) {
                worker.cancel(true);
            }
        });
        players.getSelectionModel().getSelectedIndices().addListener(
            (javafx.collections.ListChangeListener<Integer>) change -> clearPreview());
        courts.getSelectionModel().getSelectedIndices().addListener(
            (javafx.collections.ListChangeListener<Integer>) change -> clearPreview());
        length.valueProperty().addListener((property, old, next) -> clearPreview());
        count.textProperty().addListener((property, old, next) -> clearPreview());
        targets.textProperty().addListener((property, old, next) -> clearPreview());
    }

    private void clearPreview() {
        proposal = null;
        preview.clear();
        status.setText("");
        shorter.setDisable(true);
        dialog.getDialogPane().lookupButton(approve).setDisable(true);
    }

    private SchedulePlan.Request request() {
        var checkpoints = new HashMap<Integer, SchedulePlan.Target>();
        targets.getText().lines().filter(line -> !line.isBlank()).forEach(line -> {
            var values = line.strip().split("\\s+");
            if (values.length != 3) {
                throw new IllegalArgumentException("Enter a round, minimum and maximum on each checkpoint line.");
            }
            if (checkpoints.putIfAbsent(Integer.parseInt(values[0]), new SchedulePlan.Target(
                Integer.parseInt(values[1]), Integer.parseInt(values[2]))) != null) {
                throw new IllegalArgumentException("Enter one target per checkpoint round.");
            }
        });
        var roster = teams == null
            ? players.getSelectionModel().getSelectedItems().stream().map(choice -> choice.player().id()).toList() : List.<UUID>of();
        return new SchedulePlan.Request(roster, teams == null ? List.of() : teams.selectedTeams(),
            courts.getSelectionModel().getSelectedItems(),
            length.getValue(), Integer.parseInt(count.getText().strip()), checkpoints);
    }

    private void generate(boolean alternative) {
        clearPreview();
        SchedulePlan.Request requested;
        try {
            requested = request();
        } catch (NumberFormatException error) {
            status.setText("Enter whole numbers for the length and checkpoint fields.");
            return;
        } catch (IllegalArgumentException error) {
            status.setText(error.getMessage());
            return;
        }
        inputs.setDisable(true);
        generate.setDisable(true);
        status.setText(alternative ? "Searching shorter plans..." : "Generating the schedule...");
        worker = new Task<>() {
            @Override protected ScheduleSearch.Result call() {
                var limits = ScheduleSearch.Limits.interactive(this::isCancelled);
                if (!alternative) {
                    return ScheduleSearch.generate(requested, completed, limits);
                }
                int firstCheckpoint = requested.targets().keySet().stream().mapToInt(Integer::intValue).max().orElse(1);
                boolean exhausted = false;
                int count = requested.count();
                var candidates = List.of(count - 1, count - 2, count - 3, count / 2, 3, firstCheckpoint)
                    .stream().filter(next -> next >= firstCheckpoint && next < count).distinct()
                    .sorted(Comparator.reverseOrder()).toList();
                for (int next : candidates) {
                    var shorterRequest = new SchedulePlan.Request(requested.players(), requested.teams(), requested.courts(),
                        requested.length(), next, requested.targets());
                    var attempt = ScheduleSearch.generate(shorterRequest, completed, limits);
                    if (attempt.status() == ScheduleSearch.Status.FOUND || isCancelled()) {
                        return attempt;
                    }
                    exhausted |= attempt.status() == ScheduleSearch.Status.EXHAUSTED;
                }
                return new ScheduleSearch.Result(exhausted ? ScheduleSearch.Status.EXHAUSTED : ScheduleSearch.Status.INFEASIBLE,
                    null, exhausted ? "No shorter proposal was found within the search budget."
                        : "None of the shorter lengths tried can meet these constraints. Try another length or court selection.", 0);
            }
        };
        worker.setOnSucceeded(event -> {
            if (!closing) {
                generationFinished(worker.getValue());
            }
        });
        worker.setOnFailed(event -> {
            if (!closing) {
                status.setText("Generation failed: " + worker.getException().getMessage());
                inputs.setDisable(false);
                generate.setDisable(false);
            }
        });
        var thread = new Thread(worker, "schedule-generation");
        thread.setDaemon(true);
        thread.start();
    }

    private void generationFinished(ScheduleSearch.Result result) {
        inputs.setDisable(false);
        generate.setDisable(false);
        if (result.plan() != null) {
            count.setText(Integer.toString(result.plan().request().count()));
            proposal = result.plan();
            preview.setText(describe(session, proposal, completed, null));
            preview.positionCaret(0);
            dialog.getDialogPane().lookupButton(approve).setDisable(false);
        } else {
            shorter.setDisable(Integer.parseInt(count.getText().strip()) < 2);
        }
        status.setText(result.detail());
    }

    static void showProgress(Window owner, OpenPlaySession session) {
        var progress = session.scheduleProgress().orElseThrow();
        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(owner);
        dialog.setTitle("Scheduled Fixtures");
        dialog.setHeaderText(progress.finished() ? "Schedule complete" : "Round " + (progress.played().size() + 1));
        dialog.setResizable(true);
        var output = output();
        int prefix = progress.played().size() - progress.currentRound();
        output.setText(describe(session, progress.plan(), progress.played().subList(0, prefix), progress));
        output.positionCaret(0);
        dialog.getDialogPane().setContent(output);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private static String describe(OpenPlaySession session, SchedulePlan plan, List<SchedulePlan.PlayedRound> prefix,
                                   OpenPlaySession.ScheduleProgress progress) {
        Map<UUID, String> names = session.getPlayers().stream().collect(Collectors.toMap(Player::id, Player::name));
        session.getMatchHistory().forEach(result -> result.match().players()
            .forEach(player -> names.putIfAbsent(player.id(), player.name())));
        StringBuilder text = new StringBuilder();
        text.append(plan.matches()).append(" matches in ").append(plan.rounds().size()).append(" rounds\n");
        var report = ScheduleRules.validate(plan, prefix);
        text.append(plan.request().fixed() ? "Unique matchups verified within each cycle\n" : "Unique partnerships verified\n");
        text.append("Maximum consecutive play/rest: ").append(report.maxPlay()).append('/').append(report.maxRest())
            .append('\n');
        for (int index = 0; index < prefix.size(); index++) {
            appendRound(text, index + 1, prefix.get(index).round(), prefix.get(index).request(), names, progress);
        }
        for (int index = 0; index < plan.rounds().size(); index++) {
            appendRound(text, prefix.size() + index + 1, plan.rounds().get(index), plan.request(), names, progress);
        }
        for (var check : report.checkpoints()) {
            text.append("\nCheckpoint round ").append(prefix.size() + check.round()).append(" (").append(check.matches())
                .append(" matches in this plan) · ideal ").append(check.idealMinimum()).append('–').append(check.idealMaximum());
            var target = plan.request().targets().get(check.round());
            if (target != null) {
                text.append(" · requested ").append(target.minimum()).append('–').append(target.maximum());
            }
            text.append(check.balanced() ? "\n" : " · deviation\n");
            check.games().forEach((entrant, games) -> text.append(names(entrant, names)).append(": ").append(games).append('\n'));
        }
        if (plan.request().fixed()) {
            appendTeamSchedules(text, plan, prefix, names, progress);
        }
        return text.toString();
    }

    private static void appendRound(StringBuilder text, int number, SchedulePlan.Round round, SchedulePlan.Request request,
                                    Map<UUID, String> names, OpenPlaySession.ScheduleProgress progress) {
        text.append("\nRound ").append(number).append('\n');
        for (var fixture : round.fixtures()) {
            text.append("Court ").append(fixture.court()).append(" · ").append(names(fixture.top().players(), names))
                .append(" vs ").append(names(fixture.bottom().players(), names));
            if (fixture.cycle() > 0) {
                text.append(" · cycle ").append(fixture.cycle());
            }
            if (progress != null && progress.results().containsKey(fixture.id())) {
                text.append(" · Team ").append(progress.results().get(fixture.id()).winner()).append(" won");
            }
            text.append('\n');
        }
        var idle = new ArrayList<>(request.courts());
        round.fixtures().forEach(fixture -> idle.remove(Integer.valueOf(fixture.court())));
        if (!idle.isEmpty()) {
            text.append("Idle courts ").append(idle).append('\n');
        }
        if (request.fixed()) {
            var resting = new ArrayList<>(request.teams());
            round.fixtures().forEach(fixture -> {
                resting.remove(fixture.top());
                resting.remove(fixture.bottom());
            });
            if (!resting.isEmpty()) {
                text.append("Resting teams · ").append(resting.stream().map(team -> names(team.players(), names))
                    .collect(Collectors.joining(", "))).append('\n');
            }
        }
    }

    private static void appendTeamSchedules(StringBuilder text, SchedulePlan plan, List<SchedulePlan.PlayedRound> prefix,
                                            Map<UUID, String> names, OpenPlaySession.ScheduleProgress progress) {
        text.append("\nTeam schedules\n");
        var rounds = new ArrayList<>(prefix.stream().map(SchedulePlan.PlayedRound::round).toList());
        rounds.addAll(plan.rounds());
        for (DoublesTeam team : plan.request().teams()) {
            text.append(names(team.players(), names)).append('\n');
            int games = 0;
            var upcoming = new ArrayList<String>();
            for (int round = 0; round < rounds.size(); round++) {
                for (var fixture : rounds.get(round).fixtures()) {
                    if (!team.equals(fixture.top()) && !team.equals(fixture.bottom())) {
                        continue;
                    }
                    if (round < prefix.size() || (progress != null && progress.results().containsKey(fixture.id()))) {
                        games++;
                    } else {
                        var opponent = team.equals(fixture.top()) ? fixture.bottom() : fixture.top();
                        upcoming.add("Round " + (round + 1) + ", Court " + fixture.court()
                            + " vs " + names(opponent.players(), names));
                    }
                }
            }
            text.append("  ").append(games).append(" completed\n");
            upcoming.forEach(match -> text.append("  ").append(match).append('\n'));
        }
    }

    static String names(List<UUID> ids, Map<UUID, String> names) {
        return ids.stream().map(id -> names.getOrDefault(id, id.toString())).collect(Collectors.joining(" / "));
    }

    static TextArea output() {
        var output = new TextArea();
        output.setEditable(false);
        output.setWrapText(true);
        output.setPrefColumnCount(58);
        output.setPrefRowCount(12);
        return output;
    }
}
