package com.stackanddink.desktop;

import com.stackanddink.core.DoublesTeam;
import com.stackanddink.core.model.Player;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javafx.collections.ListChangeListener;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** Local team setup shared by the two fixed-team modes. */
final class TeamPicker extends VBox {
    private final List<Player> roster;
    private final Map<UUID, String> names = new HashMap<>();
    private final ComboBox<Player> first = new ComboBox<>();
    private final ComboBox<Player> second = new ComboBox<>();
    private final ListView<DoublesTeam> teams = new ListView<>();
    private final Label unpaired = new Label();
    private final CheckBox exclude = new CheckBox("Exclude unselected players from this event");
    private final Runnable changed;

    TeamPicker(List<Player> roster, List<DoublesTeam> previous, Runnable changed) {
        super(5);
        this.roster = List.copyOf(roster);
        this.changed = changed;
        for (int i = 0; i < roster.size(); i++) {
            Player player = roster.get(i);
            names.put(player.id(), (i + 1) + ". " + player.name());
        }
        for (var choice : List.of(first, second)) {
            choice.setConverter(new StringConverter<>() {
                @Override public String toString(Player player) {
                    return player == null ? "" : names.get(player.id());
                }
                @Override public Player fromString(String value) {
                    throw new UnsupportedOperationException();
                }
            });
            choice.setPrefWidth(145);
        }
        first.setPromptText("First player");
        first.setAccessibleText("First player");
        second.setPromptText("Second player");
        second.setAccessibleText("Second player");
        var add = new Button("Add Team");
        add.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
            () -> first.getValue() == null || second.getValue() == null || first.getValue().equals(second.getValue()),
            first.valueProperty(), second.valueProperty()));
        add.setOnAction(event -> {
            var team = new DoublesTeam(first.getValue().id(), second.getValue().id());
            teams.getItems().add(team);
            teams.getSelectionModel().select(team);
            updateAvailable();
        });
        var remove = new Button("Remove Selected Teams");
        remove.disableProperty().bind(teams.getSelectionModel().selectedItemProperty().isNull());
        remove.setOnAction(event -> {
            teams.getItems().removeAll(new ArrayList<>(teams.getSelectionModel().getSelectedItems()));
            teams.getSelectionModel().selectAll();
            updateAvailable();
            selectionChanged();
        });
        teams.setAccessibleText("Participating teams");
        teams.setPrefHeight(88);
        teams.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(DoublesTeam team, boolean empty) {
                super.updateItem(team, empty);
                setText(empty || team == null ? null : teamName(team));
            }
        });
        teams.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        teams.getItems().setAll(previous);
        teams.getSelectionModel().selectAll();
        teams.getSelectionModel().getSelectedIndices().addListener((ListChangeListener<Integer>) event -> selectionChanged());
        exclude.setOnAction(event -> changed.run());
        unpaired.setWrapText(true);
        updateAvailable();
        updateExclusionLabel();
        getChildren().addAll(new Label("Teams (Ctrl-click to select)"), new HBox(5, first, second, add), teams,
            remove, unpaired, exclude);
    }

    List<DoublesTeam> selectedTeams() {
        var selected = DoublesTeam.validateTeams(teams.getSelectionModel().getSelectedItems());
        if (selected.size() * 2 != roster.size() && !exclude.isSelected()) {
            throw new IllegalArgumentException("Pair the remaining players or explicitly exclude unselected players.");
        }
        return selected;
    }

    String teamName(DoublesTeam team) {
        return ScheduleDialog.names(team.players(), names);
    }

    private void updateAvailable() {
        var used = teams.getItems().stream().flatMap(team -> team.players().stream()).toList();
        var available = roster.stream().filter(player -> !used.contains(player.id())).toList();
        first.getItems().setAll(available);
        second.getItems().setAll(available);
        first.setValue(null);
        second.setValue(null);
    }

    private void selectionChanged() {
        exclude.setSelected(false);
        updateExclusionLabel();
        changed.run();
    }

    private void updateExclusionLabel() {
        var outside = roster.stream().filter(player -> teams.getSelectionModel().getSelectedItems().stream()
            .noneMatch(team -> team.players().contains(player.id()))).toList();
        exclude.setVisible(!outside.isEmpty());
        exclude.setManaged(!outside.isEmpty());
        unpaired.setText(outside.isEmpty() ? "" : "Outside selected teams (" + outside.size() + ") · "
            + outside.stream().limit(8).map(player -> names.get(player.id())).collect(java.util.stream.Collectors.joining(", "))
            + (outside.size() > 8 ? "…" : ""));
        unpaired.setManaged(!outside.isEmpty());
        unpaired.setVisible(!outside.isEmpty());
    }
}
