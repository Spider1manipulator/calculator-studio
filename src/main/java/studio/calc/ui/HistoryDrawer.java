package studio.calc.ui;

import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import studio.calc.store.Notebook;
import studio.calc.ui.InstrumentGraphics.Icon;

import java.util.function.Consumer;

final class HistoryDrawer extends StackPane {
    private final Button clear = new Button("清空记录");
    private final ListView<Notebook.Entry> list;
    private boolean confirming;

    HistoryDrawer(ObservableList<Notebook.Entry> entries, Consumer<Notebook.Entry> restore,
                  Runnable clearAll, Runnable close) {
        setId("historyDrawer");
        Region shade = new Region();
        shade.getStyleClass().add("shade");
        shade.setOnMouseClicked(e -> close.run());
        VBox panel = new VBox(15);
        panel.setMaxWidth(335);
        panel.getStyleClass().add("drawer-panel");
        StackPane.setAlignment(panel, Pos.CENTER_RIGHT);
        Button x = KeyPanels.tool("closeHistory", "关闭历史记录 (Esc)", Icon.CLOSE, close);
        HBox heading = KeyPanels.header(Icon.HISTORY, "历史记录", x);
        list = new ListView<>(entries);
        list.setId("historyList");
        list.setPlaceholder(new Label("还没有计算记录"));
        list.setCellFactory(view -> new ListCell<>() {
            final Label expression = new Label();
            final Label result = new Label();
            final Label unit = new Label();
            final VBox row = new VBox(6, new HBox(8, expression, KeyPanels.spacer(), unit), result);
            {
                expression.getStyleClass().add("history-expression");
                expression.setMinWidth(0);
                HBox.setHgrow(expression, Priority.ALWAYS);
                unit.getStyleClass().add("history-angle");
                unit.setMinWidth(Region.USE_PREF_SIZE);
                result.getStyleClass().add("history-result");
                row.getStyleClass().add("history-row");
                row.prefWidthProperty().bind(list.widthProperty().subtract(28));
                setOnMouseClicked(e -> {
                    if (!isEmpty() && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                        restore.accept(getItem());
                    }
                });
            }
            @Override
            protected void updateItem(Notebook.Entry item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setAccessibleText(null);
                } else {
                    expression.setText(item.expression());
                    result.setText("= " + item.result());
                    unit.setText(item.degrees() ? "DEG" : "RAD");
                    setAccessibleText(item.expression() + " 等于 " + item.result());
                    setGraphic(row);
                }
            }
        });
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && list.getSelectionModel().getSelectedItem() != null) {
                restore.accept(list.getSelectionModel().getSelectedItem());
                e.consume();
            }
        });
        VBox.setVgrow(list, Priority.ALWAYS);
        clear.setId("clearHistory");
        clear.getStyleClass().add("text-button");
        clear.setOnAction(e -> {
            if (confirming) {
                clearAll.run();
                resetConfirm();
            } else {
                confirming = true;
                clear.setText("确认清空全部记录");
            }
        });
        clear.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(entries));
        panel.getChildren().addAll(heading, list, clear);
        getChildren().addAll(shade, panel);
        setVisible(false);
        setManaged(false);
    }

    void showDrawer(boolean show) {
        setVisible(show);
        setManaged(show);
        resetConfirm();
        if (show) list.requestFocus();
    }

    private void resetConfirm() {
        confirming = false;
        clear.setText("清空记录");
    }
}
