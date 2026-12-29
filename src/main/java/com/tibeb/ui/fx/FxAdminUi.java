package com.tibeb.ui.fx;

import com.tibeb.ui.ComboItem;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Shared layout and binding helpers for the JavaFX 24 admin management screens.
 */
final class FxAdminUi {

    private FxAdminUi() {
    }

    static GridPane createFormGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);

        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(Region.USE_PREF_SIZE);
        labelCol.setPrefWidth(Region.USE_COMPUTED_SIZE);
        labelCol.setHgrow(Priority.NEVER);
        ColumnConstraints inputCol = new ColumnConstraints();
        inputCol.setMinWidth(115);
        inputCol.setPrefWidth(185);
        inputCol.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(labelCol, inputCol);
        return grid;
    }

    static void addFormRow(GridPane grid, int row, String labelText, Node input) {
        Label label = new Label(labelText);
        label.setStyle("-fx-font-weight: 600; -fx-text-fill: #3B2218;");
        label.setMinWidth(Region.USE_PREF_SIZE);
        GridPane.setValignment(label, input instanceof TextArea ? VPos.TOP : VPos.CENTER);
        grid.add(label, 0, row);

        if (input instanceof javafx.scene.control.TextInputControl tic) {
            FxFonts.installEthiopicInputSupport(tic);
        }
        if (input instanceof Region region) {
            if (!(input instanceof javafx.scene.layout.HBox)) {
                region.setMinWidth(0);
            }
            region.setMaxWidth(Double.MAX_VALUE);
        }
        GridPane.setHgrow(input, Priority.ALWAYS);
        grid.add(input, 1, row);
    }

    static ScrollPane wrapFormScroll(Node content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setMinHeight(0);
        sp.getStyleClass().add("tibeb-scroll-light");
        sp.setStyle("-fx-background-color: transparent; -fx-border-color: transparent;");
        return sp;
    }

    static SplitPane splitWorkspace(Node left, Node right, double dividerPosition) {
        SplitPane split = new SplitPane(left, right);
        split.setMinSize(0, 0);
        split.setDividerPositions(dividerPosition);
        return split;
    }

    static <T> Long selectedComboId(ComboBox<ComboItem<T>> combo) {
        ComboItem<T> item = combo.getValue();
        return item != null ? item.id() : null;
    }

    static <T> void selectComboById(ComboBox<ComboItem<T>> combo, Long id) {
        if (id == null) {
            if (!combo.getItems().isEmpty() && combo.getItems().getFirst().id() == null) {
                combo.getSelectionModel().selectFirst();
            }
            return;
        }
        for (ComboItem<T> item : combo.getItems()) {
            if (id.equals(item.id())) {
                combo.setValue(item);
                return;
            }
        }
    }

    static <S> void installEmptyPlaceholder(TableView<S> table, String heading, String subtitle, String craftHint) {
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(20));
        Label h = new Label(heading);
        h.getStyleClass().add("tibeb-section-title");
        Label sub = new Label(subtitle);
        sub.getStyleClass().add("tibeb-subtitle");
        sub.setWrapText(true);
        box.getChildren().addAll(TibebVectorArt.forCraft(craftHint, 92, 80, true), h, sub);
        table.setPlaceholder(box);
    }

    static Window windowOf(Node node) {
        return node != null && node.getScene() != null ? node.getScene().getWindow() : null;
    }

    static <S, T> TableColumn<S, T> narrowColumn(String title, double maxWidth) {
        TableColumn<S, T> col = new TableColumn<>(title);
        col.setMinWidth(Math.min(maxWidth, 48));
        col.setPrefWidth(maxWidth);
        col.setMaxWidth(Math.max(maxWidth, maxWidth * 1.35));
        return col;
    }

    static <S, T> TableColumn<S, T> sizedColumn(TableColumn<S, T> col, double minWidth, double prefWidth) {
        col.setMinWidth(minWidth);
        col.setPrefWidth(prefWidth);
        return col;
    }
}
