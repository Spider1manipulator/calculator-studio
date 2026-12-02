package studio.calc;

import javafx.application.Application;

/** 便携版和 Maven 共用的启动入口。 */
public final class Launcher {
    private Launcher() {}

    public static void main(String[] args) {
        System.setProperty("javafx.enablePreview", "true");
        Application.launch(CalculatorApp.class, args);
    }
}
