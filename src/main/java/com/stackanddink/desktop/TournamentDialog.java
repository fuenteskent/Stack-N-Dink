package com.stackanddink.desktop;

import com.stackanddink.core.DoublesTeam;
import com.stackanddink.core.OpenPlaySession;
import com.stackanddink.core.TournamentBracket;
import com.stackanddink.core.model.Player;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

final class TournamentDialog {
    private record Slot(DoublesTeam team, String text) {
        @Override public String toString() { return text; }
    }

    private record OpeningFields(ComboBox<Slot> top, ComboBox<Slot> bottom) {}

    private record GameChoice(TournamentBracket.Game game, String text) {
        @Override public String toString() { return text; }
    }

    private record CourtChoice(int number) {
        @Override public String toString() { return "Court " + number; }
    }

    private final Dialog<ButtonType> dialog = new Dialog<>();
    private final ButtonType approve = new ButtonType("Approve and Start", ButtonBar.ButtonData.OK_DONE);
    private final TeamPicker picker;
    private final VBox manualSlots = new VBox(5);
    private final List<OpeningFields> fields = new ArrayList<>();
    private final TextArea preview = ScheduleDialog.output();
    private final Label status = new Label();
    private final OpenPlaySession session;
    private final long revision;
    private TournamentBracket bracket;

    static void open(Window owner, OpenPlaySession session, Consumer<Runnable> command) {
        var setup = new TournamentDialog(owner, session);
        setup.dialog.showAndWait().filter(setup.approve::equals).ifPresent(button ->
            command.accept(() -> session.approveTournament(setup.revision, setup.bracket)));
    }

    private TournamentDialog(Window owner, OpenPlaySession session) {
        this.session = session;
        revision = session.snapshot().revision();
        dialog.initOwner(owner);
        dialog.setTitle("Set Up Tournament");
        dialog.setHeaderText("Single-elimination bracket");
        dialog.setResizable(true);
        picker = new TeamPicker(session.getPlayers(), List.of(), this::resetDraw);
        var manual = button("Arrange Matchups", this::editManualDraw);
        var random = button("Preview Random Draw", this::randomDraw);
        status.setWrapText(true);
        var note = new Label("Approval locks these matchups and releases current unstarted lineups.");
        note.setWrapText(true);
        var content = new VBox(8, picker, new HBox(8, manual, random), manualSlots, status, preview, note);
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(555);
        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().addAll(approve, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(approve).setDisable(true);
    }

    private void resetDraw() {
        manualSlots.getChildren().clear();
        fields.clear();
        invalidatePreview();
    }

    private void invalidatePreview() {
        status.setText("");
        bracket = null;
        preview.clear();
        dialog.getDialogPane().lookupButton(approve).setDisable(true);
    }

    private void editManualDraw() {
        resetDraw();
        try {
            List<DoublesTeam> teams = picker.selectedTeams();
            var choices = new ArrayList<Slot>();
            choices.add(new Slot(null, "Bye"));
            teams.forEach(team -> choices.add(new Slot(team, picker.teamName(team))));
            int index = 1;
            for (var pair : TournamentBracket.openingSlots(teams)) {
                var top = slotBox(choices, pair.top(), "Opening game " + index + " top team");
                var bottom = slotBox(choices, pair.bottom(), "Opening game " + index + " bottom team");
                fields.add(new OpeningFields(top, bottom));
                manualSlots.getChildren().add(new HBox(6, new Label("Game " + index++), top, new Label("vs"), bottom));
            }
            manualSlots.getChildren().add(button("Preview Manual Draw", () -> {
                try {
                    var openings = fields.stream().map(field -> new TournamentBracket.Opening(
                        field.top().getValue().team(), field.bottom().getValue().team())).toList();
                    showPreview(TournamentBracket.manual(teams, openings));
                } catch (IllegalArgumentException error) {
                    status.setText(error.getMessage());
                }
            }));
        } catch (IllegalArgumentException error) {
            status.setText(error.getMessage());
        }
    }

    private ComboBox<Slot> slotBox(List<Slot> choices, DoublesTeam selected, String accessibilityLabel) {
        var choice = new ComboBox<Slot>();
        choice.getItems().setAll(choices);
        choice.setValue(choices.stream().filter(slot -> java.util.Objects.equals(slot.team(), selected))
            .findFirst().orElseThrow());
        choice.setAccessibleText(accessibilityLabel);
        choice.setPrefWidth(200);
        choice.valueProperty().addListener((property, old, value) -> invalidatePreview());
        return choice;
    }

    private void randomDraw() {
        resetDraw();
        try {
            showPreview(TournamentBracket.random(picker.selectedTeams(), RandomGenerator.getDefault()));
        } catch (IllegalArgumentException error) {
            status.setText(error.getMessage());
        }
    }

    private void showPreview(TournamentBracket proposal) {
        bracket = proposal;
        preview.setText(describe(proposal.games(Map.of()), nameMap(session), Map.of(), Map.of()));
        preview.positionCaret(0);
        status.setText(proposal.teams().size() + " teams · " + (proposal.teams().size() - 1) + " elimination matches");
        dialog.getDialogPane().lookupButton(approve).setDisable(false);
    }

    static void showProgress(Window owner, OpenPlaySession session) {
        var progress = session.tournamentProgress().orElseThrow();
        var names = nameMap(session);
        var assignments = new HashMap<UUID, String>();
        session.snapshot().courts().forEach(court -> session.fixtureOnCourt(court.court().number())
            .ifPresent(fixture -> assignments.put(fixture, "Court " + court.court().number()
                + (court.activeMatch().isPresent() ? " · Playing" : " · Ready"))));
        var output = ScheduleDialog.output();
        output.setText(describe(progress.games(), names, assignments, progress.results()));
        output.positionCaret(0);
        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(owner);
        dialog.setTitle("Tournament Bracket");
        dialog.setHeaderText(progress.champion().map(team -> "Champion · " + name(team, names)).orElse("Tournament in progress"));
        dialog.setResizable(true);
        dialog.getDialogPane().setContent(output);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    static void chooseAssignment(Window owner, OpenPlaySession session, Consumer<Runnable> command) {
        long revision = session.snapshot().revision();
        var names = nameMap(session);
        var fixtures = new ComboBox<GameChoice>();
        fixtures.setPromptText("Ready matchup");
        fixtures.getItems().setAll(session.tournamentAssignableGames().stream().map(game -> new GameChoice(game,
            "Round " + game.round() + " · " + name(game.top(), names) + " vs " + name(game.bottom(), names))).toList());
        var courts = new ComboBox<CourtChoice>();
        courts.setPromptText("Eligible court");
        courts.getItems().setAll(session.tournamentAssignableCourts().stream().map(CourtChoice::new).toList());
        var dialog = new Dialog<ButtonType>();
        dialog.initOwner(owner);
        dialog.setTitle("Assign Tournament Court");
        dialog.setHeaderText("Choose a ready matchup and an eligible court");
        dialog.getDialogPane().setContent(new VBox(8, fixtures, courts));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(ButtonType.OK).disableProperty().bind(
            fixtures.valueProperty().isNull().or(courts.valueProperty().isNull()));
        dialog.showAndWait().filter(ButtonType.OK::equals).ifPresent(choice -> command.accept(() ->
            session.assignTournamentGame(revision, fixtures.getValue().game().id(), courts.getValue().number())));
    }

    static Map<UUID, String> nameMap(OpenPlaySession session) {
        Map<UUID, String> names = session.getPlayers().stream().collect(Collectors.toMap(Player::id, Player::name));
        session.getMatchHistory().forEach(result -> result.match().players()
            .forEach(player -> names.putIfAbsent(player.id(), player.name())));
        return names;
    }

    static String name(DoublesTeam team, Map<UUID, String> names) {
        return ScheduleDialog.names(team.players(), names);
    }

    private static String describe(List<TournamentBracket.Game> games, Map<UUID, String> names,
                                   Map<UUID, String> assignments, Map<UUID, com.stackanddink.core.Match.Result> results) {
        StringBuilder text = new StringBuilder();
        int round = 0;
        for (var game : games) {
            if (game.round() != round) {
                round = game.round();
                text.append(round == games.getLast().round() ? "\nFinal\n" : "\nRound " + round + "\n");
            }
            text.append("Game ").append(game.position()).append(" · ")
                .append(label(game.top(), game, true, names)).append(" vs ")
                .append(label(game.bottom(), game, false, names));
            if (game.bye()) {
                text.append(" · ").append(name(game.winner(), names)).append(" advances by bye");
            } else if (game.winner() != null) {
                text.append(" · ").append(name(game.winner(), names)).append(" advances; ")
                    .append(name(game.loser(), names)).append(" eliminated");
                results.get(game.id()).score().ifPresent(score ->
                    text.append(" · ").append(score.teamA()).append('–').append(score.teamB()));
            } else if (assignments.containsKey(game.id())) {
                text.append(" · ").append(assignments.get(game.id()));
            } else {
                text.append(game.ready() ? " · Ready" : " · Upcoming");
            }
            text.append('\n');
        }
        return text.toString().strip();
    }

    private static String label(DoublesTeam team, TournamentBracket.Game game, boolean top, Map<UUID, String> names) {
        if (team != null) {
            return name(team, names);
        }
        return game.bye() ? "Bye" : "Winner of R" + (game.round() - 1) + " game "
            + (game.position() * 2 - (top ? 1 : 0));
    }

    private static Button button(String text, Runnable action) {
        var button = new Button(text);
        button.setOnAction(event -> action.run());
        return button;
    }
}
