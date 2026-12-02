package studio.calc.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.VBox;
import studio.calc.ui.InstrumentGraphics.Icon;

final class KeyPanels {
    interface Actions {
        void insert(String value);
        void template(String value);
        void clear();
        void sign();
        void backspace();
        void calculate();
        void toggleScience();
    }

    private record Function(String id, String label, String template, String description) {}

    private final Actions actions;
    final VBox scientific = new VBox(10);
    final VBox standard = new VBox(10);
    final Button expand;
    private final GridPane functionGrid = grid(3, 3);
    private final ToggleButton[] tabs = new ToggleButton[3];
    private static final Function[][] FUNCTIONS = {
        {
            new Function("square","x²","^2","平方"),
            new Function("sqrt","√x","sqrt(|)","平方根"),
            new Function("power","xʸ","^","乘方"),
            new Function("abs","|x|","abs(|)","绝对值"),
            new Function("fact","n!","fact(|)","阶乘"),
            new Function("cbrt","∛x","cbrt(|)","立方根"),
            new Function("floor","⌊x⌋","floor(|)","向下取整"),
            new Function("ceil","⌈x⌉","ceil(|)","向上取整"),
            new Function("pow","pow","pow(|,)","双参数幂函数")
        },{
            new Function("sin","sin","sin(|)","正弦"),
            new Function("cos","cos","cos(|)","余弦"),
            new Function("tan","tan","tan(|)","正切"),
            new Function("asin","sin⁻¹","asin(|)","反正弦"),
            new Function("acos","cos⁻¹","acos(|)","反余弦"),
            new Function("atan","tan⁻¹","atan(|)","反正切")
        },{
            new Function("exp","eˣ","exp(|)","自然指数"),
            new Function("ln","ln","ln(|)","自然对数"),
            new Function("log","log","log(|)","常用对数"),
            new Function("log10","log₁₀","log10(|)","以 10 为底"),
            new Function("log2","log₂","log2(|)","以 2 为底"),
            new Function("logBase","logₐ","logBase(|,)","任意底对数，依次输入底数、真数")
        }
    };

    KeyPanels(Actions actions) {
        this.actions = actions;
        scientific.getStyleClass().add("panel");
        standard.getStyleClass().add("panel");
        scientific.setId("sciencePanel");
        standard.setId("standardPanel");
        scientific.setFillWidth(true);
        Button collapse = tool("collapseScience", "收起科学面板", Icon.COLLAPSE, actions::toggleScience);
        scientific.getChildren().add(header(Icon.FUNCTION, "科学函数", collapse));
        HBox tabBar = new HBox(2);
        tabBar.getStyleClass().add("tabs");
        String[] names = {"常用", "三角", "对数"};
        String[] identifiers = {"common", "trig", "log"};
        for (int i = 0; i < names.length; i++) {
            int group = i;
            ToggleButton b = new ToggleButton(names[i]);
            b.setId("group-" + identifiers[i]);
            b.getStyleClass().add("group-tab");
            b.setMaxWidth(Double.MAX_VALUE);
            b.setOnAction(e -> showGroup(group));
            HBox.setHgrow(b, Priority.ALWAYS);
            tabs[i] = b;
            tabBar.getChildren().add(b);
        }
        VBox.setVgrow(functionGrid, Priority.ALWAYS);
        scientific.getChildren().addAll(tabBar, functionGrid);
        showGroup(0);
        Label transform = new Label("常量与符号");
        transform.getStyleClass().add("minor-title");
        GridPane symbols = grid(5, 1);
        symbols.getStyleClass().add("symbols");
        String[] faces = {"π", "e", "(", ")", ","};
        String[] ids = {"pi", "e", "open", "close", "comma"};
        String[] descriptions = {"圆周率", "自然常数", "左括号", "右括号", "参数分隔符"};
        for (int i = 0; i < faces.length; i++) {
            String value = faces[i];
            Button b = key("symbol-" + ids[i], value, "symbol-key", descriptions[i], () -> actions.insert(value));
            symbols.add(b, i, 0);
        }
        scientific.getChildren().addAll(transform, symbols);

        expand = new Button("科学函数", InstrumentGraphics.icon(Icon.EXPAND, 12));
        expand.setId("expandScience");
        expand.getStyleClass().add("expand-button");
        expand.setOnAction(e -> actions.toggleScience());
        standard.getChildren().add(header(Icon.KEYPAD, "数字键盘", expand));
        GridPane keys = grid(4, 5);
        String[][] rows = {
            {"AC", "+/−", "%", "÷"},
            {"7", "8", "9", "×"},
            {"4", "5", "6", "−"},
            {"1", "2", "3", "+"},
            {"0", ".", "⌫", "="}
        };
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length; c++) {
                String face = rows[r][c];
                String id = switch (face) {
                    case "AC" -> "clear"; case "+/−" -> "sign"; case "%" -> "percent";
                    case "÷" -> "divide"; case "×" -> "multiply"; case "−" -> "subtract";
                    case "+" -> "add"; case "." -> "decimal"; case "⌫" -> "backspace";
                    case "=" -> "equals"; default -> face;
                };
                String help = switch (face) {
                    case "AC" -> "清空表达式 (Esc)"; case "+/−" -> "切换正负号 (F9)";
                    case "⌫" -> "退格 (Backspace)"; case "=" -> "计算 (Enter)";
                    case "%" -> "百分比"; case "×" -> "乘"; case "÷" -> "除";
                    case "−" -> "减"; case "+" -> "加"; default -> face;
                };
                String style = c == 3 ? (r == 4 ? "equals-key" : "operator-key")
                        : (r == 0 || face.equals("⌫") ? "utility-key" : "number-key");
                Runnable run = switch (face) {
                    case "AC" -> actions::clear; case "+/−" -> actions::sign;
                    case "⌫" -> actions::backspace; case "=" -> actions::calculate;
                    default -> () -> actions.insert(face);
                };
                Button b = key("key-" + id, face, style, help, run);
                if (face.equals("⌫")) {
                    b.setText("");
                    b.setGraphic(InstrumentGraphics.icon(Icon.BACKSPACE, 20));
                }
                keys.add(b, c, r);
            }
        }
        VBox.setVgrow(keys, Priority.ALWAYS);
        standard.getChildren().add(keys);
    }

    private void showGroup(int group) {
        for (int i = 0; i < tabs.length; i++) tabs[i].setSelected(i == group);
        functionGrid.getChildren().clear();
        functionGrid.getRowConstraints().clear();
        int rows = (FUNCTIONS[group].length + 2) / 3;
        addRows(functionGrid, rows);
        int index = 0;
        for (Function fn : FUNCTIONS[group]) {
            Button key = key("fn-" + fn.id(), fn.label(), "function-key", fn.description(), () -> {
                if (fn.template().contains("|")) actions.template(fn.template());
                else actions.insert(fn.template());
            });
            functionGrid.add(key, index % 3, index / 3);
            index++;
        }
    }

    private static GridPane grid(int columns, int rows) {
        GridPane g = new GridPane();
        g.setHgap(7);
        g.setVgap(7);
        g.setMinSize(0, 0);
        for (int i = 0; i < columns; i++) {
            ColumnConstraints cs = new ColumnConstraints();
            cs.setPercentWidth(100.0 / columns);
            g.getColumnConstraints().add(cs);
        }
        addRows(g, rows);
        return g;
    }

    private static void addRows(GridPane g, int rows) {
        for (int i = 0; i < rows; i++) {
            RowConstraints rs = new RowConstraints();
            rs.setPercentHeight(100.0 / rows);
            g.getRowConstraints().add(rs);
        }
    }

    static Button tool(String id, String name, Icon icon, Runnable action) {
        Button b = new Button("", InstrumentGraphics.icon(icon, 16));
        b.setId(id);
        b.setAccessibleText(name);
        b.setTooltip(new Tooltip(name));
        b.getStyleClass().add("tool-button");
        b.setOnAction(e -> action.run());
        return b;
    }

    static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    static HBox header(Icon icon, String title, Region action) {
        Label label = new Label(title, InstrumentGraphics.icon(icon, 15));
        label.setGraphicTextGap(9);
        label.getStyleClass().add("panel-title");
        HBox h = new HBox(8, label, spacer(), action);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("panel-heading");
        return h;
    }

    private static Button key(String id, String text, String style, String help, Runnable action) {
        Button b = new Button(text);
        b.setId(id);
        b.getStyleClass().addAll("calc-key", style);
        b.setMinSize(0, 0);
        b.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        b.setAccessibleText(help);
        b.setTooltip(new Tooltip(help));
        b.setOnAction(e -> action.run());
        return b;
    }
}
