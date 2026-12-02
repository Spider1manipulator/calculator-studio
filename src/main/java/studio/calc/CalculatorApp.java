package studio.calc;

import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import studio.calc.store.Notebook;
import studio.calc.ui.Workbench;
import studio.calc.ui.StartupArt;

public final class CalculatorApp extends Application {
    private Notebook notebook;
    private Workbench workbench;

    @Override public void init() { notebook = Notebook.openDefault(); }

    @Override public void start(Stage stage) {
        stage.initStyle(StageStyle.EXTENDED);
        var available = Screen.getPrimary().getVisualBounds();
        double width = Math.min(930, available.getWidth() - 28);
        double height = Math.min(670, available.getHeight() - 58);
        workbench = new Workbench(notebook, width, height);
        stage.setTitle("弦算 · Calculator Studio");
        var logo = getClass().getResource("/studio/calc/icon.png");
        if (logo != null) stage.getIcons().add(new Image(logo.toExternalForm()));
        stage.setMinWidth(Math.min(460, available.getWidth()));
        stage.setMinHeight(Math.min(440, available.getHeight()));
        stage.setScene(workbench.scene());
        javafx.scene.layout.HeaderBar.setPrefButtonHeight(stage, 48);
        stage.show();
        StartupArt.show(stage.getScene());
    }

    @Override public void stop() { if (workbench != null) workbench.close(); }
}
